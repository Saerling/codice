package com.saerling.codice.ui

/* Ajustes en el PC: secciones a la izquierda, solo la elegida a la derecha y «Buscar ajuste».
   Apariencia y Respaldos son secciones de aquí. En el celular siguen siendo pantallas aparte. */

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.saerling.codice.util.Texto
import kotlinx.coroutines.delay

enum class SeccionAjuste(val nombre: String, val icono: ImageVector) {
    PROYECTO("Proyecto", Iconos.libro), APARIENCIA("Apariencia", Iconos.paleta), ESCRITURA("Escritura", Iconos.pluma), MUSA("La Musa", Iconos.chispa),
    COPIAS("Copias", Iconos.nube), ATAJOS("Atajos", Iconos.lineas), ACERCA("Acerca de Códice", Iconos.escudo),
}

/** Dónde quedaste en Ajustes. Vive fuera de la pantalla: cambiar de idioma la rehace entera y no debe sacarte de tu sitio. */
object AjustesPc {
    var seccion by mutableStateOf(SeccionAjuste.PROYECTO)
    /** El ajuste que se acaba de buscar: se pone a la vista y se enciende un momento. */
    var hallado by mutableStateOf("")
    private val rollos = HashMap<SeccionAjuste, ScrollState>()
    fun rollo(s: SeccionAjuste) = rollos.getOrPut(s) { ScrollState(0) }

    /** Cada ajuste, su sección y otras palabras con que alguien lo buscaría. */
    val lista: List<Triple<String, SeccionAjuste, String>> = listOf(
        Triple("Título", SeccionAjuste.PROYECTO, "nombre novela"), Triple("Autor o seudónimo", SeccionAjuste.PROYECTO, "firma"), Triple("Género", SeccionAjuste.PROYECTO, ""),
        Triple("Resumen (la Musa lo usa como contexto)", SeccionAjuste.PROYECTO, "sinopsis"), Triple("Proyectos e historias", SeccionAjuste.PROYECTO, "novelas cambiar au"), Triple("Papelera", SeccionAjuste.PROYECTO, "borrado eliminado recuperar"),
        Triple("Idioma", SeccionAjuste.APARIENCIA, "english ingles portugues español language"), Triple("Tema", SeccionAjuste.APARIENCIA, "color oscuro claro noche dia fondo"), Triple("Fuente del manuscrito", SeccionAjuste.APARIENCIA, "letra tipografia"),
        Triple("Fuente de la interfaz", SeccionAjuste.APARIENCIA, "letra tipografia menus"), Triple("Tamaño", SeccionAjuste.APARIENCIA, "letra grande zoom"), Triple("Interlineado", SeccionAjuste.APARIENCIA, "espacio renglones"),
        Triple("Ancho del texto en tablet", SeccionAjuste.APARIENCIA, "hoja columna margen"), Triple("Sangría de primera línea", SeccionAjuste.APARIENCIA, "parrafo"), Triple("Espacio entre párrafos al exportar y leer", SeccionAjuste.APARIENCIA, "ao3 web"),
        Triple("Corrector ortográfico", SeccionAjuste.ESCRITURA, "ortografia errores diccionario"), Triple("Rayas de diálogo", SeccionAjuste.ESCRITURA, "guion"), Triple("Modo máquina de escribir", SeccionAjuste.ESCRITURA, "centrar linea"),
        Triple("Colorear diálogos", SeccionAjuste.ESCRITURA, "personajes color"), Triple("Muletillas", SeccionAjuste.ESCRITURA, "palabras repetidas"),
        Triple("Inteligencia artificial (este proyecto)", SeccionAjuste.MUSA, "ia apagar taller lectora"), Triple("Consultar Wikipedia", SeccionAjuste.MUSA, "internet"), Triple("Modelo y rendimiento", SeccionAjuste.MUSA, "descargar gpu gemma"),
        Triple("Respaldo con un toque", SeccionAjuste.COPIAS, "copia guardar restaurar codice"), Triple("En tu Google Drive", SeccionAjuste.COPIAS, "nube drive dropbox nextcloud"), Triple("Respaldo automático", SeccionAjuste.COPIAS, "copia diaria"),
        Triple("Celular y tablet sin cuenta", SeccionAjuste.COPIAS, "sincronizar syncthing telefono"), Triple("Cifrar mis textos", SeccionAjuste.COPIAS, "privacidad clave seguridad"),
        Triple("Atajos de teclado", SeccionAjuste.ATAJOS, "teclas ctrl"), Triple("Actualizaciones", SeccionAjuste.ACERCA, "version nueva"), Triple("Ver la bienvenida otra vez", SeccionAjuste.ACERCA, "inicio tutorial"),
    )

