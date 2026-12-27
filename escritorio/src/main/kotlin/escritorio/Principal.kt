@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class, androidx.compose.ui.InternalComposeUiApi::class)

package com.saerling.codice.escritorio

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.CifradorKeystore
import com.saerling.codice.trabajo.CopiaNube
import com.saerling.codice.trabajo.Respaldos
import com.saerling.codice.ui.Subida
import com.saerling.codice.ui.AppRaiz
import com.saerling.codice.ui.TemaCodice
import com.saerling.codice.util.Idioma
import com.saerling.codice.util.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import java.io.File
import java.util.Properties
import javax.swing.JOptionPane
import kotlin.system.exitProcess

/** Estado de la ventana: tamaño, zoom y pantalla completa, que se recuerdan entre sesiones. */
class Ventana(private val app: CodiceApp) {
    private val archivo = File(Rutas.datos, "ventana.properties")
    private val p = Properties().apply { if (archivo.exists()) runCatching { archivo.inputStream().use { load(it) } } }
    private fun num(k: String, d: Float) = p.getProperty(k)?.toFloatOrNull() ?: d

    val estado = WindowState(
        placement = if (p.getProperty("max") == "true") WindowPlacement.Maximized else WindowPlacement.Floating,
        position = if (p.containsKey("x") && Escala.seVe(num("x", 0f), num("y", 0f))) WindowPosition(num("x", 0f).dp, num("y", 0f).dp) else WindowPosition.PlatformDefault,
        size = DpSize(num("ancho", 1280f).coerceAtLeast(420f).dp, num("alto", 820f).coerceAtLeast(560f).dp),
    )
    var escala by mutableFloatStateOf(num("zoom", 1f).coerceIn(0.6f, 2.5f))
    var ayuda by mutableStateOf(false)
    var fijada by mutableStateOf(false)
    var abierta by mutableStateOf(true)
    private var antes = WindowPlacement.Floating

    fun zoom(cambio: Float?) {
        escala = if (cambio == null) 1f else (Math.round((escala + cambio) * 10) / 10f).coerceIn(0.6f, 2.5f)
        Avisos.mostrar("${(escala * 100).toInt()} %")
    }

    fun alternarPantallaCompleta() = if (estado.placement == WindowPlacement.Fullscreen) soltar() else { antes = estado.placement; estado.placement = WindowPlacement.Fullscreen }
    private fun soltar() { fijada = false; estado.placement = antes }
    fun fijar(si: Boolean) { if (si) { if (estado.placement != WindowPlacement.Fullscreen) alternarPantallaCompleta(); fijada = true } else if (fijada) soltar() }

    fun salir() { Cierre.paso("cerrar la ventana", 12) { guardarTodo(app) }; abierta = false }

    fun recordar() {
        p.setProperty("max", "${estado.placement == WindowPlacement.Maximized || (estado.placement == WindowPlacement.Fullscreen && antes == WindowPlacement.Maximized)}")
        p.setProperty("zoom", "$escala")
        if (estado.placement == WindowPlacement.Floating) {
            p.setProperty("ancho", "${estado.size.width.value}"); p.setProperty("alto", "${estado.size.height.value}")
            (estado.position as? WindowPosition.Absolute)?.let { p.setProperty("x", "${it.x.value}"); p.setProperty("y", "${it.y.value}") }
        }
        runCatching { archivo.outputStream().use { p.store(it, null) } }
    }

    fun elegirYAbrir() { app.alcance.launch { abrir(Dialogos.abrir(varios = true)) } }

    /** Abre proyectos .codice e importa capítulos de Word, texto, HTML o EPUB. */
    fun abrir(archivos: List<File>) {
        if (archivos.isEmpty()) return
        if (Subida.avance != null) { app.avisarYa("Espera a que termine la subida"); return }
        app.alcance.launch(Dispatchers.IO) {
            val (proyectos, textos) = archivos.partition { it.extension.equals("codice", true) }
            proyectos.forEach { f ->
                app.avisar(runCatching { Traer.proyecto(app, f) }.getOrElse { "No se pudo abrir ${f.name}: ${it.message}" })
            }
            // Antes de meterlos, se pregunta qué es cada uno y a qué novela van.
            if (textos.isNotEmpty()) withContext(Dispatchers.Main) { Subida.abrir(app, textos.map { Uri.fromFile(it) }) }
        }
    }
}

