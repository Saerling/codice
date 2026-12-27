package com.saerling.codice.ui

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.Saver
import com.saerling.codice.datos.Proyecto
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.saerling.codice.CodiceApp

sealed interface Ruta {
    data object Escritorio : Ruta
    data object Biblioteca : Ruta
    data object Manuscrito : Ruta
    /** Con [buscar], se abre con esa búsqueda puesta. */
    data class Editor(val escenaId: String, val buscar: String = "") : Ruta
    data class Buscar(val consulta: String = "") : Ruta
    data object Mundo : Ruta
    data class ListaMundo(val tipo: String, val tipoPropio: String = "") : Ruta
    data class Ficha(val entidadId: String) : Ruta
    data object LineaTiempo : Ruta
    data class Relaciones(val modo: Int = 0) : Ruta
    data object Estaturas : Ruta
    data object Reparto : Ruta
    data object Plantillas : Ruta
    data object Musa : Ruta
    data object Modelo : Ruta
    data object Progreso : Ruta
    data object Ajustes : Ruta
    data object Apariencia : Ruta
    data class Lectura(val historiaId: String, val escenaId: String = "", val modo: Int = 0) : Ruta
    data class Exportar(val historiaId: String) : Ruta
    data object Papelera : Ruta
    data class Versiones(val escenaId: String) : Ruta
    data object Respaldos : Ruta
    /** Un ajuste con su nombre, para «Buscar o saltar a…»: abre Ajustes en su sección. No se queda en la pila. */
    data class Ajuste(val nombre: String) : Ruta

    /** Para recordar dónde estabas al girar el teléfono o si el sistema cierra la app. */
    fun guardar(): String = when (this) {
        is Editor -> "Editor\t$escenaId"
        is Buscar -> "Buscar\t$consulta"
        is ListaMundo -> "ListaMundo\t$tipo\t$tipoPropio"
        is Ficha -> "Ficha\t$entidadId"
        is Relaciones -> "Relaciones\t$modo"
        is Lectura -> "Lectura\t$historiaId\t$escenaId\t$modo"
        is Exportar -> "Exportar\t$historiaId"
        is Versiones -> "Versiones\t$escenaId"
        else -> SIMPLES.first { it.second == this }.first
    }

    companion object {
        private val SIMPLES: List<Pair<String, Ruta>> by lazy {
            listOf(
                "Escritorio" to Escritorio, "Biblioteca" to Biblioteca, "Manuscrito" to Manuscrito, "Mundo" to Mundo, "LineaTiempo" to LineaTiempo,
                "Estaturas" to Estaturas, "Reparto" to Reparto, "Plantillas" to Plantillas, "Musa" to Musa, "Modelo" to Modelo, "Progreso" to Progreso, "Ajustes" to Ajustes,
                "Apariencia" to Apariencia, "Papelera" to Papelera, "Respaldos" to Respaldos,
            )
        }

        fun leer(s: String): Ruta? {
            val d = s.split('\t')
            fun x(i: Int) = d.getOrElse(i) { "" }
            return when (d[0]) {
                "Editor" -> Editor(x(1))
                "Buscar" -> Buscar(x(1))
                "ListaMundo" -> ListaMundo(x(1), x(2))
                "Ficha" -> Ficha(x(1))
                "Relaciones" -> Relaciones(x(1).toIntOrNull() ?: 0)
                "Lectura" -> Lectura(x(1), x(2), x(3).toIntOrNull() ?: 0)
                "Exportar" -> Exportar(x(1))
                "Versiones" -> Versiones(x(1))
                else -> SIMPLES.firstOrNull { it.first == d[0] }?.second
            }
        }
    }
}

class Navegador(inicial: Ruta, private val interceptar: ((Ruta) -> Boolean)? = null) {
    val pila = mutableStateListOf(inicial)
    /** Si Inicio se abre en la portada (solo al entrar a la app o al tocar Inicio estando en Inicio). */
    var portada by mutableStateOf(false)
    val actual: Ruta get() = pila.last()
    fun ir(r: Ruta) {
        if (r is Ruta.Ajuste) { AjustesPc.ir(r.nombre); if (actual != Ruta.Ajustes) ir(Ruta.Ajustes); return }
        if (interceptar?.invoke(r) != true) pila.add(r)
    }
    fun raiz(r: Ruta) { if (interceptar?.invoke(r) != true) { pila.clear(); pila.add(r) } }
    fun reemplazar(r: Ruta) { pila[pila.lastIndex] = r }
    fun atras(): Boolean = if (pila.size > 1) { pila.removeAt(pila.lastIndex); true } else false

