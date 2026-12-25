@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content

import android.net.Uri
import android.database.Cursor
import com.saerling.codice.escritorio.Avisos
import com.saerling.codice.escritorio.Rutas
import com.saerling.codice.escritorio.Sistema
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream

/** Lo que las pantallas le piden al sistema, resuelto para Linux: carpetas, recursos, archivos y portapapeles. */
open class Context {
    open val applicationContext: Context get() = this
    val packageName: String get() = "com.saerling.codice"
    val filesDir: File get() = Rutas.datos
    val cacheDir: File get() = Rutas.cache
    fun getExternalFilesDir(tipo: String?): File = if (tipo == null) Rutas.datos else File(Rutas.datos, tipo).apply { mkdirs() }
    val assets: AssetManager = AssetManager()
    val contentResolver: ContentResolver = ContentResolver()

    fun getSystemService(nombre: String): Any? = if (nombre == CLIPBOARD_SERVICE) ClipboardManager() else null

    fun startActivity(i: Intent) {
        when (i.action) {
            Intent.ACTION_VIEW -> i.data?.let { Sistema.abrir(it.toString()) }
            // En Linux no hay hoja de compartir: el texto queda copiado para pegarlo donde quieras.
            Intent.ACTION_SEND -> i.extras[Intent.EXTRA_TEXT]?.let {
                ClipboardManager().setPrimaryClip(ClipData.newPlainText("Códice", it))
                Avisos.mostrar("Copiado. Pégalo donde quieras compartirlo.")
            }
        }
    }

    companion object {
        const val CLIPBOARD_SERVICE = "clipboard"
    }
}

open class ContextWrapper(val baseContext: Context) : Context() {
    override val applicationContext: Context get() = baseContext.applicationContext
}

class AssetManager {
    fun open(ruta: String): InputStream =
        Thread.currentThread().contextClassLoader?.getResourceAsStream(ruta)
            ?: AssetManager::class.java.classLoader.getResourceAsStream(ruta)
            ?: throw FileNotFoundException(ruta)
}

class ContentResolver {
    fun openInputStream(uri: Uri): InputStream? = uri.archivo.inputStream()
    /** Se escribe aparte y se cambia de nombre al terminar: un corte a la mitad nunca deja el archivo a medias. */
    fun openOutputStream(uri: Uri, modo: String = "w"): OutputStream? {
        val destino = uri.archivo.absoluteFile
        destino.parentFile?.mkdirs()
        val parcial = File(destino.parentFile, ".${destino.name}.parte")
        return object : java.io.FilterOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(parcial))) {
            private var fallo = false
            private var cerrado = false
            private var escrito = false
            override fun write(b: Int) = intentar { escrito = true; out.write(b) }
            override fun write(b: ByteArray, ini: Int, n: Int) = intentar { escrito = true; out.write(b, ini, n) }
            private fun intentar(f: () -> Unit) = try { f() } catch (e: java.io.IOException) { fallo = true; throw e }
            override fun close() {
                if (cerrado) return
                cerrado = true
                intentar { out.flush(); out.close() }
                // Sin un solo byte es que lo de afuera falló antes de empezar: se deja el archivo que había.
                if (fallo || !escrito) parcial.delete()
                else java.nio.file.Files.move(parcial.toPath(), destino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
    fun takePersistableUriPermission(uri: Uri, permisos: Int) {}
    /** En el PC los nombres salen de la ruta (ver Uri.lastPathSegment). */
    fun query(uri: Uri, columnas: Array<String>?, filtro: String?, args: Array<String>?, orden: String?): Cursor? = null
}

class Intent(val action: String, var data: Uri? = null) {
    val extras = HashMap<String, String>()
    fun setType(t: String) = this
    fun putExtra(clave: String, valor: String) = apply { extras[clave] = valor }
    fun addFlags(f: Int) = this

    companion object {
        const val ACTION_VIEW = "ver"
        const val ACTION_SEND = "enviar"
        const val EXTRA_TEXT = "texto"
        const val FLAG_ACTIVITY_NEW_TASK = 1
        const val FLAG_GRANT_READ_URI_PERMISSION = 2
        const val FLAG_GRANT_WRITE_URI_PERMISSION = 4
        fun createChooser(i: Intent, titulo: String?) = i
    }
}

class ClipData(private val elementos: List<Item>) {
    class Item(val text: CharSequence?, val htmlText: String? = null)
    val itemCount: Int get() = elementos.size
    fun getItemAt(i: Int) = elementos[i]
    companion object {
        fun newPlainText(etiqueta: CharSequence?, texto: CharSequence) = ClipData(listOf(Item(texto)))
    }
}

class ClipboardManager {
    private val sistema get() = Toolkit.getDefaultToolkit().systemClipboard

    fun setPrimaryClip(c: ClipData) {
        val s = StringSelection(c.getItemAt(0).text?.toString().orEmpty())
        runCatching { sistema.setContents(s, s) }
    }

    val primaryClip: ClipData?
        get() = runCatching {
            val t = sistema.getContents(null) ?: return null
            val texto = if (t.isDataFlavorSupported(DataFlavor.stringFlavor)) t.getTransferData(DataFlavor.stringFlavor) as? String else null
            ClipData(listOf(ClipData.Item(texto, html(t))))
        }.getOrNull()

    /** El HTML llega en bytes: UTF-8 casi siempre, UTF-16 desde Firefox. */
    private fun html(t: java.awt.datatransfer.Transferable): String? {
        val candidatos = t.transferDataFlavors.filter { it.isMimeTypeEqual("text/html") }
        candidatos.firstOrNull { it.representationClass == InputStream::class.java && it.getParameter("charset").equals("UTF-8", true) }?.let { f ->
            val b = runCatching { (t.getTransferData(f) as InputStream).use { it.readBytes() } }.getOrNull()
            if (b != null && b.isNotEmpty()) return decodificar(b)
        }
        val f = candidatos.firstOrNull { it.representationClass == String::class.java } ?: return null
        return runCatching { t.getTransferData(f) as String }.getOrNull()
    }

    private fun decodificar(b: ByteArray): String = when {
        b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16)
        b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> String(b, Charsets.UTF_16)
        b.size > 3 && b[1] == 0.toByte() && b[3] == 0.toByte() -> String(b, Charsets.UTF_16LE)
        else -> String(b, Charsets.UTF_8)
    }.trim('\u0000', '\uFEFF')
}
