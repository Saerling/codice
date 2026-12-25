package com.saerling.codice.util

import java.io.InputStream
import java.nio.ByteBuffer

/**
 * El diccionario de español que viene dentro de la app (assets/es.dic, hecho por diccionario/hacer.py): unas
 * 700 000 formas de España, Colombia, México y Argentina en un grafo de menos de 1 MB. Sin conexión y sin
 * depender del teclado ni del corrector del teléfono.
 */
class Ortografia(entrada: InputStream) {
    private val letras: CharArray
    private val aristas: IntArray
    private val numero = HashMap<Char, Int>()

    init {
        val b = ByteBuffer.wrap(entrada.use { it.readBytes() })
        require(String(ByteArray(5).also { b.get(it) }) == "CDIC1") { "diccionario dañado" }
        letras = CharArray(b.get().toInt() and 0xFF) { b.char }
        letras.forEachIndexed { i, c -> numero[c] = i }
        aristas = IntArray(b.int) { b.int }
    }

    private fun destino(a: Int) = a ushr 11
    private fun letra(a: Int) = letras[(a ushr 4) and 0x7F]
    private fun clase(a: Int) = (a ushr 2) and 3
    private fun fin(a: Int) = a and 2 != 0
    private fun ultima(a: Int) = a and 1 != 0

    private fun buscar(w: String): Int {
        var n = RAIZ
        for (i in w.indices) {
            if (n == 0) return -1
            val c = numero[w[i]] ?: return -1
            var j = n
            while (true) {
                val a = aristas[j]
                if ((a ushr 4) and 0x7F == c) { if (i == w.lastIndex) return if (fin(a)) clase(a) else -1; n = destino(a); break }
                if (ultima(a)) return -1
                j++
            }
        }
        return -1
    }

    /** Bien escrita: tal cual, o en minúsculas si va al empezar una frase o toda en mayúsculas. */
    fun conoce(w: String): Boolean {
        if (buscar(w) >= 0) return true
        if (w.none { it.isUpperCase() }) return false
        val m = w.lowercase()
        if (w.drop(1).none { it.isUpperCase() }) return buscar(m) >= 0
        return w.all { it.isUpperCase() } && (buscar(m) >= 0 || buscar(m.replaceFirstChar { it.uppercaseChar() }) >= 0)
    }

    /**
     * Las más parecidas. Confundir letras que suenan igual (b/v, c/s/z, g/j, h muda, ll/y) o comerse una tilde cuesta
     * menos que cualquier otro cambio, porque son los errores de verdad en español.
     */
    fun sugerir(palabra: String, cuantas: Int = 5): List<String> {
        val w = palabra.lowercase()
        if (w.length < 2 || w.length > 28) return emptyList()
        val halladas = HashMap<String, Float>()
        val variantes = LinkedHashMap<String, Float>()
        variantes[w] = 0f
        // Sonidos que cambian de largo: kasa/casa, keso/queso, yave/llave.
        for ((de, a) in SONIDOS) if (de in w) variantes.putIfAbsent(w.replace(de, a), 0.35f)
        for ((v, base) in variantes) recorrer(v, if (w.length <= 3) 1.05f else 2.05f, base, halladas)
        // Dos palabras pegadas: «derepente» → «de repente».
        if (w.length > 5) for (i in 1 until w.length) {
            val a = w.substring(0, i); val b = w.substring(i)
            if ((i > 2 || a in CORTAS) && b.length > 2 && buscar(a) >= 2 && buscar(b) >= 2) halladas["$a $b"] = 0.95f
        }
        halladas.remove(w)
        halladas.keys.removeAll { it[0].isUpperCase() && it.lowercase() in halladas }
        val mayus = palabra[0].isUpperCase()
        val todas = palabra.length > 1 && palabra.all { it.isUpperCase() }
        return halladas.entries.sortedWith(compareBy({ it.value }, { it.key })).take(cuantas)
            .map { (s, _) -> if (todas) s.uppercase() else if (mayus) s.replaceFirstChar { it.uppercaseChar() } else s }
    }