    /** Quita del camino de vuelta una pantalla cuyo contenido se borró. */
    fun olvidar(r: Ruta) { if (pila.any { it != r }) pila.removeAll { it == r } else atras() }

    fun guardar(): String = pila.joinToString("\n") { it.guardar() }
    /** Vuelve a donde estabas; lo que ya no existe se salta. */
    fun recuperar(s: String, pr: Proyecto) {
        val rutas = s.split('\n').mapNotNull { Ruta.leer(it) }.filter { r ->
            when (r) {
                is Ruta.Editor -> pr.escena(r.escenaId) != null
                is Ruta.Versiones -> pr.escena(r.escenaId) != null
                is Ruta.Ficha -> pr.entidad(r.entidadId) != null
                is Ruta.Lectura -> pr.historias.any { it.id == r.historiaId }
                is Ruta.Exportar -> pr.historias.any { it.id == r.historiaId }
                else -> true
            }
        }
        if (rutas.isNotEmpty()) { pila.clear(); pila.addAll(rutas) }
    }

    companion object {
        /** El de la pantalla principal, para los atajos de teclado de la versión de PC. */
        var principal: Navegador? = null
    }
}

/** Lo que se guarda para volver al mismo sitio: el proyecto y la pila de pantallas. */
internal class Regreso(var proyecto: String = "", var pila: String = "") {
    companion object { val Guardado = Saver<Regreso, List<String>>({ listOf(it.proyecto, it.pila) }, { Regreso(it[0], it[1]) }) }
}

@Composable
fun app(): CodiceApp = LocalContext.current.applicationContext as CodiceApp

@Composable
fun AppRaiz() {
    val a = app()
    val prefs by a.preferencias.prefs.collectAsState()
    val repo by a.biblioteca.actual.collectAsState()
    val sprint by a.sprint.collectAsState()
    val ctx = LocalContext.current
    val sprintActivo = sprint != null
    val fijada = remember { mutableStateOf(false) }
    LaunchedEffect(sprintActivo) {
        val act = ctx.actividad()
        if (sprintActivo && sprint?.fijado == true && !fijada.value) {
            fijada.value = runCatching { act?.startLockTask() }.isSuccess
        } else if (!sprintActivo && fijada.value) {
            runCatching { act?.stopLockTask() }
            fijada.value = false
        }
    }
    FuenteUI.familia = fuenteDe(prefs.fuenteInterfaz).familia

    // La portada recibe una sola vez: al cambiar de proyecto se vuelve al Escritorio.
    var recibido by rememberSaveable { mutableStateOf(false) }
    // Girar, plegar, cambiar entre día y noche o que el sistema cierre la app no te saca de donde estabas.
    val regreso = rememberSaveable(saver = Regreso.Guardado) { Regreso() }

    TemaCodice(prefs.tema) {
        // Al cambiar de proyecto o de idioma se recompone todo desde aquí.
        // Con el nombre y no el objeto: así, si el sistema cierra la app, lo recordado vuelve también.
        key(repo.base.name, a.biblioteca.aperturas, prefs.idioma) {
            if (!prefs.bienvenidaVista) {
                Box(Modifier.fillMaxSize()) { FondoLuz(); Box(Modifier.statusBarsPadding()) { PantallaBienvenida() } }
            } else if (repo.ilegible) {
                Box(Modifier.fillMaxSize()) { FondoLuz(); Box(Modifier.statusBarsPadding()) { PantallaIlegible() } }
            } else {
                Principal(enPortada = !recibido, regreso = regreso)
                DialogoSubir()
                if (repo.recuperado) AvisoRecuperado()
                LaunchedEffect(Unit) { recibido = true }
            }
        }
    }
}

