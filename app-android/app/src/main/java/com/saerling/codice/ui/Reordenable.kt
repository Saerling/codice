package com.saerling.codice.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lista que se ordena arrastrando: mantén presionado el asa (≡) o la fila y muévela.
 * [alMover] recibe la posición de origen y la de destino al soltar.
 * [encabezado] va encima de una fila y se queda en su sitio cuando la fila se mueve.
 * En el PC la fila se levanta, las vecinas se apartan con resorte y, al soltar, cae en su hueco.
 */
@Composable
fun <T> ListaReordenable(
    items: List<T>,
    clave: (T) -> Any,
    alMover: (desde: Int, hasta: Int) -> Unit,
    modifier: Modifier = Modifier,
    encabezado: (@Composable (T) -> Unit)? = null,
    fila: @Composable ColumnScope.(item: T, asa: Modifier, arrastrando: Boolean) -> Unit,
) {
    val p = nord
    val alturas = remember { mutableStateMapOf<Any, Int>() }
    var arrastrado by remember { mutableIntStateOf(-1) }
    var desplazamiento by remember { mutableFloatStateOf(0f) }
    // La fila ya cayó en su hueco y se espera la lista con el orden nuevo: hasta entonces nada vuelve a su sitio, para que no parpadee.
    var esperando by remember { mutableStateOf<List<T>?>(null) }
    val lista by rememberUpdatedState(items)
    val mover by rememberUpdatedState(alMover)
    val vibrar = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()
    var caida by remember { mutableStateOf<Job?>(null) }
    var pendiente by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun destino(): Int {
        if (arrastrado < 0) return -1
        var d = arrastrado
        var acum = desplazamiento
        if (acum > 0) {
            while (d + 1 < lista.size) {
                val h = alturas[clave(lista[d + 1])] ?: break
                if (acum > h / 2f) { acum -= h; d++ } else break
            }
        } else {
            while (d - 1 >= 0) {
                val h = alturas[clave(lista[d - 1])] ?: break
                if (-acum > h / 2f) { acum += h; d-- } else break
            }
        }
        return d
    }
    fun soltar() { arrastrado = -1; desplazamiento = 0f; esperando = null }
    /** Dónde queda la fila en mano si se suelta en [d]. */
    fun hueco(o: Int, d: Int): Float = (if (d > o) (o + 1)..d else d until o).sumOf { alturas[clave(lista[it])] ?: 0 } * (if (d > o) 1f else -1f)

    // La fila en mano pasa por encima también de lo que sigue a la lista.
    Column(modifier.zIndex(if (ES_PC && arrastrado >= 0) 1f else 0f)) {
        val enMano = arrastrado >= 0 && (esperando == null || esperando == items)
        val dest = if (enMano) destino() else -1
        val hArr = if (enMano && arrastrado in items.indices) alturas[clave(items[arrastrado])] ?: 0 else 0
        if (esperando != null) LaunchedEffect(items) { if (esperando != items) soltar() else { delay(400); soltar() } }
        items.forEachIndexed { i, item ->
            val k = clave(item)
            val esArr = enMano && i == arrastrado
            // Las filas entre origen y destino se corren para dejar el hueco.
            val corrimiento = when {
                esArr || !enMano -> 0f
                i in (arrastrado + 1)..dest -> -hArr.toFloat()
                i in dest until arrastrado -> hArr.toFloat()
                else -> 0f
            }
            // Con la lista ya reordenada cada fila está en su sitio: la animación empieza de cero.
            val corrido = remember(items) { Animatable(0f) }
            LaunchedEffect(items, corrimiento) { if (ES_PC) corrido.animateTo(corrimiento, spring(0.8f, 420f)) else corrido.snapTo(corrimiento) }
            val alza by animateFloatAsState(if (esArr && caida == null) 1f else 0f, spring(0.72f, 480f), label = "alza")
            val asa = Modifier.agarre().pointerInput(k) {
                val alEmpezar: (Offset) -> Unit = {
                    val otra = pendiente
                    caida?.cancel(); caida = null; pendiente = null
                    soltar()
                    if (otra == null) arrastrado = lista.indexOfFirst { clave(it) == k }
                    else {
                        // Otra fila seguía cayendo: se ordena ya y se toma esta con la lista nueva.
                        otra()
                        alcance.launch { withFrameNanos {}; withFrameNanos {}; arrastrado = lista.indexOfFirst { clave(it) == k } }
                    }
                    vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                val alSoltar: () -> Unit = {
                    val d = destino()
                    val o = arrastrado
                    if (!ES_PC || o < 0) {
                        soltar()
                        if (o >= 0 && d >= 0 && d != o) mover(o, d)
                    } else caida = alcance.launch {
                        // «animate» guía el número; el destino ya está fijado y no cambia mientras cae.
                        val fin = if (d == o) 0f else hueco(o, d)
                        if (d != o) pendiente = { mover(o, d) }
                        animate(desplazamiento, fin, animationSpec = spring(0.85f, 520f, 0.5f)) { v, _ -> desplazamiento = v }
                        desplazamiento = fin
                        if (d != o) { esperando = lista; mover(o, d) } else soltar()
                        pendiente = null
                        caida = null
                    }
                }
                val alCancelar: () -> Unit = { soltar() }
                val alMover: (PointerInputChange, Offset) -> Unit = { c, delta -> c.consume(); desplazamiento += delta.y }
                // Con el ratón se arrastra de una vez; con el dedo hay que mantener, para no estorbar al deslizar.
                if (ES_PC) detectDragGestures(alEmpezar, alSoltar, alCancelar, alMover) else detectDragGesturesAfterLongPress(alEmpezar, alSoltar, alCancelar, alMover)
            }
            encabezado?.invoke(item)
            Column(
                Modifier
                    .zIndex(if (ES_PC && (esArr || alza > 0.01f)) 1f else 0f)
                    .onSizeChanged { alturas[k] = it.height }
                    .graphicsLayer {
                        translationY = if (esArr) desplazamiento else corrido.value
                        if (ES_PC) { scaleX = 1f + 0.012f * alza; scaleY = scaleX } else if (esArr) { scaleX = 1.02f; scaleY = 1.02f; shadowElevation = 12f }
                    }
                    .then(if (ES_PC) Modifier.drawBehind { if (alza > 0.01f) levantada(p, alza.coerceIn(0f, 1f)) } else Modifier.alpha(if (esArr) 0.96f else 1f)),
            ) { fila(item, asa, esArr) }
        }
    }
}

/** La fila en mano: una hoja sólida con su sombra suave por fuera. */
private fun DrawScope.levantada(p: Paleta, alza: Float) {
    val aire = 6.dp.toPx()
    val radio = 16.dp.toPx()
    for (i in 8 downTo 1) {
        val e = i * 2.dp.toPx()
        drawRoundRect(Color.Black, Offset(-aire - e, e * 0.2f - e + 5.dp.toPx()), Size(size.width + 2 * (aire + e), size.height + 2 * e), CornerRadius(radio + e), alpha = 0.018f * alza)
    }
    drawRoundRect(p.solido, Offset(-aire, 0f), Size(size.width + 2 * aire, size.height), CornerRadius(radio), alpha = alza)
}

/** En el PC, tomar el asa no es hacer clic en la fila: así no se oscurece al arrastrarla ni se abre al soltar. */
private fun Modifier.agarre(): Modifier = if (!ES_PC) this else pointerInput(Unit) {
    awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); if (currentEvent.buttons.isPrimaryPressed) d.consume() }
}

/** El asa (≡) para arrastrar una fila. */
@Composable
fun Asa(modifier: Modifier) {
    Icon(Iconos.asa, t("Arrastrar para ordenar"), tint = nord.tenue, modifier = modifier.size(28.dp).alpha(0.8f))
}

fun <T> List<T>.movido(desde: Int, hasta: Int): List<T> = toMutableList().apply { add(hasta, removeAt(desde)) }
