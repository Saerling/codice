package com.saerling.codice.ui

import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/** Teclado físico (PC, o tablet con teclado): ← → y espacio para pasar páginas o líneas. */
@Composable
fun Modifier.flechas(atras: () -> Unit, adelante: () -> Unit, arriba: (() -> Unit)? = null, abajo: (() -> Unit)? = null): Modifier {
    val foco = remember { FocusRequester() }
    val a by rememberUpdatedState(atras)
    val d by rememberUpdatedState(adelante)
    val arr by rememberUpdatedState(arriba)
    val aba by rememberUpdatedState(abajo)
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    return focusRequester(foco).onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || e.isAltPressed || e.isCtrlPressed) return@onKeyEvent false
        when (e.key) {
            Key.DirectionLeft, Key.PageUp -> { a(); true }
            Key.DirectionRight, Key.PageDown, Key.Spacebar -> { d(); true }
            Key.DirectionUp -> { arr?.invoke(); arr != null }
            Key.DirectionDown -> { aba?.invoke(); aba != null }
            else -> false
        }
    }.focusable()
}

/** Atajos del editor: Ctrl+Z deshacer, Ctrl+Mayús+Z o Ctrl+Y rehacer, Ctrl+F buscar, Ctrl+B negrita, Ctrl+I cursiva, Ctrl+Mayús+- raya de diálogo, Ctrl+Mayús+F foco, Ctrl+S guardar, Ctrl+Inicio y Ctrl+Fin a los extremos. */
fun atajoEditor(e: KeyEvent, envolver: (String, String) -> Unit, foco: () -> Unit, deshacer: () -> Unit, rehacer: () -> Unit, buscar: () -> Unit, extremo: (fin: Boolean, seleccionar: Boolean) -> Unit, guardar: () -> Unit): Boolean {
    if (e.type != KeyEventType.KeyDown || !e.isCtrlPressed || e.isAltPressed) return false
    when {
        e.key == Key.B && !e.isShiftPressed -> envolver("**", "**")
        e.key == Key.I && !e.isShiftPressed -> envolver("*", "*")
        e.key == Key.Minus && e.isShiftPressed -> envolver("—", "")
        e.key == Key.F && e.isShiftPressed -> foco()
        e.key == Key.F -> buscar()
        e.key == Key.Z && !e.isShiftPressed -> deshacer()
        e.key == Key.Z || e.key == Key.Y -> rehacer()
        e.key == Key.S && !e.isShiftPressed -> guardar()
        // Compose no trae estos dos en Linux.
        e.key == Key.MoveHome -> extremo(false, e.isShiftPressed)
        e.key == Key.MoveEnd -> extremo(true, e.isShiftPressed)
        else -> return false
    }
    return true
}
