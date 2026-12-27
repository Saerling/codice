package com.saerling.codice.ia

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Descarga Gemma 4 E2B o importa tu .litertlm. Si la descarga se corta, sigue donde iba. */
class GestorModelo(ctx: Context, private val alcance: CoroutineScope, private val alLlegar: (File) -> Unit = {}) {

    data class Progreso(val titulo: String, val fraccion: Float, val detalle: String, val terminado: Boolean = false, val error: Boolean = false)

    private val _progreso = MutableStateFlow<Progreso?>(null)
    val progreso: StateFlow<Progreso?> = _progreso.asStateFlow()
    private val _modelos = MutableStateFlow<List<File>>(emptyList())
    val modelos: StateFlow<List<File>> = _modelos.asStateFlow()
    val carpeta: File = File(ctx.getExternalFilesDir(null), "modelos").apply { mkdirs() }
    private var descarga: Job? = null

    init { refrescar() }

    fun refrescar() {
        _modelos.value = carpeta.listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }?.sortedBy { it.name }.orEmpty()
    }

    fun borrar(archivo: File) { archivo.delete(); refrescar() }

    fun descargar(url: String = URL_GEMMA4_E2B, nombre: String = "gemma-4-E2B-it.litertlm") {
        if (descarga?.isActive == true) return
        _progreso.value = Progreso("Descargando $nombre", 0f, "Empezando…")
        descarga = alcance.launch(Dispatchers.IO) {
            val parcial = File(carpeta, "$nombre.parte")
            try {
                var c: HttpURLConnection
                var u = URL(url)
                while (true) {
                    c = (u.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000; readTimeout = 60_000
                        if (parcial.length() > 0) setRequestProperty("Range", "bytes=${parcial.length()}-")
                    }
                    if (c.responseCode !in 300..399) break
                    u = URL(u, c.getHeaderField("Location")); c.disconnect()
                }
                if (c.responseCode == 401 || c.responseCode == 403) error("Hugging Face pide aceptar la licencia: descárgalo desde el navegador e impórtalo.")
                if (c.responseCode == 416) { parcial.delete(); error("Vuelve a intentarlo.") }
                if (c.responseCode !in 200..299) error("Hugging Face respondió ${c.responseCode}.")
                val sigue = c.responseCode == 206
                var bajado = if (sigue) parcial.length() else 0L
                val total = if (c.contentLengthLong > 0) c.contentLengthLong + bajado else -1L
                if (total > 0 && carpeta.usableSpace < total - bajado + 200_000_000) error("No hay espacio: hacen falta ${mb(total - bajado)} libres.")
                c.inputStream.use { ent ->
                    FileOutputStream(parcial, sigue).use { sal ->
                        val buf = ByteArray(1 shl 20)
                        var aviso = 0L
                        while (isActive) {
                            val n = ent.read(buf)
                            if (n < 0) break
                            sal.write(buf, 0, n)
                            bajado += n
                            if (System.currentTimeMillis() - aviso > 400) {
                                aviso = System.currentTimeMillis()
                                _progreso.value = Progreso("Descargando $nombre", if (total > 0) bajado.toFloat() / total else 0f, "${mb(bajado)} de ${if (total > 0) mb(total) else "?"}")
                            }
                        }
                    }
                }
                if (total > 0 && parcial.length() < total) error("Se cortó la conexión. Toca Descargar para seguir donde iba.")
                File(carpeta, nombre).delete()
                check(parcial.renameTo(File(carpeta, nombre))) { "No se pudo guardar el modelo." }
                refrescar()
                alLlegar(File(carpeta, nombre))
                _progreso.value = Progreso("Modelo listo", 1f, nombre, terminado = true)
            } catch (e: Exception) {
                _progreso.value = Progreso("La descarga falló", 0f, e.message ?: "Revisa la conexión y toca Descargar: sigue donde iba.", terminado = true, error = true)
            }
        }
    }

    /** Copia un .litertlm elegido por el usuario a la carpeta de modelos. */
    suspend fun importar(uri: Uri): File? = withContext(Dispatchers.IO) {
        val origen = uri.archivo
        val nombre = origen.name.let { if (it.endsWith(".litertlm")) it else "$it.litertlm" }
        val destino = File(carpeta, nombre)
        if (origen.canonicalPath == destino.canonicalPath) return@withContext destino
        val parcial = File(carpeta, "$nombre.importando")
        try {
            val total = origen.length()
            origen.inputStream().use { ent ->
                parcial.outputStream().use { sal ->
                    val buf = ByteArray(1 shl 20)
                    var copiado = 0L
                    while (true) {
                        val n = ent.read(buf)
                        if (n < 0) break
                        sal.write(buf, 0, n)
                        copiado += n
                        _progreso.value = Progreso("Importando $nombre", if (total > 0) copiado.toFloat() / total else 0f, mb(copiado))
                    }
                }
            }
            destino.delete()
            check(parcial.renameTo(destino)) { "No se pudo guardar el modelo." }
            refrescar()
            alLlegar(destino)
            _progreso.value = Progreso("Modelo importado", 1f, nombre, terminado = true)
            destino
        } catch (e: Exception) {
            parcial.delete()
            _progreso.value = Progreso("No se pudo importar", 0f, e.message ?: "", terminado = true, error = true)
            null
        }
    }

    fun cerrarProgreso() { if (_progreso.value?.terminado == true) _progreso.value = null }

    private fun mb(bytes: Long) = "%.0f MB".format(bytes / 1_048_576.0)

    companion object {
        const val URL_GEMMA4_E2B =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm"
    }
}
