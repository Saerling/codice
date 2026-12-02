package com.saerling.codice.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    data object Manuscrito : Ruta
    data class Editor(val escenaId: String) : Ruta
    data object Mundo : Ruta
    data class ListaMundo(val tipo: String) : Ruta
    data class Ficha(val entidadId: String) : Ruta
    data object LineaTiempo : Ruta
    data object Musa : Ruta
    data object Modelo : Ruta
    data object Progreso : Ruta
    data object Ajustes : Ruta
}

class Navegador(inicial: Ruta) {
    val pila = mutableStateListOf(inicial)
    val actual: Ruta get() = pila.last()
    fun ir(r: Ruta) { pila.add(r) }
    fun raiz(r: Ruta) { pila.clear(); pila.add(r) }
    fun atras(): Boolean = if (pila.size > 1) { pila.removeAt(pila.lastIndex); true } else false
}

@Composable
fun app(): CodiceApp = LocalContext.current.applicationContext as CodiceApp

@Composable
fun AppRaiz() {
    val a = app()
    val proyecto by a.repo.proyecto.collectAsState()
    val nav = remember { Navegador(Ruta.Escritorio) }
    BackHandler(enabled = nav.pila.size > 1) { nav.atras() }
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

    TemaCodice(claro = proyecto.ajustes.temaClaro) {
        val p = nord
        Box(Modifier.fillMaxSize().background(p.fondo)) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                when (val r = nav.actual) {
                    Ruta.Escritorio -> PantallaEscritorio(nav)
                    Ruta.Manuscrito -> PantallaManuscrito(nav)
                    is Ruta.Editor -> PantallaEditor(nav, r.escenaId)
                    Ruta.Mundo -> PantallaMundo(nav)
                    is Ruta.ListaMundo -> PantallaListaMundo(nav, r.tipo)
                    is Ruta.Ficha -> PantallaFicha(nav, r.entidadId)
                    Ruta.LineaTiempo -> PantallaLineaTiempo(nav)
                    Ruta.Musa -> PantallaMusa(nav)
                    Ruta.Modelo -> PantallaModelo(nav)
                    Ruta.Progreso -> PantallaProgreso(nav)
                    Ruta.Ajustes -> PantallaAjustes(nav)
                }
            }
            if (nav.actual !is Ruta.Editor) {
                Dock(nav, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp))
            }
        }
    }
}

private enum class Seccion { INICIO, MANUSCRITO, MUNDO, MUSA }

private fun seccionDe(r: Ruta): Seccion = when (r) {
    Ruta.Escritorio, Ruta.Progreso, Ruta.Ajustes -> Seccion.INICIO
    Ruta.Manuscrito, is Ruta.Editor -> Seccion.MANUSCRITO
    Ruta.Mundo, is Ruta.ListaMundo, is Ruta.Ficha, Ruta.LineaTiempo -> Seccion.MUNDO
    Ruta.Musa, Ruta.Modelo -> Seccion.MUSA
}

/** Dock flotante centrado, estilo macOS. */
@Composable
private fun Dock(nav: Navegador, modifier: Modifier) {
    val p = nord
    val a = app()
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
        ItemDock(Iconos.inicio, sec == Seccion.INICIO) { nav.raiz(Ruta.Escritorio) }
        ItemDock(Iconos.libro, sec == Seccion.MANUSCRITO) { nav.raiz(Ruta.Manuscrito) }
        ItemDock(Iconos.pluma, false, principal = true) {
            val id = a.repo.actual.ultimaEscenaId.ifBlank { a.repo.actual.escenasOrdenadas().firstOrNull()?.third?.id.orEmpty() }
            if (id.isNotBlank()) nav.ir(Ruta.Editor(id))
        }
        ItemDock(Iconos.mundo, sec == Seccion.MUNDO) { nav.raiz(Ruta.Mundo) }
        ItemDock(Iconos.chispa, sec == Seccion.MUSA) { nav.raiz(Ruta.Musa) }
    }
}

@Composable
private fun ItemDock(icono: ImageVector, activo: Boolean, principal: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    Box(
        Modifier
            .size(width = if (principal) 52.dp else 48.dp, height = 46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (principal) p.acento else p.vidrio.copy(alpha = 0f))
            .clickable(onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, null, tint = if (principal) p.sobreAcento else if (activo) p.texto else p.tenue, modifier = Modifier.size(22.dp))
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
