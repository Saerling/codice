package com.saerling.codice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.saerling.codice.CodiceApp
import kotlinx.coroutines.delay

/*
 * Piezas para ratón y teclado. En el celular casi todas son la de Material de siempre; en el PC saben de Esc, Enter,
 * clic derecho, nombres al pasar el ratón y foco. Las pantallas usan estas, no las de Material.
 */

/** Hay algo encima (menú, ventanita): Esc lo cierra solo a él y los atajos que llevan a otra pantalla esperan. */
@Composable
fun Capa(alCerrar: () -> Unit) {
    if (!ES_PC) return
    BackHandler(onBack = alCerrar)
    DisposableEffect(Unit) { Pc.capas++; onDispose { Pc.capas--; Pc.devolverFoco++ } }
}

/** El botón no se queda con el teclado: la hoja conserva el cursor y lo seleccionado. Va antes de [toque] o clickable. */
fun Modifier.sinFoco(): Modifier = if (ES_PC) focusProperties { canFocus = false } else this

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(28.dp),
    containerColor: Color = nord.solido,
    properties: DialogProperties = DialogProperties(),
) {
    if (!ES_PC) {
        androidx.compose.material3.AlertDialog(onDismissRequest, confirmButton, modifier, dismissButton, title = title, text = text, shape = shape, containerColor = containerColor, properties = properties)
        return
    }
    Capa(onDismissRequest)
    Dialog(onDismissRequest, DialogProperties(dismissOnClickOutside = properties.dismissOnClickOutside, usePlatformDefaultWidth = false)) {
        val a = aparece()
        // Enter vale por el botón principal aunque no haya ninguna casilla: la ventanita toma el foco al abrir.
        val confirma = remember { arrayOfNulls<() -> Unit>(1) }
        val foco = remember { FocusRequester() }
        var tieneFoco by remember { mutableStateOf(false) }
        LaunchedEffect(tieneFoco) { if (!tieneFoco) { repeat(2) { androidx.compose.runtime.withFrameNanos { } }; runCatching { foco.requestFocus() } } }
        Column(
            modifier.onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) confirma[0]?.let { it(); true } ?: false else false }.onFocusChanged { tieneFoco = it.hasFocus }.focusRequester(foco).focusable()
                .padding(24.dp).graphicsLayer { alpha = a.coerceIn(0f, 1f); scaleX = 0.94f + 0.06f * a; scaleY = scaleX }
                .widthIn(min = 380.dp, max = 560.dp).width(IntrinsicSize.Max).shadow(24.dp, shape).clip(shape).background(containerColor)
                .clickable(remember { MutableInteractionSource() }, null, enabled = false) {}.padding(24.dp),
        ) {
            if (title != null) { title(); Spacer(Modifier.height(16.dp)) }
            if (text != null) Box(Modifier.fillMaxWidth().weight(1f, fill = false)) { text() }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                dismissButton?.invoke()
                CompositionLocalProvider(LocalConfirma provides confirma) { confirmButton() }
            }
        }
    }
}

/** De 0 a 1 con un rebote suave, una sola vez al salir en pantalla. */
@Composable
private fun aparece(): Float {
    var dentro by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dentro = true }
    val a by animateFloatAsState(if (dentro) 1f else 0f, spring(0.78f, 520f), label = "aparece")
    return a
}

private val LocalConfirma = staticCompositionLocalOf<Array<(() -> Unit)?>?> { null }

/** El botón que decide en una ventanita: lleno en el PC (rojo si borra) y con Enter; en el celular, el de siempre. */
@Composable
fun Confirmar(texto: String, habilitado: Boolean = true, peligroso: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    if (!ES_PC) {
        androidx.compose.material3.TextButton(alPulsar, enabled = habilitado) { Text(texto, color = if (!habilitado) p.tenue.copy(alpha = 0.6f) else if (peligroso) p.rojo else p.acento) }
        return
    }
    val espera = LocalConfirma.current
    SideEffect { espera?.set(0, if (habilitado) alPulsar else null) }
    DisposableEffect(espera) { onDispose { espera?.set(0, null) } }
    Row(
        Modifier.alpha(if (habilitado) 1f else 0.5f).toque(habilitado = habilitado, alPulsar = alPulsar).height(40.dp).clip(CircleShape).background(if (peligroso) p.rojo else p.lleno).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(texto, style = Tipo.fuerte, color = p.sobreLleno, maxLines = 1) }
}

@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    if (!ES_PC) { androidx.compose.material3.TextButton(onClick, modifier, enabled, content = content); return }
    CompositionLocalProvider(LocalTextStyle provides Tipo.fuerte) {
        Row(
            modifier.toque(habilitado = enabled, alPulsar = onClick).height(40.dp).clip(CircleShape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content,
        )
    }
}