    fun buscar(q: String): List<Triple<String, SeccionAjuste, String>> {
        val n = Texto.normalizar(q.trim())
        return if (n.isEmpty()) emptyList() else lista.filter { (a, s, c) -> Texto.normalizar("${t(a)} $a ${t(s.nombre)} $c").contains(n) }.sortedBy { !Texto.normalizar(t(it.first)).startsWith(n) }.take(8)
    }

    fun ir(ajuste: String) {
        val a = lista.firstOrNull { it.first == ajuste } ?: return
        seccion = a.second; hallado = ajuste
    }
}

/** Un ajuste que «Buscar ajuste» sabe encontrar. En el celular no pinta nada. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Hallable(nombre: String, contenido: @Composable () -> Unit) {
    if (!ES_PC) { contenido(); return }
    val este = AjustesPc.hallado == nombre
    val traer = remember { BringIntoViewRequester() }
    val fondo by animateColorAsState(nord.acento.copy(alpha = if (este) 0.18f else 0f), tween(if (este) 180 else 600), label = "hallado")
    if (este) LaunchedEffect(Unit) { delay(60); runCatching { traer.bringIntoView() }; delay(1400); AjustesPc.hallado = "" }
    Column(Modifier.bringIntoViewRequester(traer).clip(RoundedCornerShape(14.dp)).background(fondo)) { contenido() }
}

/** Guarda solo, un momento después de dejar de escribir, y sin esperar al salir de la pantalla o de la app. */
@Composable
fun GuardarSolo(vararg claves: Any?, guardar: () -> Unit) {
    val g by rememberUpdatedState(guardar)
    LaunchedEffect(*claves) { delay(450); g() }
    DisposableEffect(Unit) {
        val f = { g() }
        EditorAbierto.pendientes.add(f)
        onDispose { EditorAbierto.pendientes.remove(f); f() }
    }
}

