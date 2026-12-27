package com.saerling.codice.ui

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import com.saerling.codice.datos.EstadoEscena
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager

@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    relleno: PaddingValues = PaddingValues(16.dp),
    alPulsar: (() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val p = nord
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(p.tarjeta)
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier)
            .padding(relleno),
        content = contenido,
    )
}

// ---- Grano de papel, muy sutil: va con la luz, detrás de todo ----
internal val pincelGrano: ShaderBrush by lazy {
    val n = 128
    val azar = java.util.Random(7)
    val px = IntArray(n * n) {
        val alfa = azar.nextInt(16)
        val tono = if (azar.nextBoolean()) 0xFFFFFF else 0x000000
        (alfa shl 24) or tono
    }
    val bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    bmp.setPixels(px, 0, n, 0, 0, n, n)
    ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** ELEGIDO es lo escogido dentro de un grupo: relleno y al revés. ACENTO solo destaca. */
enum class TonoChip { NEUTRO, ACENTO, ELEGIDO, VERDE, AMARILLO, ROJO, NARANJA, MORADO }

fun elegido(si: Boolean) = if (si) TonoChip.ELEGIDO else TonoChip.NEUTRO

@Composable
fun Chip(texto: String, tono: TonoChip = TonoChip.NEUTRO, icono: ImageVector? = null, traducir: Boolean = true, alPulsar: (() -> Unit)? = null) {
    val p = nord
    val color = when (tono) {
        TonoChip.NEUTRO -> p.texto2
        TonoChip.ELEGIDO -> p.sobreLleno
        TonoChip.ACENTO -> p.acento
        TonoChip.VERDE -> p.verde
        TonoChip.AMARILLO -> p.amarillo
        TonoChip.ROJO -> p.rojo
        TonoChip.NARANJA -> p.naranja
        TonoChip.MORADO -> p.morado
    }
    val fondo by animateColorAsState(when (tono) { TonoChip.NEUTRO -> p.control; TonoChip.ELEGIDO -> p.lleno; else -> color.copy(alpha = 0.15f) }, label = "chip")
    Row(
        // Lo que se toca mide 32 y responde en 48; lo que solo informa va más bajo.
        Modifier
            .then(if (alPulsar != null) Modifier.toque(alPulsar = alPulsar) else Modifier)
            .heightIn(min = if (alPulsar != null) 32.dp else 26.dp)
            .clip(CircleShape)
            .background(fondo)
            .padding(horizontal = if (alPulsar != null) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icono != null) Icon(icono, null, tint = color, modifier = Modifier.size(15.dp))
        Text(texto, traducir = traducir, style = Tipo.diminuto, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Se hunde un poco al tocarlo. Va antes del recorte: así Compose responde en 48 dp aunque se vea más bajo. */
fun Modifier.toque(papel: Role = Role.Button, habilitado: Boolean = true, alPulsar: () -> Unit): Modifier = composed {
    val p = nord
    val fuente = remember { MutableInteractionSource() }
    val hundido by fuente.collectIsPressedAsState()
    val enfocado by fuente.collectIsFocusedAsState()
    val encima by fuente.collectIsHoveredAsState()
    val realce by animateFloatAsState(if (ES_PC && encima && habilitado) 0.07f else 0f, spring(1f, 900f), label = "encima")
    val teclado = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val escala by animateFloatAsState(if (hundido) 0.95f else 1f, spring(0.6f, 700f), label = "toque")
    graphicsLayer { scaleX = escala; scaleY = escala }.clickable(fuente, indication = null, enabled = habilitado, role = papel, onClick = alPulsar).drawWithContent {
        drawContent()
        if (realce > 0f) drawRoundRect(p.acento, alpha = realce, cornerRadius = CornerRadius(minOf(size.height / 2, 28.dp.toPx())))
        // Solo con teclado: el aro dice cuál está elegido.
        if (enfocado && teclado) aro(p.acento)
    }
}

/** El aro del teclado: va por fuera, con aire, para que se vea también en los botones negros. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.aro(color: Color, radio: Float = 28.dp.toPx()) {
    val f = if (ES_PC) 3.dp.toPx() else 0f
    drawRoundRect(color, Offset(-f, -f), androidx.compose.ui.geometry.Size(size.width + 2 * f, size.height + 2 * f), CornerRadius(minOf(size.height / 2, radio) + f), style = Stroke(2.dp.toPx()))
}

/** El mismo aro para lo que se toca sin [toque]: tapas, carpetas y retratos. Va antes del recorte. */
@Composable
fun Modifier.aroSi(origen: MutableInteractionSource, radio: Dp): Modifier {
    if (!ES_PC) return this
    val enfocado by origen.collectIsFocusedAsState()
    if (!enfocado || LocalInputModeManager.current.inputMode != InputMode.Keyboard) return this
    val color = nord.acento
    return drawWithContent { drawContent(); aro(color, radio.toPx()) }
}

/** Píldora. La principal va llena y al revés: una por pantalla. */
@Composable
fun Boton(
    texto: String,
    modifier: Modifier = Modifier,
    principal: Boolean = false,
    icono: ImageVector? = null,
    pequeno: Boolean = false,
    habilitado: Boolean = true,
    alPulsar: () -> Unit,
) {
    val p = nord
    val fondo = if (principal) p.lleno else p.control
    val color = if (principal) p.sobreLleno else p.texto
    val alto = if (pequeno) 36.dp else 48.dp
    Row(
        modifier
            .alpha(if (habilitado) 1f else 0.5f)
            .toque(habilitado = habilitado, alPulsar = alPulsar)
            .heightIn(min = alto)
            .clip(CircleShape)
            .background(fondo)
            .padding(horizontal = if (pequeno) 14.dp else 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icono != null) Icon(icono, null, tint = color, modifier = Modifier.size(if (pequeno) 16.dp else 20.dp))
        Text(texto, style = if (pequeno) Tipo.diminuto else Tipo.fuerte, color = color, maxLines = 2, textAlign = if (icono == null) TextAlign.Center else TextAlign.Start)
    }
}

/** Esfera: una acción sola. */
@Composable
fun BotonIcono(icono: ImageVector, descripcion: String?, modifier: Modifier = Modifier, tinte: Color? = null, alPulsar: () -> Unit) {
    val p = nord
    Pista(descripcion.orEmpty(), modifier = modifier) {
        Box(
            Modifier.toque(alPulsar = alPulsar).size(48.dp).clip(CircleShape).background(p.tarjeta),
            contentAlignment = Alignment.Center,
        ) { Icon(icono, descripcion, tint = tinte ?: p.texto, modifier = Modifier.size(22.dp)) }
    }
}

/** Añadir algo al final de una lista. */
@Composable
fun Anadir(texto: String, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    Box(modifier) { Boton(texto, pequeno = true, icono = Iconos.mas, alPulsar = alPulsar) }
}

@Composable
fun Etiqueta(texto: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(texto, style = Tipo.etiqueta, color = color ?: nord.texto, modifier = modifier)
}

@Composable
fun Encabezado(titulo: String, volver: (() -> Unit)? = null, textoVolver: String = "Atrás", detalle: String = "", acciones: @Composable RowScope.() -> Unit = {}) {
    val p = nord
    val plegado = LocalTitulo.current
    if (plegado != null) {
        SideEffect { plegado.texto = titulo; plegado.volver = volver }
        DisposableEffect(plegado) { onDispose { plegado.fuera = false } }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).onGloballyPositioned { plegado?.fuera = it.positionInRoot().y + it.size.height * 0.8f < plegado?.borde ?: 0f }) {
        // En los paneles angostos de la tablet (sin título plegado) los botones van arriba y el título solo, para que no se parta.
        val arriba = volver != null || plegado == null
        // En el PC la flecha, el título y los botones van en una sola línea, como en Ajustes y en Relaciones.
        if (ES_PC && volver != null && plegado != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(Iconos.atras, if (textoVolver == "Atrás") t("Volver") else "${t("Volver")}: ${t(textoVolver)}", alPulsar = volver)
                Text(titulo, style = Tipo.titulo, color = p.texto, modifier = Modifier.padding(start = 16.dp, end = 12.dp).weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = acciones)
            }
            if (detalle.isNotEmpty()) Text(detalle, style = Tipo.pequeno, color = p.texto2, traducir = false)
            return@Column
        }
        if (arriba) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (volver != null) BotonIcono(Iconos.atras, if (textoVolver == "Atrás") t("Volver") else "${t("Volver")}: ${t(textoVolver)}", alPulsar = volver)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = acciones)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, style = Tipo.titulo, color = p.texto, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!arriba) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = acciones)
        }
        if (detalle.isNotEmpty()) Text(detalle, style = Tipo.pequeno, color = p.texto2, traducir = false)
    }
}

