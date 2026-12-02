package com.saerling.codice.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawBehind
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

@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    relleno: PaddingValues = PaddingValues(14.dp),
    alPulsar: (() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val p = nord
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.tarjeta)
            .border(1.dp, bordeLuz(p), RoundedCornerShape(18.dp))
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier)
            .padding(relleno),
        content = contenido,
    )
}

/** Profundidad por tono, no por sombra: un filo de luz arriba que se apaga hacia abajo. */
fun bordeLuz(p: Paleta): Brush = Brush.verticalGradient(
    listOf(if (p.claro) Color.White.copy(alpha = 0.9f) else p.texto.copy(alpha = 0.10f), p.linea),
)

// ---- Grano de papel (muy sutil) para el editor ----
private val pincelGrano: ShaderBrush by lazy {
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

fun Modifier.papel(p: Paleta): Modifier = this.background(p.fondo).drawBehind { drawRect(pincelGrano) }

enum class TonoChip { NEUTRO, ACENTO, VERDE, AMARILLO, ROJO, NARANJA, MORADO }

@Composable
fun Chip(texto: String, tono: TonoChip = TonoChip.NEUTRO, icono: ImageVector? = null, alPulsar: (() -> Unit)? = null) {
    val p = nord
    val color = when (tono) {
        TonoChip.NEUTRO -> p.texto2
        TonoChip.ACENTO -> p.acento
        TonoChip.VERDE -> p.verde
        TonoChip.AMARILLO -> p.amarillo
        TonoChip.ROJO -> p.rojo
        TonoChip.NARANJA -> p.naranja
        TonoChip.MORADO -> p.morado
    }
    val fondo = if (tono == TonoChip.NEUTRO) p.control else color.copy(alpha = 0.15f)
    Row(
        Modifier
            .clip(CircleShape)
            .background(fondo)
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icono != null) Icon(icono, null, tint = color, modifier = Modifier.size(13.dp))
        Text(texto, style = Tipo.diminuto, color = color, maxLines = 1)
    }
}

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
    val fondo = if (principal) p.acento else p.control
    val color = if (principal) p.sobreAcento else p.texto
    Row(
        modifier
            .alpha(if (habilitado) 1f else 0.45f)
            .clip(RoundedCornerShape(if (pequeno) 10.dp else 12.dp))
            .background(fondo)
            .clickable(enabled = habilitado, onClick = alPulsar)
            .padding(horizontal = if (pequeno) 10.dp else 13.dp, vertical = if (pequeno) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icono != null) Icon(icono, null, tint = color, modifier = Modifier.size(if (pequeno) 14.dp else 17.dp))
        Text(texto, style = if (pequeno) Tipo.pequeno.copy(fontWeight = Tipo.fuerte.fontWeight) else Tipo.fuerte, color = color, maxLines = 1)
    }
}

@Composable
fun BotonIcono(icono: ImageVector, descripcion: String?, modifier: Modifier = Modifier, tinte: Color? = null, alPulsar: () -> Unit) {
    val p = nord
    Box(
        modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.tarjeta)
            .border(1.dp, p.linea, RoundedCornerShape(12.dp))
            .clickable(onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, tint = tinte ?: p.texto2, modifier = Modifier.size(18.dp)) }
}

@Composable
fun Etiqueta(texto: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(texto.uppercase(), style = Tipo.etiqueta, color = color ?: nord.tenue, modifier = modifier)
}

@Composable
fun Encabezado(titulo: String, volver: (() -> Unit)? = null, textoVolver: String = "Atrás", acciones: @Composable RowScope.() -> Unit = {}) {
    val p = nord
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)) {
        if (volver != null) {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = volver).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.atras, null, tint = p.tenue, modifier = Modifier.size(16.dp))
                Text(textoVolver, style = Tipo.pequeno, color = p.tenue)
            }
            Spacer(Modifier.height(4.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, style = Tipo.titulo, color = p.texto, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = acciones)
        }
    }
}

@Composable
fun Barra(fraccion: Float, modifier: Modifier = Modifier, alto: Dp = 6.dp) {
    val p = nord
    Box(modifier.fillMaxWidth().height(alto).clip(CircleShape).background(p.control)) {
        Box(
            Modifier
                .fillMaxWidth(fraccion.coerceIn(0f, 1f))
                .height(alto)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(p.acento3, p.acento))),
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

/** El orbe de la Musa: halo suave, sin neón. Late mientras piensa. */
@Composable
fun Orbe(tamano: Dp, pensando: Boolean = false) {
    val transicion = rememberInfiniteTransition(label = "orbe")
    val pulso by transicion.animateFloat(
        initialValue = 0.92f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulso",
    )
    val escala = if (pensando) pulso else 1f
    Canvas(Modifier.size(tamano)) {
        val r = size.minDimension / 2 * escala
        drawCircle(Color(0x3388C0D0), radius = r * 1.25f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFECEFF4), Color(0xFF88C0D0), Color(0xFF5E81AC), Color(0xFFB48EAD)),
                center = Offset(size.width * 0.36f, size.height * 0.3f),
                radius = r * 1.5f,
            ),
            radius = r,
        )
    }
}

@Composable
fun Interruptor(activo: Boolean, alCambiar: (Boolean) -> Unit) {
    val p = nord
    Box(
        Modifier
            .size(width = 38.dp, height = 22.dp)
            .clip(CircleShape)
            .background(if (activo) p.acento else p.borde)
            .clickable { alCambiar(!activo) }
            .padding(3.dp),
        contentAlignment = if (activo) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(16.dp).clip(CircleShape).background(Color(0xFFECEFF4))) }
}

@Composable
fun FilaInterruptor(titulo: String, detalle: String? = null, icono: ImageVector? = null, activo: Boolean, alCambiar: (Boolean) -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) {
            Icon(icono, null, tint = p.tenue, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(9.dp))
        }
        Column(Modifier.weight(1f)) {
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
) {
    val p = nord
    Row(
        modifier
            .clip(RoundedCornerShape(13.dp))
            .background(p.tarjeta)
            .border(1.dp, p.linea, RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = if (unaLinea) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (icono != null) {
            Icon(icono, null, tint = p.tenue, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(9.dp))
        }
        Box(Modifier.weight(1f)) {
            if (valor.isEmpty()) Text(marcador, style = estilo, color = p.tenue)
            BasicTextField(
                value = valor,
                onValueChange = alCambiar,
                singleLine = unaLinea,
                textStyle = estilo.copy(color = p.texto),
                cursorBrush = SolidColor(p.acento),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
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
        Modifier.size(tamano).clip(RoundedCornerShape(9.dp)).background(color.copy(alpha = 0.16f)),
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