@Composable
fun AjustesConSecciones(nav: Navegador) {
    val p = nord
    var q by remember { mutableStateOf("") }
    var cual by remember { mutableIntStateOf(0) }
    val hallados = AjustesPc.buscar(q)
    fun abrir(ajuste: String) { q = ""; cual = 0; AjustesPc.ir(ajuste) }
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (nav.pila.size > 1) { BotonIcono(Iconos.atras, t("Volver")) { nav.atras() }; Spacer(Modifier.width(16.dp)) }
            Text("Ajustes", style = Tipo.titulo, color = p.texto, modifier = Modifier.weight(1f))
            Campo(q, { q = it; cual = 0 }, "Buscar ajuste", Modifier.width(280.dp).onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || q.isEmpty()) false else when (e.key) {
                    Key.DirectionDown -> { cual = (cual + 1).coerceAtMost(hallados.lastIndex.coerceAtLeast(0)); true }
                    Key.DirectionUp -> { cual = (cual - 1).coerceAtLeast(0); true }
                    Key.Escape -> { q = ""; true }
                    else -> false
                }
            }, icono = Iconos.buscar, alEnter = { hallados.getOrNull(cual)?.let { abrir(it.first) } })
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Indice { q = "" }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (q.isNotBlank()) Tarjeta(Modifier.widthIn(max = ANCHO_SECCION).fillMaxWidth()) {
                    if (hallados.isEmpty()) Text("Ningún ajuste se llama así.", style = Tipo.cuerpo, color = p.tenue)
                    hallados.forEachIndexed { i, (nombre, s, _) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (i == cual) p.control else p.control.copy(alpha = 0f)).clickable { abrir(nombre) }.heightIn(min = 46.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(s.icono, null, tint = p.texto, modifier = Modifier.size(18.dp))
                            Text(nombre, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
                            Text(s.nombre, style = Tipo.pequeno, color = p.tenue)
                        }
                    }
                } else AnimatedContent(
                    AjustesPc.seccion, label = "seccion",
                    transitionSpec = { (fadeIn(tween(180)) + slideInVertically(spring(0.82f, 420f)) { if (targetState > initialState) 24 else -24 }) togetherWith fadeOut(tween(90)) using null },
                ) { s ->
                    if (s == SeccionAjuste.APARIENCIA) AparienciaConMuestra()
                    else Column(
                        Modifier.fillMaxSize().verticalScroll(AjustesPc.rollo(s)).padding(bottom = 24.dp).widthIn(max = ANCHO_SECCION),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (s) {
                            SeccionAjuste.PROYECTO -> TarjetaProyecto(nav)
                            SeccionAjuste.ESCRITURA -> TarjetaEscritura()
                            SeccionAjuste.MUSA -> TarjetaIa(nav)
                            SeccionAjuste.COPIAS -> CuerpoRespaldos()
                            SeccionAjuste.ATAJOS -> Tarjeta(Modifier.fillMaxWidth()) { Hallable("Atajos de teclado") { Etiqueta("Atajos de teclado", Modifier.padding(bottom = 8.dp)) }; ListaDeAtajos() }
                            else -> TarjetasAcerca()
                        }
                    }
                }
            }
        }
    }
}

private val ANCHO_SECCION = 760.dp
private val ALTO_FILA = 42.dp
private val HUECO_FILA = 4.dp

/** La lista de secciones; la marca resbala hasta la elegida. */
@Composable
private fun Indice(alTocar: () -> Unit) {
    val p = nord
    val en by animateFloatAsState(AjustesPc.seccion.ordinal.toFloat(), spring(0.78f, 420f), label = "seccion")
    Box(Modifier.width(196.dp)) {
        Box(Modifier.offset { IntOffset(0, ((ALTO_FILA + HUECO_FILA).toPx() * en).toInt()) }.fillMaxWidth().height(ALTO_FILA).clip(RoundedCornerShape(14.dp)).background(p.lleno))
        Column(verticalArrangement = Arrangement.spacedBy(HUECO_FILA)) {
            SeccionAjuste.entries.forEach { s ->
                val si = s == AjustesPc.seccion
                val color by animateColorAsState(if (si) p.sobreLleno else p.texto, label = "seccion")
                Row(
                    Modifier.fillMaxWidth().height(ALTO_FILA).toque(Role.Tab) { alTocar(); AjustesPc.seccion = s }.semantics { selected = si }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(s.icono, null, tint = color, modifier = Modifier.size(18.dp))
                    Text(s.nombre, style = Tipo.cuerpo, color = color, maxLines = 1)
                }
            }
        }
    }
}

/** Los controles se corren; la muestra se queda quieta al lado, para ver qué cambia. */
@Composable
private fun AparienciaConMuestra() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val dos = maxWidth >= 600.dp
    val muestra = if (maxWidth >= 860.dp) 360.dp else 280.dp
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).widthIn(max = 620.dp).verticalScroll(AjustesPc.rollo(SeccionAjuste.APARIENCIA)).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!dos) Muestra(Modifier.fillMaxWidth())
            Tarjeta(Modifier.fillMaxWidth()) { Hallable("Idioma") { Etiqueta("Idioma"); FilaIdioma() } }
            ControlesApariencia()
        }
        if (dos) Muestra(Modifier.width(muestra).padding(bottom = 24.dp))
    }
}

/* ---------------- Atajos ---------------- */