/** El título de la pantalla, que al bajar se pliega en una píldora de vidrio arriba (la pinta Principal). */
class TituloPlegado {
    var texto by mutableStateOf("")
    var volver by mutableStateOf<(() -> Unit)?>(null)
    var fuera by mutableStateOf(false)
    var borde = 0f
}

val LocalTitulo = staticCompositionLocalOf<TituloPlegado?> { null }

@Composable
fun Barra(fraccion: Float, modifier: Modifier = Modifier, alto: Dp = 6.dp) {
    val p = nord
    Box(modifier.fillMaxWidth().height(alto).clip(CircleShape).background(p.control)) {
        Box(
            Modifier
                .fillMaxWidth(fraccion.coerceIn(0f, 1f))
                .height(alto)
                .clip(CircleShape)
                .background(p.acento),
        )
    }
}

@Composable
fun Anillo(fraccion: Float, tamano: Dp, grosor: Dp = 7.dp, contenido: @Composable () -> Unit) {
    val p = nord
    Box(Modifier.size(tamano), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(tamano)) {
            val g = grosor.toPx()
            val r = size.minDimension
            drawArc(p.control, 0f, 360f, false, topLeft = Offset(g / 2, g / 2), size = androidx.compose.ui.geometry.Size(r - g, r - g), style = Stroke(g))
            drawArc(
                p.acento, -90f, 360f * fraccion.coerceIn(0f, 1f), false,
                topLeft = Offset(g / 2, g / 2), size = androidx.compose.ui.geometry.Size(r - g, r - g), style = Stroke(g, cap = StrokeCap.Round),
            )
        }
        contenido()
    }
}