@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = nord.solido,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) Capa(onDismissRequest)
    androidx.compose.material3.DropdownMenu(expanded, onDismissRequest, modifier, offset, shape = shape, containerColor = containerColor, content = content)
}

@Composable
fun DropdownMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null, enabled: Boolean = true) {
    if (!ES_PC) { androidx.compose.material3.DropdownMenuItem(text, onClick, modifier, leadingIcon, trailingIcon, enabled); return }
    // La fila elegida con las flechas se ve igual que con el ratón encima.
    var elegida by remember { mutableStateOf(false) }
    Row(
        modifier.widthIn(min = 200.dp).fillMaxWidth().padding(horizontal = 8.dp).height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (elegida) nord.control else Color.Transparent)
            .onFocusChanged { elegida = it.isFocused }.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leadingIcon?.invoke()
        Box(Modifier.weight(1f, fill = trailingIcon != null)) { text() }
        trailingIcon?.invoke()
    }
}

/** Una línea de menú. [atajo] es solo el letrero de la tecla. */
class Opcion(val texto: String, val icono: ImageVector? = null, val atajo: String = "", val peligro: Boolean = false, val accion: () -> Unit)

/** Las mismas opciones para el menú del celular, que marca lo peligroso con «!». */
fun List<Opcion>.enPares(): List<Pair<String, () -> Unit>> = map { o -> ((if (o.peligro) "!" else "") + t(o.texto)) to o.accion }

@Composable
fun FilasDeMenu(opciones: List<Opcion>, alCerrar: () -> Unit) {
    val p = nord
    opciones.forEach { o ->
        val color = if (o.peligro) p.rojo else p.texto
        DropdownMenuItem(
            text = { Text(o.texto, style = Tipo.cuerpo, color = color, maxLines = 1) },
            leadingIcon = o.icono?.let { { Icon(it, null, tint = color, modifier = Modifier.size(18.dp)) } },
            trailingIcon = if (o.atajo.isEmpty()) null else ({ Tecla(o.atajo) }),
            onClick = { alCerrar(); o.accion() },
        )
    }
}

/** Una tecla dibujada: «Ctrl K». */
@Composable
fun Tecla(teclas: String, modifier: Modifier = Modifier, color: Color = nord.tenue) {
    Text(teclas, style = Tipo.diminuto, color = color, traducir = false, maxLines = 1, modifier = modifier.clip(RoundedCornerShape(7.dp)).background(color.copy(alpha = 0.12f)).border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 1.dp))
}

/** Menú que nace justo en el punto [donde] del contenedor (el del ratón). Con null no se ve. */
@Composable
fun MenuEn(donde: Offset?, opciones: List<Opcion>, alCerrar: () -> Unit) {
    if (donde == null) return
    val p = nord
    Capa(alCerrar)
    val sitio = remember(donde) { EnPunto(donde) }
    Popup(sitio, onDismissRequest = alCerrar, properties = PopupProperties(focusable = true)) {
        val a = aparece()
        // Con las flechas se recorre y con Enter se elige, como en cualquier menú del PC.
        val manda = LocalFocusManager.current
        val foco = remember { FocusRequester() }
        var tieneFoco by remember { mutableStateOf(false) }
        LaunchedEffect(tieneFoco) { if (!tieneFoco) { repeat(2) { androidx.compose.runtime.withFrameNanos { } }; runCatching { foco.requestFocus() } } }
        Column(
            Modifier.onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.DirectionDown -> manda.moveFocus(FocusDirection.Next)
                    Key.DirectionUp -> manda.moveFocus(FocusDirection.Previous)
                    else -> false
                }
            }.onFocusChanged { tieneFoco = it.hasFocus }.focusRequester(foco).focusable().padding(6.dp).graphicsLayer { alpha = a.coerceIn(0f, 1f); scaleX = 0.9f + 0.1f * a; scaleY = scaleX; transformOrigin = TransformOrigin(0f, 0f) }
                .shadow(14.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(p.solido).border(1.dp, p.linea, RoundedCornerShape(20.dp)).width(IntrinsicSize.Max).padding(vertical = 8.dp),
        ) { FilasDeMenu(opciones, alCerrar) }
    }
}

private class EnPunto(val punto: Offset) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = anchorBounds.left + punto.x.toInt()
        val y = anchorBounds.top + punto.y.toInt()
        // Si no cabe hacia abajo o a la derecha, sale hacia el otro lado del ratón.
        return IntOffset(
            (if (x + popupContentSize.width > windowSize.width) x - popupContentSize.width else x).coerceAtLeast(0),
            (if (y + popupContentSize.height > windowSize.height) y - popupContentSize.height else y).coerceAtLeast(0),
        )
    }
}