/** La luz se queda quieta en el fondo; lo que se mueve es la pantalla de encima. */
@Composable
internal fun Principal(inicial: Ruta = Ruta.Escritorio, enPortada: Boolean = false, regreso: Regreso? = null) {
    val p = nord
    val repo = app().repo
    val nav = remember {
        Navegador(inicial).also {
            it.portada = enPortada; Navegador.principal = it
            if (regreso != null && regreso.proyecto == repo.base.name) it.recuperar(regreso.pila, repo.actual)
        }
    }
    if (regreso != null) { val pila = nav.guardar(); SideEffect { regreso.proyecto = repo.base.name; regreso.pila = pila } }
    val titulo = remember { TituloPlegado() }
    // En el PC, al volver a una pantalla sigue donde la dejaste (desplazamiento, filtros).
    val recuerdo = rememberSaveableStateHolder()
    val claves = nav.pila.mapIndexed { i, r -> "$i ${r.guardar()}" }
    val vistas = remember { mutableSetOf<String>() }
    if (ES_PC) LaunchedEffect(claves) { vistas.filter { !it.startsWith("0 ") && it !in claves }.forEach { recuerdo.removeState(it); vistas.remove(it) }; vistas += claves }
    BackHandler(enabled = nav.pila.size > 1) { nav.atras() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = maxWidth
        val alto = maxHeight
        // El menú lateral aguanta hasta 980 dp (un portátil a 130 %): ahí cede el estante, que también está en «Tus novelas» y en Inicio.
        val pc = ES_PC && ancho >= 980.dp
        val estante = ancho >= 1130.dp
        val anchoMenu = if (estante) ANCHO_MENU else ANCHO_MENU - 73.dp
        SideEffect { Pc.ancho = pc; Pc.angosto = ancho < 1200.dp }
        val menu = pc && !EditorAbierto.enFoco
        val util = if (menu) ancho - anchoMenu else ancho
        val tablet = util >= 840.dp
        FondoLuz()
        titulo.borde = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
        Row(Modifier.fillMaxSize()) {
        if (menu) MenuLateral(nav, estante)
        // Al cambiar de novela la pantalla nueva aparece, no salta.
        val entra = remember { androidx.compose.animation.core.Animatable(if (ES_PC && !enPortada) 0.4f else 1f) }
        LaunchedEffect(Unit) { if (entra.value < 1f) entra.animateTo(1f, tween(200)) }
        Box(Modifier.weight(1f).fillMaxHeight().then(if (entra.value < 1f) Modifier.alpha(entra.value) else Modifier)) {
        CompositionLocalProvider(LocalTitulo provides titulo) {
            AnimatedContent(
                nav.actual to nav.pila.size, Modifier.fillMaxSize().statusBarsPadding(), label = "pantalla", contentKey = { if (tablet && it.first is Ruta.Editor) "tres" else if (pc && (it.first is Ruta.ListaMundo || it.first is Ruta.Ficha)) "columnas" else it.first },
                transitionSpec = {
                    // Entrar crece un poco; volver encoge. Entre pestañas solo cambia el contenido.
                    val d = targetState.second.compareTo(initialState.second)
                    (fadeIn(tween(200)) + scaleIn(spring(0.8f, 380f), 1f - 0.05f * d)) togetherWith (fadeOut(tween(110)) + scaleOut(tween(200), 1f + 0.03f * d)) using null
                },
            ) { (r, n) ->
                if (tablet && r is Ruta.Editor) TresPaneles(nav, r, conIndice = if (ES_PC) util >= 1000.dp && (Pc.indice ?: (util >= 1500.dp)) else util >= 1100.dp, indiceCabe = ES_PC && util >= 1000.dp)
                else if (pc && (r is Ruta.ListaMundo || r is Ruta.Ficha)) ColumnasMundo(nav, r) { recuerdo.SaveableStateProvider("${n - 1} ${r.guardar()}") { Pantalla(nav, r) } }
                else if (ES_PC) recuerdo.SaveableStateProvider("${n - 1} ${r.guardar()}") { Pantalla(nav, r) }
                else Pantalla(nav, r)
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            titulo.fuera && ES_PC, Modifier.align(Alignment.TopStart),
            enter = slideInVertically(spring(0.85f, 420f)) { -it } + fadeIn(tween(120)), exit = slideOutVertically(tween(160)) { -it } + fadeOut(tween(120)),
        ) {
            // En el PC, una franja de lado a lado: lo que sube pasa por debajo y no queda nada a medio tapar.
            // Lleva la misma luz del fondo, puesta en su sitio, así que parece el fondo mismo.
            Box(Modifier.fillMaxWidth().height(52.dp).clipToBounds()) {
                val corrido = if (menu) anchoMenu else 0.dp
                Box(Modifier.layout { m, c -> val f = m.measure(Constraints.fixed(ancho.roundToPx(), alto.roundToPx())); layout(c.maxWidth, c.maxHeight) { f.place(-corrido.roundToPx(), 0) } }.luz())
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(p.linea))
            }
            Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, onClick = {}).height(52.dp).columna().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(CircleShape).clickable(enabled = titulo.volver != null) { titulo.volver?.invoke() }.height(36.dp).padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (titulo.volver != null) Icon(Iconos.atras, t("Atrás"), tint = p.texto, modifier = Modifier.size(18.dp))
                    Text(titulo.texto, style = Tipo.pestana, color = p.texto, maxLines = 1)
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            titulo.fuera && !ES_PC, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp),
            enter = slideInVertically(spring(0.75f, 400f)) { -2 * it } + fadeIn(), exit = slideOutVertically(tween(180)) { -2 * it } + fadeOut(),
        ) {
            Row(Modifier.clip(CircleShape).background(p.vidrio).height(44.dp).clickable(enabled = titulo.volver != null) { titulo.volver?.invoke() }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (titulo.volver != null) Icon(Iconos.atras, t("Atrás"), tint = p.texto, modifier = Modifier.size(18.dp))
                Text(titulo.texto, style = Tipo.pestana, color = p.texto, maxLines = 1)
            }
        }
        }
        }
        if (ES_PC && EditorAbierto.enFoco && nav.actual is Ruta.Editor) BordeDeFoco()
        if (ES_PC) androidx.compose.animation.AnimatedVisibility(Pc.saltar, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(130))) { SaltoRapido(nav) }
        if (ES_PC) FormulariosDeCrear(nav)
        if (!pc && nav.actual !is Ruta.Editor && nav.actual !is Ruta.Lectura) {
            Dock(nav, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp))
        }
    }
}