/** La Musa es el signo: quieto, abierto en hojas; mientras piensa, los puntos en órbita. */
@Composable
fun Orbe(tamano: Dp, pensando: Boolean = false, despierto: Boolean = false) {
    if (pensando) PuntosOrbita(tamano) else Signo(tamano, despierto = despierto)
}

@Composable
fun Interruptor(activo: Boolean, alCambiar: (Boolean) -> Unit) {
    val p = nord
    val mano = LocalHapticFeedback.current
    val x by animateFloatAsState(if (activo) 1f else 0f, spring(0.6f, 500f), label = "interruptor")
    Box(
        Modifier
            .toque(Role.Switch) { mano.performHapticFeedback(HapticFeedbackType.TextHandleMove); alCambiar(!activo) }
            .semantics { toggleableState = ToggleableState(activo) }
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .background(if (activo) p.lleno else p.borde)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Box(Modifier.offset { IntOffset((20.dp.toPx() * x).toInt(), 0) }.size(24.dp).clip(CircleShape).background(if (activo) p.sobreLleno else p.solido)) }
}

@Composable
fun FilaInterruptor(titulo: String, detalle: String? = null, icono: ImageVector? = null, activo: Boolean, alCambiar: (Boolean) -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) {
            CuadroIcono(icono, p.texto, 36.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(titulo, style = Tipo.cuerpo, color = p.texto)
            if (detalle != null) Text(detalle, style = Tipo.pequeno, color = p.tenue)
        }
        Interruptor(activo, alCambiar)
    }
}