    private fun recorrer(w: String, tope: Float, base: Float, halladas: HashMap<String, Float>) {
        val n = w.length
        val filas = Array(MAX_LARGO + 2) { FloatArray(n + 1) }
        for (j in 1..n) filas[0][j] = filas[0][j - 1] + quitar(w, j - 1)
        val camino = CharArray(MAX_LARGO + 1)
        fun bajar(nodo: Int, prof: Int) {
            if (nodo == 0 || prof >= MAX_LARGO) return
            var i = nodo
            while (true) {
                val a = aristas[i]
                val c = letra(a)
                camino[prof] = c
                val x = c.lowercaseChar()
                val fila = filas[prof + 1]; val previa = filas[prof]
                val poner = if (x == 'h') 0.4f else if (prof > 0 && camino[prof - 1].lowercaseChar() == x) 0.6f else 1f
                fila[0] = previa[0] + poner
                var menor = fila[0]
                for (j in 1..n) {
                    var v = minOf(previa[j] + poner, fila[j - 1] + quitar(w, j - 1), previa[j - 1] + cambiar(w[j - 1], x))
                    if (j > 1 && prof > 0 && w[j - 1] == camino[prof - 1].lowercaseChar() && w[j - 2] == x) v = minOf(v, filas[prof - 1][j - 2] + 0.7f)
                    fila[j] = v
                    if (v < menor) menor = v
                }
                if (menor <= tope) {
                    if (fin(a) && fila[n] <= tope) {
                        val s = String(camino, 0, prof + 1)
                        // Lo común primero; un cambio en la primera letra es menos probable.
                        val puntos = base + fila[n] + (3 - clase(a)) * 0.22f + (if (sin(s[0].lowercaseChar()) != sin(w[0])) 0.25f else 0f)
                        if (puntos < (halladas[s] ?: Float.MAX_VALUE)) halladas[s] = puntos
                    }
                    bajar(destino(a), prof + 1)
                }
                if (ultima(a)) return
                i++
            }
        }
        bajar(RAIZ, 0)
    }

    private fun quitar(w: String, j: Int) = if (w[j] == 'h') 0.4f else if (j > 0 && w[j - 1] == w[j]) 0.5f else 1f

    private fun cambiar(a: Char, b: Char): Float {
        if (a == b) return 0f
        val x = sin(a); val y = sin(b)
        if (x == y) return 0.25f
        if (GRUPOS.any { x in it && y in it }) return 0.4f
        if (x == 'n' && y == 'ñ' || x == 'ñ' && y == 'n') return 0.5f
        val v = VECINAS[x]
        return if (v != null && y in v) 0.85f else 1f
    }

    companion object {
        private const val RAIZ = 1
        private const val MAX_LARGO = 32
        private val SONIDOS = listOf("k" to "c", "k" to "qu", "y" to "ll", "ll" to "y", "w" to "gu", "gu" to "hu", "hu" to "gu", "x" to "cc", "cc" to "x", "sh" to "ch", "q" to "qu", "gue" to "güe", "gui" to "güi", "x" to "sc")
        private val GRUPOS = listOf("bv", "csz", "gj", "kqc", "mn", "yi", "xs")
        private val CORTAS = setOf("a", "e", "o", "y", "de", "en", "el", "la", "lo", "le", "se", "si", "no", "me", "te", "al", "un")
        private val VECINAS: Map<Char, String> = buildMap {
            listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm").let { f ->
                f.forEachIndexed { r, fila -> fila.forEachIndexed { i, c ->
                    put(c, buildString {
                        if (i > 0) append(fila[i - 1]); if (i < fila.lastIndex) append(fila[i + 1])
                        listOf(r - 1, r + 1).forEach { o -> f.getOrNull(o)?.let { x -> x.getOrNull(i)?.let { append(it) }; x.getOrNull(i - 1)?.let { append(it) } } }
                    })
                } }
            }
        }

        private fun sin(c: Char) = when (c) { 'á' -> 'a'; 'é' -> 'e'; 'í' -> 'i'; 'ó' -> 'o'; 'ú', 'ü' -> 'u'; else -> c }

        /**
         * Las palabras dudosas de un texto, con su sitio. Un nombre propio en mitad de la frase no se marca: en una
         * novela casi todos son inventados.
         */
        fun revisar(texto: String, dic: Ortografia, ignorar: Set<String>, vistas: MutableMap<String, Boolean>): List<IntRange> {
            val res = ArrayList<IntRange>()
            var pos = 0
            for (linea in texto.split('\n')) {
                if (linea.isNotBlank() && !linea.trimStart().startsWith("![")) for (m in Texto.palabra.findAll(linea)) {
                    val w = m.value
                    if (w.length < 2 || w.any { it.isDigit() }) continue
                    // Tildes sueltas (texto pegado de un Mac): no se puede juzgar la palabra partida.
                    if (w.any(::suelta) || linea.getOrNull(m.range.last + 1)?.let(::suelta) == true || linea.getOrNull(m.range.first - 1)?.let(::suelta) == true) continue
                    if (vistas.getOrPut(w) { dic.conoce(w) }) continue
                    if (w[0].isUpperCase() && !empiezaFrase(linea, m.range.first)) continue
                    if (Texto.normalizar(w) in ignorar) continue
                    res.add(pos + m.range.first..pos + m.range.last)
                }
                pos += linea.length + 1
            }
            return res
        }

        private fun suelta(c: Char) = c in '\u0300'..'\u036F'

        private fun empiezaFrase(l: String, i: Int): Boolean {
            var j = i - 1
            while (j >= 0 && (l[j].isWhitespace() || l[j] in "*«»\"“”'¿¡([")) j--
            return j < 0 || l[j] in ".!?…:—―–"
        }
    }
}