@Composable
fun Pantalla(nav: Navegador, r: Ruta) {
    when (r) {
        Ruta.Escritorio -> PantallaEscritorio(nav)
        Ruta.Biblioteca -> PantallaBiblioteca(nav)
        Ruta.Manuscrito -> PantallaManuscrito(nav)
        is Ruta.Editor -> PantallaEditor(nav, r.escenaId, r.buscar)
        is Ruta.Buscar -> PantallaBuscar(nav, r.consulta)
        Ruta.Mundo -> PantallaMundo(nav)
        is Ruta.ListaMundo -> PantallaListaMundo(nav, r.tipo, r.tipoPropio)
        is Ruta.Ficha -> PantallaFicha(nav, r.entidadId)
        Ruta.LineaTiempo -> PantallaLineaTiempo(nav)
        is Ruta.Relaciones -> PantallaRelaciones(nav, r.modo)
        Ruta.Estaturas -> PantallaEstaturas(nav)
        Ruta.Reparto -> PantallaReparto(nav)
        Ruta.Plantillas -> PantallaPlantillas(nav)
        Ruta.Musa -> PantallaMusa(nav)
        Ruta.Modelo -> PantallaModelo(nav)
        Ruta.Progreso -> PantallaProgreso(nav)
        Ruta.Ajustes, is Ruta.Ajuste -> PantallaAjustes(nav)
        Ruta.Apariencia -> PantallaApariencia(nav)
        is Ruta.Lectura -> PantallaLectura(nav, r.historiaId, r.escenaId, r.modo)
        is Ruta.Exportar -> PantallaExportar(nav, r.historiaId)
        Ruta.Papelera -> PantallaPapelera(nav)
        is Ruta.Versiones -> PantallaVersiones(nav, r.escenaId)
        Ruta.Respaldos -> PantallaRespaldos(nav)
    }
}

/**
 * Tablet y PC (≥ 840 dp): el editor y, a la derecha, el mundo o la Musa. Desde 1100 dp cabe además el manuscrito a la
 * izquierda. Con el modo foco queda solo la hoja.
 */