@Composable
fun Campo(
    valor: String,
    alCambiar: (String) -> Unit,
    marcador: String,
    modifier: Modifier = Modifier,
    estilo: TextStyle = Tipo.cuerpo,
    unaLinea: Boolean = true,
    icono: ImageVector? = null,
    foco: FocusRequester? = null,
    alTerminar: (() -> Unit)? = null,
    alEnter: (() -> Unit)? = null,
    alEntrar: Boolean = false,
    rotulo: Boolean = false,
) {
    // En el PC, [rotulo] deja [marcador] escrito encima: con la casilla llena se sigue sabiendo qué es.
    if (rotulo && ES_PC) {
        Column(modifier) {
            Text(marcador, style = Tipo.pequeno, color = nord.tenue, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
            Campo(valor, alCambiar, "", Modifier.fillMaxWidth(), estilo, unaLinea, icono, foco, alTerminar, alEnter, alEntrar)
        }
        return
    }
    val p = nord
    val propio = remember { FocusRequester() }
    val aqui = foco ?: propio
    // En el PC se puede escribir de una vez y con lo de antes seleccionado: teclear lo reemplaza.
    var interno by remember { mutableStateOf(TextFieldValue(valor, if (alEntrar) TextRange(0, valor.length) else TextRange(if (ES_PC && unaLinea) 0 else valor.length))) }
    var dentro by remember { mutableStateOf(false) }
    if (interno.text != valor) interno = interno.copy(text = valor, selection = TextRange(interno.selection.start.coerceAtMost(valor.length), interno.selection.end.coerceAtMost(valor.length)))
    if (ES_PC && alEntrar) LaunchedEffect(Unit) { runCatching { aqui.requestFocus() } }
    Row(
        modifier
            // Toda la píldora responde al clic, no solo la franja del texto.
            .then(if (ES_PC) Modifier.pointerHoverIcon(PointerIcon.Text).pointerInput(Unit) { detectTapGestures { runCatching { aqui.requestFocus() } } } else Modifier)
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(if (unaLinea) 24.dp else 16.dp))
            .background(p.control)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = if (unaLinea) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (icono != null) {
            Icon(icono, null, tint = p.tenue, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(9.dp))
        }
        Box(Modifier.weight(1f)) {
            if (valor.isEmpty()) Text(marcador, style = estilo, color = p.tenue)
            BasicTextField(
                value = interno,
                onValueChange = { interno = it; if (it.text != valor) alCambiar(it.text) },
                singleLine = unaLinea,
                textStyle = estilo.copy(color = p.texto),
                cursorBrush = SolidColor(p.acento),
                keyboardOptions = if (alTerminar == null) KeyboardOptions(capitalization = KeyboardCapitalization.Sentences) else KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { alTerminar?.invoke() }),
                // En el PC, un texto más largo que su casilla se ve desde el principio; al entrar, el cursor va al final.
                modifier = Modifier.fillMaxWidth().focusRequester(aqui).then(if (!ES_PC || !unaLinea) Modifier else Modifier.onFocusChanged {
                    if (it.isFocused == dentro) return@onFocusChanged
                    dentro = it.isFocused
                    if (!dentro) interno = interno.copy(selection = TextRange.Zero) else if (interno.selection == TextRange.Zero) interno = interno.copy(selection = TextRange(interno.text.length))
                }).onPreviewKeyEvent { e ->
                    if (alEnter == null || e.type != KeyEventType.KeyDown || (e.key != Key.Enter && e.key != Key.NumPadEnter)) false
                    else if (!e.isShiftPressed) { alEnter(); true }
                    else if (!ES_PC || unaLinea) false
                    else {
                        // Mayús + Enter baja de renglón; en el PC, Compose no lo hace solo.
                        val s = interno.selection
                        interno = TextFieldValue(interno.text.replaceRange(s.min, s.max, "\n"), TextRange(s.min + 1))
                        alCambiar(interno.text); true
                    }
                },
            )
        }
    }
}

@Composable
fun Separador() {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(nord.linea))
}

