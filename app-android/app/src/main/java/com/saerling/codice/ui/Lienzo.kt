package com.saerling.codice.ui

/* Un dibujo más grande que la ventana (el mapa de relaciones y el árbol del PC): la rueda acerca hacia el ratón,
   arrastrar lo mueve y «Ver todo» lo encuadra. Todo con resorte. */

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Cuánto se acercó un dibujo y hacia dónde se corrió. Un punto del dibujo se ve en `punto * escala + corrido`. */
class Vista {
    var escala by mutableFloatStateOf(1f)
        private set
    var corrido by mutableStateOf(Offset.Zero)
        private set
    /** Mientras no la muevas, sigue mostrando todo aunque cambie la ventana o lleguen fichas. */
    var todo by mutableStateOf(true)
        private set
    var tam = Size.Zero
        private set
    private val zoom = Animatable(1f)
    private var meta = 1f
    private var trabajo: Job? = null

    fun enDibujo(o: Offset) = (o - corrido) / escala
    fun enPantalla(o: Offset) = o * escala + corrido

    private fun encuadre(caja: Rect, util: Rect): Pair<Float, Offset> {
        val e = minOf(util.width / caja.width.coerceAtLeast(1f), util.height / caja.height.coerceAtLeast(1f)).coerceIn(0.2f, 1.25f)
        return e to util.center - caja.center * e
    }

    /** La ventana cambió: si se ve todo, se vuelve a encuadrar; si no, lo del centro sigue en el centro. */
    fun medir(nuevo: Size, caja: Rect, util: Rect) {
        val antes = tam
        tam = nuevo
        if (todo) { if (trabajo?.isActive != true) encuadre(caja, util).let { (e, c) -> escala = e; corrido = c } }
        else if (antes != Size.Zero && antes != nuevo) corrido += Offset((nuevo.width - antes.width) / 2, (nuevo.height - antes.height) / 2)
    }

    fun mover(d: Offset) { trabajo?.cancel(); todo = false; corrido += d }

    fun acercar(alcance: CoroutineScope, factor: Float, punto: Offset = Offset(tam.width / 2, tam.height / 2)) {
        if (trabajo?.isActive != true) meta = escala
        meta = (meta * factor).coerceIn(0.2f, 3f)
        todo = false
        trabajo?.cancel()
        val hasta = meta
        trabajo = alcance.launch {
            if (kotlin.math.abs(zoom.value - escala) > 0.001f) zoom.snapTo(escala)
            zoom.animateTo(hasta, spring(1f, 520f, 0.001f)) {
                val antes = escala
                escala = value
                corrido = punto - (punto - corrido) * (value / antes)
            }
        }
    }

    fun verTodo(alcance: CoroutineScope, caja: Rect, util: Rect) {
        trabajo?.cancel()
        todo = true
        val (e0, c0) = escala to corrido
        val (e1, c1) = encuadre(caja, util)
        trabajo = alcance.launch {
            Animatable(0f).animateTo(1f, spring(0.82f, 260f)) { escala = (e0 + (e1 - e0) * value).coerceAtLeast(0.05f); corrido = c0 + (c1 - c0) * value }
        }
    }

    companion object {
        private val abiertas = HashMap<String, Vista>()
        /** La vista de cada dibujo se conserva mientras la app esté abierta. */
        fun de(clave: String): Vista = abiertas.getOrPut(clave) { Vista() }
    }
}

/** La rueda acerca hacia donde apunta el ratón. */
@Composable
fun Modifier.ruedaAcerca(v: Vista): Modifier {
    val alcance = rememberCoroutineScope()
    return pointerInput(v) {
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull() ?: continue
                val dy = c.scrollDelta.y
                if (ev.type != PointerEventType.Scroll || dy == 0f) continue
                v.acercar(alcance, Math.pow(1.14, -dy.coerceIn(-3f, 3f).toDouble()).toFloat(), c.position)
                c.consume()
            }
        }
    }
}

/** Acercar, alejar y ver todo, sobre el dibujo. */
@Composable
fun BotonesDeVista(v: Vista, modifier: Modifier = Modifier, verTodo: () -> Unit) {
    val p = nord
    val alcance = rememberCoroutineScope()
    Column(modifier.shadow(10.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(p.solido).border(1.dp, p.linea, RoundedCornerShape(20.dp)).padding(4.dp)) {
        @Composable fun uno(icono: ImageVector, texto: String, alPulsar: () -> Unit) = Pista(texto) {
            Box(Modifier.sinFoco().toque(alPulsar = alPulsar).size(36.dp).clip(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { Icon(icono, texto, tint = p.texto, modifier = Modifier.size(18.dp)) }
        }
        uno(Iconos.mas, t("Acercar")) { v.acercar(alcance, 1.3f) }
        uno(Iconos.menos, t("Alejar")) { v.acercar(alcance, 1 / 1.3f) }
        uno(Iconos.verTodo, t("Ver todo"), verTodo)
    }
}