@Composable
private fun TresPaneles(nav: Navegador, ruta: Ruta.Editor, conIndice: Boolean, indiceCabe: Boolean) {
    val p = nord
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    var panel by rememberSaveable { mutableStateOf(if (ES_PC) 3 else 0) }
    val izquierda = remember { Navegador(Ruta.Manuscrito) { r -> if (r is Ruta.Editor) { nav.reemplazar(r); true } else false } }
    val alAbrir: (Ruta) -> Boolean = { r -> if (r is Ruta.Editor) { nav.reemplazar(r); true } else false }
    val derecha = rememberSaveable(saver = Saver<Navegador, String>({ it.guardar() }, { s -> Navegador(Ruta.Mundo, alAbrir).also { it.recuperar(s, a.repo.actual) } })) { Navegador(Ruta.Mundo, alAbrir) }
    if (ES_PC) androidx.compose.runtime.DisposableEffect(Unit) { EditorAbierto.hayPanel = true; onDispose { EditorAbierto.hayPanel = false; EditorAbierto.ficha = "" } }
    CompositionLocalProvider(LocalTitulo provides null) { Row(Modifier.fillMaxSize()) {
        if (conIndice && !EditorAbierto.enFoco) {
            Box(Modifier.width(300.dp).fillMaxHeight()) { Pantalla(izquierda, izquierda.actual) }
            Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        }
        Box(Modifier.weight(1f).fillMaxHeight()) { CompositionLocalProvider(LocalIndice provides if (indiceCabe) conIndice else null) { PantallaEditor(nav, ruta.escenaId, ruta.buscar) } }
        if (!EditorAbierto.enFoco) Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        if (!EditorAbierto.enFoco) Box(Modifier.width(if (ES_PC) 320.dp else 340.dp).fillMaxHeight()) { Column(Modifier.fillMaxSize()) {
            val pestanas: @Composable () -> Unit = {
                Chip("Mundo", elegido(panel == 0), Iconos.mundo) { panel = 0; derecha.raiz(Ruta.Mundo) }
                Chip("Cronología", elegido(panel == 1), Iconos.tiempo) { panel = 1; derecha.raiz(Ruta.LineaTiempo) }
                if (!pr.ajustes.iaApagada) Chip("Musa", elegido(panel == 2), Iconos.chispa) { panel = 2; derecha.raiz(Ruta.Musa) }
            }
            if (ES_PC) {
                // Los avisos no salen sobre la hoja: la pestaña dice cuántos hay.
                val n = if (pr.ajustes.iaApagada) 0 else pr.avisosAbiertos.count { it.escenaId == ruta.escenaId }
                val orden = if (pr.ajustes.iaApagada) listOf(3, 0, 1) else listOf(3, 0, 1, 2)
                Box(Modifier.fillMaxWidth().sinFoco().padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Segmentado(listOf(if (n > 0) "${t("Margen")} · $n" else t("Margen"), t("Mundo"), t("Tiempo"), t("Musa")).take(orden.size), orden.indexOf(panel).coerceAtLeast(0)) { i ->
                        panel = orden[i]
                        when (panel) { 0 -> derecha.raiz(Ruta.Mundo); 1 -> derecha.raiz(Ruta.LineaTiempo); 2 -> derecha.raiz(Ruta.Musa) }
                    }
                }
            }
            else Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { pestanas() }
            Box(Modifier.weight(1f)) {
                BackHandler(enabled = panel != 3 && derecha.pila.size > 1) { derecha.atras() }
                if (panel == 3) PanelMargen(nav, ruta.escenaId) else Pantalla(derecha, derecha.actual)
            }
        }
            if (ES_PC) {
                // La ficha entra por la derecha, encima: lo que había en el panel sigue ahí al cerrarla.
                val ficha = pr.entidad(EditorAbierto.ficha)
                var ultima by remember { mutableStateOf(ficha) }
                if (ficha != null && ultima != ficha) ultima = ficha
                BackHandler(enabled = ficha != null) { EditorAbierto.ficha = "" }
                androidx.compose.animation.AnimatedVisibility(ficha != null, enter = androidx.compose.animation.slideInHorizontally(spring(0.8f, 420f)) { it / 6 } + fadeIn(tween(140)), exit = androidx.compose.animation.slideOutHorizontally(tween(160)) { it / 6 } + fadeOut(tween(130))) {
                    ultima?.let { e -> FichaAlLado(pr, e, { EditorAbierto.ficha = it }, { EditorAbierto.ficha = ""; if (it != ruta.escenaId) nav.reemplazar(Ruta.Editor(it)) }, { nav.ir(Ruta.Ficha(e.id)) }, { EditorAbierto.ficha = "" }) }
                }
            }
        }
    } }
}