@Composable
fun Vacio(texto: String) {
    Text(texto, style = Tipo.pequeno, color = nord.tenue, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
}

@Composable
fun CuadroIcono(icono: ImageVector, color: Color, tamano: Dp = 28.dp) {
    Box(
        Modifier.size(tamano).clip(CircleShape).background(color.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, tint = color, modifier = Modifier.size(tamano * 0.55f)) }
}

@Composable
fun Avatar(letra: String, tamano: Dp = 38.dp) {
    val p = nord
    Box(Modifier.size(tamano).clip(CircleShape).background(p.control), contentAlignment = Alignment.Center) {
        Text(letra.take(1).uppercase(), style = Tipo.fuerte.copy(fontSize = (tamano.value * 0.36f).sp), color = p.texto2)
    }
}

@Composable
fun ChipEstado(e: EstadoEscena, alPulsar: (() -> Unit)? = null) {
    val tono = when (e) {
        EstadoEscena.IDEA -> TonoChip.MORADO
        EstadoEscena.BORRADOR -> TonoChip.ACENTO
        EstadoEscena.REVISION -> TonoChip.AMARILLO
        EstadoEscena.FINAL -> TonoChip.VERDE
    }
    Chip(e.etiqueta, tono, alPulsar = alPulsar)
}

/** Selector: una sola elección, y la marca resbala con resorte. */
@Composable
fun Segmentado(opciones: List<String>, elegido: Int, alElegir: (Int) -> Unit) {
    val p = nord
    val en by animateFloatAsState(elegido.toFloat(), spring(0.72f, 420f), label = "selector")
    val alto = maxOf(32.dp, with(LocalDensity.current) { 18.sp.toDp() } + 10.dp) // crece con la letra del sistema
    BoxWithConstraints(Modifier.fillMaxWidth().height(alto + 8.dp).clip(CircleShape).background(p.tarjeta).padding(4.dp)) {
        // Con muchas opciones, cada una ocupa según lo que dice.
        val pesos = opciones.map { if (opciones.size > 3) it.length + 5f else 1f }
        val total = pesos.sum()
        val i0 = en.toInt().coerceIn(0, opciones.lastIndex)
        val i1 = (i0 + 1).coerceAtMost(opciones.lastIndex)
        val resto = (en - i0).coerceIn(-0.2f, 1f)
        val desde = maxWidth * ((pesos.take(i0).sum() + pesos[i0] * resto) / total)
        Box(Modifier.offset { IntOffset(desde.roundToPx(), 0) }.width(maxWidth * ((pesos[i0] + (pesos[i1] - pesos[i0]) * resto.coerceAtLeast(0f)) / total)).height(alto).clip(CircleShape).background(p.lleno))
        Row(Modifier.fillMaxWidth()) {
            opciones.forEachIndexed { i, o ->
                val color by animateColorAsState(if (i == elegido) p.sobreLleno else p.texto2, label = "opcion")
                Box(Modifier.weight(pesos[i]).height(alto).clip(CircleShape).clickable(role = Role.Tab) { alElegir(i) }.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Text(o, style = Tipo.diminuto, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun DialogoTexto(titulo: String, inicial: String, alCerrar: () -> Unit, marcador: String = "Escribe aquí", varias: Boolean = false, alGuardar: (String) -> Unit) {
    val p = nord
    var t by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text(titulo, style = Tipo.subtitulo, color = p.texto) },
        text = { Campo(t, { t = it }, marcador, Modifier.fillMaxWidth(), unaLinea = !varias, alEntrar = true, alEnter = if (varias) null else ({ if (t.isNotBlank()) alGuardar(t.trim()) })) },
        confirmButton = { Confirmar("Guardar", t.isNotBlank()) { alGuardar(t.trim()) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar", color = p.tenue) } },
    )
}

@Composable
fun DialogoConfirmar(titulo: String, texto: String, boton: String, alCerrar: () -> Unit, peligroso: Boolean = true, alConfirmar: () -> Unit) {
    val p = nord
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text(titulo, style = Tipo.subtitulo, color = p.texto) },
        text = { Text(texto, style = Tipo.cuerpo, color = p.texto2) },
        confirmButton = { Confirmar(boton, peligroso = peligroso) { alConfirmar(); alCerrar() } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar", color = p.tenue) } },
    )
}

/** Elegir uno de varios (personajes, proyectos, tipos…). */
@Composable
fun <T> DialogoElegir(titulo: String, opciones: List<T>, etiqueta: (T) -> String, alCerrar: () -> Unit, extra: (@Composable () -> Unit)? = null, alElegir: (T) -> Unit) {
    val p = nord
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text(titulo, style = Tipo.subtitulo, color = p.texto) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                extra?.invoke()
                opciones.forEach { o ->
                    Text(etiqueta(o), style = Tipo.cuerpo, color = p.texto, traducir = false, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { alElegir(o) }.padding(vertical = 12.dp, horizontal = 8.dp))
                }
                if (opciones.isEmpty()) Text("No hay opciones.", style = Tipo.pequeno, color = p.tenue)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cerrar", color = p.tenue) } },
    )
}

/** Menú de tres puntos con sus opciones (texto → acción). Las peligrosas empiezan con «!». */
@Composable
fun MenuPuntos(opciones: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    val p = nord
    var abierto by remember { mutableStateOf(false) }
    Box(modifier) {
        Icon(Iconos.puntos, t("Opciones"), tint = p.tenue, modifier = Modifier.toque { abierto = true }.size(32.dp).padding(5.dp))
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, shape = RoundedCornerShape(20.dp), containerColor = p.solido) {
            opciones.forEach { (texto, accion) ->
                val peligro = texto.startsWith("!")
                DropdownMenuItem(text = { Text(texto.removePrefix("!"), style = Tipo.cuerpo, color = if (peligro) p.rojo else p.texto) }, onClick = { abierto = false; accion() })
            }
        }
    }
}

/** Fila de ajuste que lleva a otra pantalla. */
@Composable
fun FilaIr(icono: ImageVector, titulo: String, detalle: String? = null, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).heightIn(min = 46.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(icono, p.texto, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = Tipo.cuerpo, color = p.texto)
            if (detalle != null) Text(detalle, style = Tipo.pequeno, color = p.tenue)
        }
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