/** Clic derecho, con el punto exacto. */
fun Modifier.clicDerechoEn(clave: Any? = Unit, alHacer: (Offset) -> Unit): Modifier = if (!ES_PC) this else pointerInput(clave) {
    awaitPointerEventScope {
        while (true) {
            val ev = awaitPointerEvent()
            if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed && ev.changes.none { it.isConsumed }) {
                val punto = ev.changes.first().position
                ev.changes.forEach { it.consume() }
                alHacer(punto)
            }
        }
    }
}

/** Lo que lleve dentro abre [opciones] con el clic derecho, donde está el ratón. En el celular no cambia nada. */
@Composable
fun ConMenu(opciones: () -> List<Opcion>, modifier: Modifier = Modifier, contenido: @Composable BoxScope.() -> Unit) {
    var donde by remember { mutableStateOf<Offset?>(null) }
    Box(modifier.clicDerechoEn { donde = it }) {
        contenido()
        if (donde != null) MenuEn(donde, opciones()) { donde = null }
    }
}

/** El nombre de un botón (y su tecla) al dejar el ratón encima. No quita el foco ni tapa el clic. */
@Composable
fun Pista(texto: String, atajo: String = "", modifier: Modifier = Modifier, sobre: Boolean = false, contenido: @Composable BoxScope.() -> Unit) {
    if (!ES_PC || texto.isEmpty()) { Box(modifier, content = contenido); return }
    val origen = remember { MutableInteractionSource() }
    val encima by origen.collectIsHoveredAsState()
    var ver by remember { mutableStateOf(false) }
    // Tras el clic no vuelve hasta que el ratón salga y entre, y si se queda quieto se va sola.
    var callada by remember { mutableStateOf(false) }
    LaunchedEffect(encima, callada) { if (encima && !callada) { delay(420); ver = true; delay(4000); ver = false } else { ver = false; if (!encima) callada = false } }
    Box(
        modifier.hoverable(origen).pointerInput(Unit) {
            // Al apretar, la pista estorba.
            awaitPointerEventScope { while (true) if (awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).type == PointerEventType.Press) { ver = false; callada = true } }
        },
    ) {
        contenido()
        if (ver && Pc.capas == 0) Popup(if (sobre) EncimaAlCentro else DebajoAlCentro, properties = PopupProperties(focusable = false, dismissOnClickOutside = false)) {
            val p = nord
            val a = aparece()
            Row(
                Modifier.graphicsLayer { alpha = a.coerceIn(0f, 1f); translationY = (1 - a) * -4.dp.toPx() }.clip(RoundedCornerShape(10.dp)).background(p.lleno).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(texto, style = Tipo.diminuto, color = p.sobreLleno, maxLines = 2, modifier = Modifier.widthIn(max = 300.dp))
                if (atajo.isNotEmpty()) Text(atajo, style = Tipo.diminuto, color = p.sobreLleno.copy(alpha = 0.7f), maxLines = 1, traducir = false)
            }
        }
    }
}

/** Para lo que tiene texto justo debajo, que la pista taparía. */
private object EncimaAlCentro : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset((anchorBounds.center.x - popupContentSize.width / 2).coerceIn(4, (windowSize.width - popupContentSize.width - 4).coerceAtLeast(4)), (anchorBounds.top - popupContentSize.height - 2).coerceAtLeast(4))
}

private object DebajoAlCentro : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(4, (windowSize.width - popupContentSize.width - 4).coerceAtLeast(4))
        val abajo = anchorBounds.bottom + 6
        return IntOffset(x, if (abajo + popupContentSize.height > windowSize.height) anchorBounds.top - popupContentSize.height - 6 else abajo)
    }
}

/** Etiquetas en fila: en el celular se corren con el dedo; en el PC bajan de renglón, para que ninguna quede fuera del ratón. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilaDeChips(modifier: Modifier = Modifier, espacio: Dp = 8.dp, contenido: @Composable () -> Unit) {
    if (ES_PC) FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(espacio), verticalArrangement = Arrangement.spacedBy(8.dp)) { contenido() }
    else Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(espacio), verticalAlignment = Alignment.CenterVertically) { contenido() }
}

/** Aviso corto con un botón («Deshacer», «Abrir carpeta»). Lo pinta la ventana del PC; en el celular sale solo el texto. */
object AvisoConBoton {
    class Uno(val texto: String, val boton: String, val accion: () -> Unit)
    var actual by mutableStateOf<Uno?>(null)
}

fun avisarConBoton(a: CodiceApp, texto: String, boton: String = "Deshacer", accion: () -> Unit) {
    if (ES_PC) AvisoConBoton.actual = AvisoConBoton.Uno(texto, boton, accion) else a.avisarYa(texto)
}