private enum class Seccion { INICIO, MANUSCRITO, MUNDO, MUSA }

private fun seccionDe(r: Ruta): Seccion = when (r) {
    Ruta.Escritorio, Ruta.Progreso, Ruta.Ajustes, is Ruta.Ajuste, Ruta.Apariencia, Ruta.Biblioteca, Ruta.Respaldos -> Seccion.INICIO
    Ruta.Manuscrito, is Ruta.Editor, is Ruta.Buscar, is Ruta.Exportar, Ruta.Papelera, is Ruta.Versiones, is Ruta.Lectura -> Seccion.MANUSCRITO
    Ruta.Mundo, is Ruta.ListaMundo, is Ruta.Ficha, Ruta.LineaTiempo, is Ruta.Relaciones, Ruta.Estaturas, Ruta.Reparto, Ruta.Plantillas -> Seccion.MUNDO
    Ruta.Musa, Ruta.Modelo -> Seccion.MUSA
}

/** Píldora de vidrio con las cuatro pestañas (la elegida dice su palabra) y, aparte, la esfera de escribir. Sin IA, la última abre la lectura. */
@Composable
private fun Dock(nav: Navegador, modifier: Modifier) {
    val p = nord
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    val sec = seccionDe(nav.actual)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.shadow(12.dp, CircleShape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x40000000)).clip(CircleShape).background(p.vidrio).height(52.dp).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ItemDock(Iconos.inicio, t("Inicio"), sec == Seccion.INICIO) { if (nav.actual == Ruta.Escritorio) nav.portada = !nav.portada else { nav.portada = false; nav.raiz(Ruta.Escritorio) } }
            ItemDock(Iconos.libro, t("Manuscrito"), sec == Seccion.MANUSCRITO) { nav.raiz(Ruta.Manuscrito) }
            ItemDock(Iconos.mundo, t("Mundo"), sec == Seccion.MUNDO) { nav.raiz(Ruta.Mundo) }
            if (pr.ajustes.iaApagada) ItemDock(Iconos.tarjetas, t("Leer"), false) { nav.ir(Ruta.Lectura(pr.historia?.id.orEmpty())) }
            else ItemDock(Iconos.chispa, t("Musa"), sec == Seccion.MUSA) { nav.raiz(Ruta.Musa) }
        }
        Box(
            Modifier.toque {
                val r = a.repo.actual
                val id = r.ultimaEscenaId.takeIf { r.escena(it) != null } ?: r.escenasDe(r.historia?.id.orEmpty()).firstOrNull()?.third?.id.orEmpty()
                if (id.isNotBlank()) nav.ir(Ruta.Editor(id))
            }.shadow(12.dp, CircleShape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x40000000)).size(52.dp).clip(CircleShape).background(p.lleno),
            contentAlignment = Alignment.Center,
        ) { Icon(Iconos.pluma, t("Escribir"), tint = p.sobreLleno, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun ItemDock(icono: ImageVector, descripcion: String, activo: Boolean, alPulsar: () -> Unit) {
    val p = nord
    val fondo by animateColorAsState(if (activo) p.lleno else p.lleno.copy(alpha = 0f), label = "pestana")
    Box(
        Modifier.toque(Role.Tab, alPulsar = alPulsar).semantics { selected = activo }.animateContentSize(spring(0.7f, 420f)).height(40.dp).clip(CircleShape).background(fondo)
            .then(if (activo) Modifier.padding(horizontal = 16.dp) else Modifier.width(46.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (activo) Text(descripcion, style = Tipo.pestana, color = p.sobreLleno, maxLines = 1)
        else Icon(icono, descripcion, tint = p.texto2, modifier = Modifier.size(22.dp))
    }
}

fun Context.actividad(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
