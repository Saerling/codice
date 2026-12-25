package com.saerling.codice.escritorio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Carpetas del usuario según la norma de Linux (XDG). CODICE_DATOS permite usar otra, por ejemplo para pruebas. */
object Rutas {
    val casa: String = System.getenv("HOME")?.takeIf { it.startsWith("/") } ?: System.getProperty("user.home")
    private fun xdg(v: String, porDefecto: String) = File(System.getenv(v)?.takeIf { it.startsWith("/") } ?: "$casa/$porDefecto", "codice")
    val datos: File by lazy { (System.getenv("CODICE_DATOS")?.let { File(it) } ?: xdg("XDG_DATA_HOME", ".local/share")).apply { mkdirs() } }
    val cache: File by lazy { (System.getenv("CODICE_DATOS")?.let { File(it, "cache") } ?: xdg("XDG_CACHE_HOME", ".cache")).apply { mkdirs() } }
}

object Sistema {
    fun existe(programa: String): Boolean =
        System.getenv("PATH").orEmpty().split(':').any { File(it, programa).canExecute() }

    /** Abre un enlace o una carpeta con la app predeterminada. Solo web, correo y archivos. */
    fun abrir(destino: String) {
        if (listOf("https://", "http://", "mailto:", "file:").none { destino.startsWith(it, true) }) return
        thread(isDaemon = true) { runCatching { ProcessBuilder("xdg-open", destino).inheritIO().start().waitFor() } }
    }
}

/** Si Fedora está en modo oscuro (Configuración › Apariencia), en vivo. Compose no lo averigua en Linux. */
object ModoOscuro {
    val activo = MutableStateFlow(false)
    private fun entender(s: String) { if ("prefer-" in s || "default" in s) activo.value = "prefer-dark" in s }
    fun vigilar() {
        if (!Sistema.existe("gsettings")) return
        val clave = arrayOf("org.gnome.desktop.interface", "color-scheme")
        runCatching {
            val p = ProcessBuilder("gsettings", "get", *clave).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            if (p.waitFor(3, TimeUnit.SECONDS)) entender(p.inputStream.bufferedReader().readText()) else p.destroy()
        }
        thread(isDaemon = true, name = "modo-oscuro") {
            runCatching {
                val p = ProcessBuilder("gsettings", "monitor", *clave).redirectError(ProcessBuilder.Redirect.DISCARD).start()
                Runtime.getRuntime().addShutdownHook(Thread { p.destroy() })
                p.inputStream.bufferedReader().forEachLine { entender(it) }
            }
        }
    }
}

/** Batería y cargador, leídos del núcleo. Un PC sin batería cuenta como enchufado. */
object Energia {
    private val fuentes get() = File("/sys/class/power_supply").listFiles().orEmpty()
    private fun leer(f: File, n: String) = runCatching { File(f, n).readText().trim() }.getOrDefault("")
    private val baterias get() = fuentes.filter { leer(it, "type") == "Battery" && leer(it, "scope") != "Device" }
    fun enchufado(): Boolean = baterias.isEmpty() || fuentes.any { leer(it, "type") in listOf("Mains", "USB") && leer(it, "online") == "1" }
    fun bateria(): Int = baterias.mapNotNull { leer(it, "capacity").toIntOrNull() }.minOrNull() ?: 100
}

/** Diálogos de archivos: los de GNOME (zenity) y, si no están, los de Java. */
object Dialogos {
    private const val IMAGENES = "*.png *.jpg *.jpeg *.webp *.gif *.bmp *.PNG *.JPG *.JPEG *.WEBP"

    suspend fun abrir(varios: Boolean = false, imagenes: Boolean = false): List<File> = withContext(Dispatchers.IO) {
        if (Sistema.existe("zenity")) {
            zenity(*listOfNotNull("--file-selection", if (varios) "--multiple" else null, "--separator=\n", if (imagenes) "--file-filter=Imágenes | $IMAGENES" else null).toTypedArray())
        } else java(FileDialog.LOAD, null, varios) { !imagenes || it.substringAfterLast('.').lowercase() in listOf("png", "jpg", "jpeg", "webp", "gif", "bmp") }
    }

    suspend fun guardar(nombre: String): File? = withContext(Dispatchers.IO) {
        val limpio = nombre.replace('/', '-')
        val inicial = File(Rutas.ultimaCarpeta() ?: File(Rutas.casa), limpio)
        val f = (if (Sistema.existe("zenity")) zenity("--file-selection", "--save", "--filename=${inicial.path}") else java(FileDialog.SAVE, limpio, false) { true }).firstOrNull()
        val ext = limpio.substringAfterLast('.', "")
        // Si se borra la extensión al escribir el nombre, se vuelve a poner.
        val final = f?.let { if (it.extension.isEmpty() && ext.isNotEmpty()) File(it.path + "." + ext) else it } ?: return@withContext null
        // El diálogo solo preguntó por el nombre sin extensión.
        if (final != f && final.exists() && !preguntar("Ya existe «${final.name}». ¿Reemplazarlo?")) return@withContext guardar(nombre)
        Rutas.recordarCarpeta(final.absoluteFile.parentFile)
        final
    }

    suspend fun carpeta(): File? = withContext(Dispatchers.IO) {
        if (Sistema.existe("zenity")) zenity("--file-selection", "--directory").firstOrNull()
        else {
            var elegida: File? = null
            java.awt.EventQueue.invokeAndWait {
                val j = javax.swing.JFileChooser().apply { fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY }
                if (j.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) elegida = j.selectedFile
            }
            elegida
        }
    }

    private fun preguntar(texto: String): Boolean =
        if (Sistema.existe("zenity")) runCatching { ProcessBuilder("zenity", "--question", "--title=Códice", "--no-markup", "--text=$texto").start().waitFor() == 0 }.getOrDefault(false)
        else javax.swing.JOptionPane.showConfirmDialog(null, texto, "Códice", javax.swing.JOptionPane.YES_NO_OPTION) == javax.swing.JOptionPane.YES_OPTION

    private fun zenity(vararg args: String): List<File> = runCatching {
        val p = ProcessBuilder("zenity", "--title=Códice", *args).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val s = p.inputStream.bufferedReader().readText()
        if (p.waitFor() != 0) emptyList() else s.split('\n').filter { it.startsWith("/") }.map { File(it) }
    }.getOrDefault(emptyList())

    private fun java(modo: Int, nombre: String?, varios: Boolean, filtro: (String) -> Boolean): List<File> {
        val d = FileDialog(null as Frame?, "Códice", modo).apply { file = nombre; isMultipleMode = varios; filenameFilter = FilenameFilter { _, n -> filtro(n) } }
        d.isVisible = true
        return d.files.toList()
    }
}

private var carpetaReciente: File? = null
fun Rutas.ultimaCarpeta(): File? = carpetaReciente?.takeIf { it.isDirectory }
    ?: listOf("Documentos", "Documents").map { File(Rutas.casa, it) }.firstOrNull { it.isDirectory }
fun Rutas.recordarCarpeta(f: File?) { carpetaReciente = f }