/** Todo lo que hace el teclado en el PC. Sale en F1 y en Ajustes; las teclas viven en escritorio/Atajos.kt, ui/Teclado.kt y el editor. */
val ATAJOS: List<Pair<String, List<Pair<String, String>>>> = listOf(
    "Moverte" to listOf(
        "Ctrl 1 … 6" to "Inicio, Manuscrito, Mundo, Relaciones, Musa, Leer",
        "Ctrl K" to "Buscar o saltar a…",
        "Ctrl E" to "Seguir escribiendo",
        "Ctrl L" to "Leer la historia",
        "Ctrl ," to "Ajustes",
        "Esc  ·  Alt ←" to "Volver",
    ),
    "Escribir" to listOf(
        "Ctrl B  ·  Ctrl I" to "Negrita y cursiva",
        "Ctrl Mayús -" to "Raya de diálogo —",
        "Ctrl Z  ·  Ctrl Mayús Z" to "Deshacer y rehacer",
        "Ctrl F" to "Buscar y reemplazar en el capítulo",
        "Ctrl Mayús F" to "Modo foco",
        "Ctrl S" to "Guardar ya",
    ),
    "La app" to listOf(
        "Ctrl O" to "Abrir .codice o importar capítulos",
        "Ctrl Mayús E" to "Exportar",
        "Ctrl +  ·  Ctrl -" to "Agrandar o achicar todo",
        "Ctrl 0" to "Tamaño normal",
        "F11" to "Pantalla completa",
        "Ctrl Q" to "Salir",
        "F1" to "Esta ayuda",
    ),
)

@Composable
fun ListaDeAtajos(dos: Boolean = false) {
    if (dos) Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        GruposDeAtajos(ATAJOS.take(2), Modifier.weight(1f))
        GruposDeAtajos(ATAJOS.drop(2), Modifier.weight(1f))
    } else GruposDeAtajos(ATAJOS, Modifier)
}

@Composable
private fun GruposDeAtajos(grupos: List<Pair<String, List<Pair<String, String>>>>, modifier: Modifier) {
    val p = nord
    Column(modifier) {
        grupos.forEachIndexed { i, (grupo, filas) ->
            Text(grupo, style = Tipo.fuerte, color = p.tenue, modifier = Modifier.padding(top = if (i == 0) 0.dp else 16.dp, bottom = 4.dp))
            filas.forEach { (teclas, que) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(que, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
                    teclas.split("  ·  ").forEach { Tecla(t(it), color = p.texto2) }
                }
            }
        }
    }
}

/* ---------------- El reloj de la Musa ---------------- */

/** Lo que mueve a la esfera y sus hilos. Avanza solo mientras [rememberPulso] está activo; en reposo no gasta nada. */
class Pulso {
    var tiempo by androidx.compose.runtime.mutableFloatStateOf(1.4f)
    var giro by androidx.compose.runtime.mutableFloatStateOf(0.5f)
    /** De 0 (quieta) a 1 (pensando). */
    var fuerza by androidx.compose.runtime.mutableFloatStateOf(0f)
}

/** [meta] es cuánto se mueve, de 0 a 1. Arranca y se detiene poco a poco, sin saltos. */
@Composable
fun rememberPulso(meta: Float): Pulso {
    val pulso = remember { Pulso() }
    LaunchedEffect(meta) {
        var antes = androidx.compose.runtime.withFrameNanos { it }
        while (meta > 0f || pulso.fuerza > 0.004f) {
            // Unos 25 cuadros por segundo bastan.
            delay(32)
            val ahora = androidx.compose.runtime.withFrameNanos { it }
            val dt = ((ahora - antes) / 1_000_000_000f).coerceAtMost(0.1f)
            antes = ahora
            pulso.fuerza += (meta - pulso.fuerza) * (1f - kotlin.math.exp(-4f * dt))
            pulso.tiempo += dt * pulso.fuerza
            pulso.giro += dt * 1.3f * pulso.fuerza
        }
        pulso.fuerza = 0f
    }
    return pulso
}
