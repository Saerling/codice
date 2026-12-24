package com.saerling.codice.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.saerling.codice.CodiceApp

sealed interface Ruta {
    data object Escritorio : Ruta
    data object Biblioteca : Ruta
    data object Manuscrito : Ruta
    data class Editor(val escenaId: String) : Ruta
    data object Mundo : Ruta
    data class ListaMundo(val tipo: String, val tipoPropio: String = "") : Ruta
    data class Ficha(val entidadId: String) : Ruta
    data object LineaTiempo : Ruta
    data class Relaciones(val modo: Int = 0) : Ruta
    data object Estaturas : Ruta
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
}

class Navegador(inicial: Ruta, private val interceptar: ((Ruta) -> Boolean)? = null) {
    val pila = mutableStateListOf(inicial)
    val actual: Ruta get() = pila.last()
    fun ir(r: Ruta) { if (interceptar?.invoke(r) != true) pila.add(r) }
    fun raiz(r: Ruta) { if (interceptar?.invoke(r) != true) { pila.clear(); pila.add(r) } }
    fun reemplazar(r: Ruta) { pila[pila.lastIndex] = r }
    fun atras(): Boolean = if (pila.size > 1) { pila.removeAt(pila.lastIndex); true } else false

    companion object {
        /** El de la pantalla principal, para los atajos de teclado de la versión de PC. */
        var principal: Navegador? = null
    }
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

    TemaCodice(prefs.tema) {
        val p = nord
        // Al cambiar de proyecto, de fuente o de idioma se recompone todo desde aquí.
        key(repo, prefs.fuenteInterfaz, prefs.idioma) {
            if (!prefs.bienvenidaVista) {
                Box(Modifier.fillMaxSize().background(p.fondo).statusBarsPadding()) { PantallaBienvenida() }
            } else {
                Principal()
            }
        }
    }
}

@Composable
internal fun Principal(inicial: Ruta = Ruta.Escritorio) {
    val p = nord
    val nav = remember { Navegador(inicial).also { Navegador.principal = it } }
    BackHandler(enabled = nav.pila.size > 1) { nav.atras() }
    BoxWithConstraints(Modifier.fillMaxSize().background(p.fondo)) {
        val tablet = maxWidth >= 840.dp
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            val r = nav.actual
            if (tablet && r is Ruta.Editor) TresPaneles(nav, r.escenaId) else Pantalla(nav, r)
        }
        if (nav.actual !is Ruta.Editor && nav.actual !is Ruta.Lectura) {
            Dock(nav, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp))
        }
    }
}

@Composable
fun Pantalla(nav: Navegador, r: Ruta) {
    when (r) {
        Ruta.Escritorio -> PantallaEscritorio(nav)
        Ruta.Biblioteca -> PantallaBiblioteca(nav)
        Ruta.Manuscrito -> PantallaManuscrito(nav)
        is Ruta.Editor -> PantallaEditor(nav, r.escenaId)
        Ruta.Mundo -> PantallaMundo(nav)
        is Ruta.ListaMundo -> PantallaListaMundo(nav, r.tipo, r.tipoPropio)
        is Ruta.Ficha -> PantallaFicha(nav, r.entidadId)
        Ruta.LineaTiempo -> PantallaLineaTiempo(nav)
        is Ruta.Relaciones -> PantallaRelaciones(nav, r.modo)
        Ruta.Estaturas -> PantallaEstaturas(nav)
        Ruta.Plantillas -> PantallaPlantillas(nav)
        Ruta.Musa -> PantallaMusa(nav)
        Ruta.Modelo -> PantallaModelo(nav)
        Ruta.Progreso -> PantallaProgreso(nav)
        Ruta.Ajustes -> PantallaAjustes(nav)
        Ruta.Apariencia -> PantallaApariencia(nav)
        is Ruta.Lectura -> PantallaLectura(nav, r.historiaId, r.escenaId, r.modo)
        is Ruta.Exportar -> PantallaExportar(nav, r.historiaId)
        Ruta.Papelera -> PantallaPapelera(nav)
        is Ruta.Versiones -> PantallaVersiones(nav, r.escenaId)
        Ruta.Respaldos -> PantallaRespaldos(nav)
    }
}

/**
 * Tablet (≥ 840 dp): manuscrito a la izquierda, el editor al centro y el mundo o la Musa a la
 * derecha, sin perder la escena de vista.
 */
