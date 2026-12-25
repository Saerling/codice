package com.saerling.codice.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/**
 * Lista que se ordena arrastrando: mantén presionado el asa (≡) o la fila y muévela.
 * [alMover] recibe la posición de origen y la de destino al soltar.
 */
@Composable
fun <T> ListaReordenable(
    items: List<T>,
    clave: (T) -> Any,
    alMover: (desde: Int, hasta: Int) -> Unit,
    modifier: Modifier = Modifier,
    fila: @Composable ColumnScope.(item: T, asa: Modifier, arrastrando: Boolean) -> Unit,
) {
    val alturas = remember { mutableStateMapOf<Any, Int>() }
    var arrastrado by remember { mutableIntStateOf(-1) }
    var desplazamiento by remember { mutableFloatStateOf(0f) }
    val lista by rememberUpdatedState(items)
    val mover by rememberUpdatedState(alMover)
    val vibrar = LocalHapticFeedback.current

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

    Column(modifier) {
        val dest = destino()
        val hArr = if (arrastrado in items.indices) alturas[clave(items[arrastrado])] ?: 0 else 0
        items.forEachIndexed { i, item ->
            val k = clave(item)
            val esArr = i == arrastrado
            // Las filas entre origen y destino se corren para dejar el hueco.
            val corrimiento = when {
                esArr || arrastrado < 0 -> 0f
                i in (arrastrado + 1)..dest -> -hArr.toFloat()
                i in dest until arrastrado -> hArr.toFloat()
                else -> 0f
            }
            val asa = Modifier.pointerInput(k) {
                val alEmpezar: (Offset) -> Unit = {
                    arrastrado = lista.indexOfFirst { clave(it) == k }
                    desplazamiento = 0f
                    vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                val alSoltar = {
                    val d = destino()
                    val o = arrastrado
                    arrastrado = -1
                    desplazamiento = 0f
                    if (o >= 0 && d >= 0 && d != o) mover(o, d)
                }
                val alCancelar = { arrastrado = -1; desplazamiento = 0f }
                val alMover: (PointerInputChange, Offset) -> Unit = { c, delta -> c.consume(); desplazamiento += delta.y }
                // Con el ratón se arrastra de una vez; con el dedo hay que mantener, para no estorbar al deslizar.
                if (ES_PC) detectDragGestures(alEmpezar, alSoltar, alCancelar, alMover) else detectDragGesturesAfterLongPress(alEmpezar, alSoltar, alCancelar, alMover)
            }
            Column(
                Modifier
                    .onSizeChanged { alturas[k] = it.height }
                    .graphicsLayer {
                        translationY = if (esArr) desplazamiento else corrimiento
                        if (esArr) { scaleX = 1.02f; scaleY = 1.02f; shadowElevation = 12f }
                    }
                    .alpha(if (esArr) 0.96f else 1f),
            ) { fila(item, asa, esArr) }
        }
    }
}

/** El asa (≡) para arrastrar una fila. */
@Composable
fun Asa(modifier: Modifier) {
    Icon(Iconos.asa, t("Arrastrar para ordenar"), tint = nord.tenue, modifier = modifier.size(28.dp).alpha(0.8f))
}

fun <T> List<T>.movido(desde: Int, hasta: Int): List<T> = toMutableList().apply { add(hasta, removeAt(desde)) }