fun main(args: Array<String>) {
    com.saerling.codice.ui.Pc.alMedir = TrazoRapido::listo
    val pedidos = args.map { a -> if (a.startsWith("file:")) Uri.parse(a).archivo else File(a) }.filter { it.isFile }.map { it.absoluteFile }
    // codice --ir=mundo abre (o lleva la ventana ya abierta a) una sección; lo usan las acciones del ícono.
    val ir = args.firstOrNull { it.startsWith("--ir=") }?.substringAfter('=')
    if (!UnaSola.tomar(pedidos, ir)) return
    Escala.aplicar()
    abrirClave()

    val app = CodiceApp()
    Idioma.extra = { idioma -> runCatching { app.assets.open("escritorio/$idioma.tsv").bufferedReader().readLines() }.getOrDefault(emptyList()) }
    app.onCreate()
    // Si el sistema cierra la sesión, lo escrito queda en el disco.
    Runtime.getRuntime().addShutdownHook(Thread { runCatching { guardarTodo(app) } })

    ModoOscuro.vigilar()
    val v = Ventana(app)
    val atajos = Atajos(app, v)
    val icono = BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(app.assets.open("codice.png").readBytes()).toComposeImageBitmap())
    v.abrir(pedidos)
    UnaSola.atender { archivos -> v.abrir(archivos) }

    application(exitProcessOnExit = false) {
        val repo by app.biblioteca.actual.collectAsState()
        val proyecto by repo.proyecto.collectAsState()
        val prefs by app.preferencias.prefs.collectAsState()
        if (!v.abierta) { exitApplication(); return@application }
        Window(
            onCloseRequest = { v.salir() }, state = v.estado, icon = icono, alwaysOnTop = v.fijada,
            title = if (prefs.bienvenidaVista) "${proyecto.titulo} · Códice" else "Códice",
            onPreviewKeyEvent = { atajos.tecla(it) },
            // Lo que nadie usó: Esc vuelve, y con un capítulo abierto valen sus atajos aunque la hoja no tenga el teclado.
            onKeyEvent = { e -> e.esEscape() && Atras.ir() || com.saerling.codice.ui.Pc.capas == 0 && !com.saerling.codice.ui.Pc.saltar && com.saerling.codice.ui.EditorAbierto.tecla?.invoke(e) == true },
        ) {
            DisposableEffect(window) {
                window.minimumSize = Dimension(420, 560)
                if (ir != null) java.awt.EventQueue.invokeLater { atajos.irA(ir) }
                UnaSola.alIr { atajos.irA(it) }
                // El foco vuelve a la pieza que lo tenía: si se lo queda la ventana, las teclas no llegan a la app.
                UnaSola.alFrente = { v.estado.isMinimized = false; window.toFront(); (window.mostRecentFocusOwner ?: window).requestFocus() }
                val foco = object : WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) = sincronizarSiToca(app, 10)
                    override fun windowLostFocus(e: WindowEvent?) { guardarTodo(app); sincronizarSiToca(app, 2) }
                }
                window.addWindowFocusListener(foco)
                onDispose { window.removeWindowFocusListener(foco) }
            }
            val actividad = remember { object : Activity(app) {
                override fun startLockTask() = v.fijar(true)
                override fun stopLockTask() = v.fijar(false)
            } }
            val soltar = remember { object : DragAndDropTarget {
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    val d = event.dragData() as? DragData.FilesList ?: return false
                    v.abrir(d.readFiles().map { Uri.parse(it).archivo }.filter { it.isFile })
                    return true
                }
            } }
            val base = LocalDensity.current
            val oscuro by ModoOscuro.activo.collectAsState()
            CompositionLocalProvider(androidx.compose.ui.LocalSystemTheme provides (if (oscuro) androidx.compose.ui.SystemTheme.Dark else androidx.compose.ui.SystemTheme.Light), LocalContext provides actividad, LocalDensity provides Density(base.density * v.escala, base.fontScale)) {
                Box(
                    Modifier.fillMaxSize()
                        .onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) Atras.ir() }
                        .dragAndDropTarget({ it.dragData() is DragData.FilesList }, soltar),
                ) {
                    AppRaiz()
                    TemaCodice(prefs.tema) {
                        AvisoFlotante()
                        AvisoConAccion()
                        androidx.compose.animation.AnimatedVisibility(v.ayuda, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))) { AyudaAtajos { v.ayuda = false } }
                    }
                }
            }
        }
    }

    // La ventana ya se cerró y el editor dejó su texto en el repositorio: se guarda y se sincroniza.
    v.recordar()
    guardarTodo(app)
    Cierre.paso("sincronizar", 180)
    UnaSola.cerrando()
    if (app.preferencias.actual.carpetaSync.isNotBlank()) runBlocking { withTimeoutOrNull(20_000) { runCatching { Respaldos.sincronizar(app) } } }
    runBlocking { withTimeoutOrNull(20_000) { CopiaNube.siHaceFalta(app, 0) } }
    Cierre.paso("apagar la Musa y salir", 6)
    app.motor.liberar()
    exitProcess(0)
}

