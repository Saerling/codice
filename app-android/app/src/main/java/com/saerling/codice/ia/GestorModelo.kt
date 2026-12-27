package com.saerling.codice.ia

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Consigue el archivo del modelo:
 *  - descargando Gemma 4 E2B de la comunidad LiteRT en Hugging Face, o
 *  - importando un .litertlm propio (por ejemplo, la Musa que entrenes).
 */
class GestorModelo(private val ctx: Context, private val alcance: CoroutineScope, private val alLlegar: (File) -> Unit = {}) {

    data class Progreso(val titulo: String, val fraccion: Float, val detalle: String, val terminado: Boolean = false, val error: Boolean = false)

    private val _progreso = MutableStateFlow<Progreso?>(null)
    val progreso: StateFlow<Progreso?> = _progreso.asStateFlow()

    private val _modelos = MutableStateFlow<List<File>>(emptyList())
    val modelos: StateFlow<List<File>> = _modelos.asStateFlow()

    val carpeta: File = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "modelos").apply { mkdirs() }

    init {
        refrescar()
    }

    fun refrescar() {
        _modelos.value = carpeta.listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }?.sortedBy { it.name }.orEmpty()
    }

    fun borrar(archivo: File) {
        archivo.delete()
        refrescar()
    }

    fun descargar(url: String = URL_GEMMA4_E2B, nombre: String = "gemma-4-E2B-it.litertlm") {
        val dm = ctx.getSystemService(DownloadManager::class.java) ?: return
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("Modelo de la Musa")
            .setDescription(nombre)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(ctx, "descargas", nombre)
        val id = dm.enqueue(req)
        _progreso.value = Progreso("Descargando $nombre", 0f, "Empezando…")
        alcance.launch(Dispatchers.IO) {
            while (isActive) {
                delay(1000)
                val q = DownloadManager.Query().setFilterById(id)
                val fila = dm.query(q)?.use { c ->
                    if (!c.moveToFirst()) null
                    else Triple(
                        c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                        c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                        c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    )
                } ?: run {
                    _progreso.value = Progreso("Descarga cancelada", 0f, "", terminado = true, error = true)
                    return@launch
                }
                val (estado, bajado, total) = fila
                val frac = if (total > 0) bajado.toFloat() / total else 0f
                when (estado) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val origen = File(ctx.getExternalFilesDir("descargas"), nombre)
                        val destino = File(carpeta, nombre)
                        if (!origen.renameTo(destino)) {
                            origen.copyTo(destino, overwrite = true)
                            origen.delete()
                        }
                        refrescar()
                        alLlegar(destino)
                        _progreso.value = Progreso("Modelo listo", 1f, nombre, terminado = true)
                        return@launch
                    }
                    DownloadManager.STATUS_FAILED -> {
                        _progreso.value = Progreso(
                            "La descarga falló", frac,
                            "Si Hugging Face pide aceptar la licencia, descárgalo desde el navegador e impórtalo.",
                            terminado = true, error = true,
                        )
                        return@launch
                    }
                    else -> _progreso.value = Progreso("Descargando $nombre", frac, "${mb(bajado)} de ${if (total > 0) mb(total) else "?"}")
                }
            }
        }
    }

    /** Copia un .litertlm elegido por el usuario a la carpeta de modelos. */
    suspend fun importar(uri: Uri): File? = withContext(Dispatchers.IO) {
        var nombre = "modelo-importado.litertlm"
        var total = -1L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val iNombre = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val iTam = c.getColumnIndex(OpenableColumns.SIZE)
                if (iNombre >= 0) nombre = c.getString(iNombre) ?: nombre
                if (iTam >= 0) total = c.getLong(iTam)
            }
        }
        if (!nombre.endsWith(".litertlm")) nombre += ".litertlm"
        val destino = File(carpeta, nombre)
        try {
            ctx.contentResolver.openInputStream(uri)?.use { entrada ->
                destino.outputStream().use { salida ->
                    val buf = ByteArray(1 shl 20)
                    var copiado = 0L
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        salida.write(buf, 0, n)
                        copiado += n
                        _progreso.value = Progreso("Importando $nombre", if (total > 0) copiado.toFloat() / total else 0f, mb(copiado))
                    }
                }
            } ?: return@withContext null
            refrescar()
            alLlegar(destino)
            _progreso.value = Progreso("Modelo importado", 1f, nombre, terminado = true)
            destino
        } catch (e: Exception) {
            destino.delete()
            _progreso.value = Progreso("No se pudo importar", 0f, e.message ?: "", terminado = true, error = true)
            null
        }
    }

    fun cerrarProgreso() {
        if (_progreso.value?.terminado == true) _progreso.value = null
    }

    private fun mb(bytes: Long) = "%.0f MB".format(bytes / 1_048_576.0)

    companion object {
        const val URL_GEMMA4_E2B =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm"
    }
}