@Composable
private fun TresPaneles(nav: Navegador, escenaId: String) {
    val p = nord
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    var panel by remember { mutableStateOf(0) }
    val izquierda = remember { Navegador(Ruta.Manuscrito) { r -> if (r is Ruta.Editor) { nav.reemplazar(r); true } else false } }
    val derecha = remember { Navegador(Ruta.Mundo) { r -> if (r is Ruta.Editor) { nav.reemplazar(r); true } else false } }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(300.dp).fillMaxHeight().background(p.fondo)) { Pantalla(izquierda, izquierda.actual) }
        Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        Box(Modifier.weight(1f).fillMaxHeight()) { PantallaEditor(nav, escenaId) }
        Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        Column(Modifier.width(340.dp).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Mundo", if (panel == 0) TonoChip.ACENTO else TonoChip.NEUTRO, Iconos.mundo) { panel = 0; derecha.raiz(Ruta.Mundo) }
                Chip("Cronología", if (panel == 1) TonoChip.ACENTO else TonoChip.NEUTRO, Iconos.tiempo) { panel = 1; derecha.raiz(Ruta.LineaTiempo) }
                if (!pr.ajustes.iaApagada) Chip("Musa", if (panel == 2) TonoChip.ACENTO else TonoChip.NEUTRO, Iconos.chispa) { panel = 2; derecha.raiz(Ruta.Musa) }
            }
            Box(Modifier.weight(1f)) {
                BackHandler(enabled = derecha.pila.size > 1) { derecha.atras() }
                Pantalla(derecha, derecha.actual)
            }
        }
    }
}

private enum class Seccion { INICIO, MANUSCRITO, MUNDO, MUSA }

private fun seccionDe(r: Ruta): Seccion = when (r) {
    Ruta.Escritorio, Ruta.Progreso, Ruta.Ajustes, Ruta.Apariencia, Ruta.Biblioteca, Ruta.Respaldos -> Seccion.INICIO
    Ruta.Manuscrito, is Ruta.Editor, is Ruta.Exportar, Ruta.Papelera, is Ruta.Versiones, is Ruta.Lectura -> Seccion.MANUSCRITO
    Ruta.Mundo, is Ruta.ListaMundo, is Ruta.Ficha, Ruta.LineaTiempo, is Ruta.Relaciones, Ruta.Estaturas, Ruta.Plantillas -> Seccion.MUNDO
    Ruta.Musa, Ruta.Modelo -> Seccion.MUSA
}

/** Dock flotante centrado, estilo macOS. Sin IA, el último botón abre la lectura. */
@Composable
private fun Dock(nav: Navegador, modifier: Modifier) {
    val p = nord
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    val sec = seccionDe(nav.actual)
    Row(
        modifier
            .shadow(18.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(p.vidrio)
            .border(1.dp, bordeLuz(p), RoundedCornerShape(24.dp))
            .padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ItemDock(Iconos.inicio, t("Inicio"), sec == Seccion.INICIO) { nav.raiz(Ruta.Escritorio) }
        ItemDock(Iconos.libro, t("Manuscrito"), sec == Seccion.MANUSCRITO) { nav.raiz(Ruta.Manuscrito) }
        ItemDock(Iconos.pluma, t("Escribir"), false, principal = true) {
            val r = a.repo.actual
            val id = r.ultimaEscenaId.takeIf { r.escena(it) != null } ?: r.escenasDe(r.historia?.id.orEmpty()).firstOrNull()?.third?.id.orEmpty()
            if (id.isNotBlank()) nav.ir(Ruta.Editor(id))
        }
        ItemDock(Iconos.mundo, t("Mundo"), sec == Seccion.MUNDO) { nav.raiz(Ruta.Mundo) }
        if (pr.ajustes.iaApagada) ItemDock(Iconos.tarjetas, t("Leer"), false) { nav.ir(Ruta.Lectura(pr.historia?.id.orEmpty())) }
        else ItemDock(Iconos.chispa, t("Musa"), sec == Seccion.MUSA) { nav.raiz(Ruta.Musa) }
    }
}

@Composable
private fun ItemDock(icono: ImageVector, descripcion: String, activo: Boolean, principal: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    Box(
        Modifier
            .size(width = if (principal) 52.dp else 48.dp, height = 46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (principal) p.acento else p.vidrio.copy(alpha = 0f))
            .clickable(onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, tint = if (principal) p.sobreAcento else if (activo) p.texto else p.tenue, modifier = Modifier.size(22.dp))
        if (activo) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(p.acento))
        }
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