private fun androidx.compose.ui.input.key.KeyEvent.esEscape() =
    type == androidx.compose.ui.input.key.KeyEventType.KeyDown && key == androidx.compose.ui.input.key.Key.Escape

private fun sincronizarSiToca(app: CodiceApp, minutos: Int) {
    val pr = app.preferencias.actual
    if (pr.carpetaSync.isNotBlank() && System.currentTimeMillis() - pr.ultimaSync > minutos * 60_000L) app.alcance.launch {
        val r = runCatching { Respaldos.sincronizar(app) }.getOrElse { "No se pudo sincronizar: ${it.message}" }
        if (r.startsWith("No se pudo")) app.avisar(r)
    }
}

/** Lo último tecleado y el proyecto, al disco. */
private fun guardarTodo(app: CodiceApp) { com.saerling.codice.ui.EditorAbierto.guardarTodo(); app.repo.guardarAhora() }

/**
 * Con el cifrado activado (o si queda algo cifrado) hace falta la clave antes de abrir nada: empezar sin ella
 * dejaría los textos fuera de alcance. Con todo en claro, un llavero estropeado no impide entrar.
 */
private fun abrirClave() {
    @Suppress("UNCHECKED_CAST")
    val prefs = runCatching { Json.parse(File(Rutas.datos, "preferencias.json").readText()) as Map<String, Any?> }.getOrNull()
    if (prefs != null && prefs["cifrado"] == false && !CifradorKeystore.hayCifrados()) return
    while (true) {
        try { CifradorKeystore.obtener(); return } catch (e: Exception) {
            val r = JOptionPane.showOptionDialog(
                null, "Tus textos están cifrados y no pude leer la clave.\n${e.message}\n\nAbre tu llavero («Contraseñas y claves») y vuelve a intentarlo.\nSi borraste el llavero, esos textos ya no se pueden leer: puedes apartarlos y\nempezar de nuevo, y luego restaurar un respaldo .codice o sincronizar.",
                "Códice", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, arrayOf("Reintentar", "Apartar y empezar de nuevo", "Salir"), "Reintentar",
            )
            when (r) {
                0 -> {}
                1 -> if (JOptionPane.showConfirmDialog(null, "Los proyectos de este equipo pasarán a la carpeta «ilegibles» (no se borran). ¿Seguir?", "Códice", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) CifradorKeystore.apartarIlegibles()
                else -> exitProcess(1)
            }
        }
    }
}
