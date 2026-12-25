package com.saerling.codice.util

import android.content.Context
import com.saerling.codice.escritorio.Sistema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class Error(val inicio: Int, val fin: Int, val palabra: String, val sugerencias: List<String>)

/**
 * Corrector ortográfico en español con Hunspell y el diccionario del sistema (el de LibreOffice y Firefox),
 * sin conexión. Ignora los nombres de tu mundo y tu diccionario personal.
 */
class Corrector(private val ctx: Context) {
    private var proceso: Process? = null
    private var entrada: BufferedReader? = null
    private var salida: BufferedWriter? = null

    val disponible: Boolean get() = diccionario != null && Sistema.existe("hunspell")

    private fun abrir(): Boolean {
        if (proceso?.isAlive == true) return true
        val dic = diccionario ?: return false
        return runCatching {
            val p = ProcessBuilder("hunspell", "-a", "-i", "UTF-8", "-d", dic).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            entrada = p.inputStream.bufferedReader(Charsets.UTF_8)
            salida = p.outputStream.bufferedWriter(Charsets.UTF_8)
            entrada!!.readLine() // saludo con la versión
            proceso = p
        }.isSuccess
    }

    /** null: bien escrita. Si no, las sugerencias (hasta 4). */
    private fun consultar(palabra: String): List<String>? {
        vistas[palabra]?.let { return it.ifEmpty { null }?.drop(1) }
        if (!abrir()) return null
        salida!!.apply { write("^$palabra\n"); flush() }
        var mal: List<String>? = null
        while (true) {
            val l = entrada!!.readLine() ?: run { cerrar(); return null }
            if (l.isEmpty()) break
            when (l[0]) {
                '&' -> mal = l.substringAfter(": ", "").split(", ").filter { it.isNotBlank() }.let { ordenar(palabra, it) }.take(4)
                '#' -> mal = emptyList()
            }
        }
        if (vistas.size > 50_000) vistas.clear()
        // Lista vacía = correcta; con un primer elemento de relleno = error y sus sugerencias.
        vistas[palabra] = mal?.let { listOf("!") + it } ?: emptyList()
        return mal
    }

    /** Errores de todo el texto, con posiciones absolutas. */
    suspend fun revisar(texto: String, ignorar: Set<String>): List<Error> = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val res = ArrayList<Error>()
            var pos = 0
            for (linea in texto.split('\n')) {
                ensureActive()
                if (linea.isNotBlank() && !linea.trimStart().startsWith("![")) {
                    for (m in Texto.palabra.findAll(linea)) {
                        val w = m.value
                        if (w.length < 2 || w.any { it.isDigit() } || Texto.normalizar(w) in ignorar) continue
                        val sug = consultar(w) ?: continue
                        res.add(Error(pos + m.range.first, pos + m.range.last + 1, w, sug))
                    }
                }
                pos += linea.length + 1
            }
            res
        }
    }

    /** Hunspell ya las da al revisar. */
    suspend fun sugerencias(e: Error): List<String> = e.sugerencias

    /** Sinónimos de una palabra, un grupo por sentido. Las formas se comprueban con el diccionario que trae Códice. */
    suspend fun sinonimos(palabra: String): List<List<String>> = withContext(Dispatchers.Default) {
        val s = sin ?: synchronized(vistas) {
            sin ?: runCatching { val d = Ortografia(ctx.assets.open("es.dic")); Sinonimos(ctx.assets.open("sinonimos.txt")) { w -> d.conoce(w) } }.getOrNull().also { sin = it }
        }
        s?.de(palabra).orEmpty()
    }

    fun cerrar() { proceso?.destroy(); proceso = null }

    companion object {
        /** Primero lo que suena igual (kasa → casa, hezpejo → espejo): es el error más común en español. */
        private fun ordenar(mal: String, sugerencias: List<String>): List<String> { val s = sonido(mal); return sugerencias.sortedBy { if (sonido(it) == s) 0 else 1 } }

        private fun sonido(w: String): String = Texto.normalizar(w).replace("ch", "\u0002").replace("h", "").replace("qu", "k")
            .replace(Regex("c(?=[ei])"), "s").replace('c', 'k').replace('z', 's').replace('v', 'b').replace("ll", "y")
            .replace(Regex("g(?=[ei])"), "j").replace("gu(?=[ei])".toRegex(), "g").replace('x', 's')

        @Volatile private var sin: Sinonimos? = null
        private val cerrojo = Mutex()
        private val vistas = ConcurrentHashMap<String, List<String>>()

        /** Prefiere el español de Colombia; si no está, cualquiera de los instalados. */
        private val diccionario: String? by lazy {
            val dirs = listOf("/usr/share/hunspell", "/usr/share/myspell", "/usr/share/myspell/dicts").map { File(it) }
            fun hay(n: String) = dirs.firstOrNull { File(it, "$n.dic").exists() && File(it, "$n.aff").exists() }?.let { File(it, n).path }
            listOf("es_CO", "es_ANY", "es_ES", "es_MX", "es").firstNotNullOfOrNull { hay(it) }
                ?: dirs.flatMap { it.listFiles()?.toList().orEmpty() }.firstOrNull { it.name.startsWith("es") && it.extension == "dic" }?.let { hay(it.nameWithoutExtension) }
        }
    }
}
