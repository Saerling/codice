package com.saerling.codice.ui

/* Las piezas de la tercera muestra del escritorio: hilos de luz, la esfera de puntos de la Musa, las carpetas del
   mundo, la semana en fechas y el borde cálido del modo foco. Solo se usan en el PC. */

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

val CREMA = Color(0xFFFFF1D8)
val NOCHE_LUZ = Color(0xFF1C110A)

/** Segundos transcurridos, para lo que se mueve solo. Deja de contar cuando sale de la pantalla. */
@Composable
private fun segundos(): State<Float> = produceState(0f) {
    val inicio = withFrameNanos { it }
    // A unos 20 cuadros por segundo: se ve suave y no calienta el portátil mientras se escribe.
    while (true) {
        value = (withFrameNanos { it } - inicio) / 1_000_000_000f
        kotlinx.coroutines.delay(45)
    }
}

/** Fase de los hilos: se mecen unos segundos al entrar o cuando llega el ratón y se van deteniendo. Quietos no gastan nada. */
@Composable
private fun mecer(origen: MutableInteractionSource): State<Float> {
    val fase = remember { mutableFloatStateOf(0f) }
    val encima by origen.collectIsHoveredAsState()
    var impulso by remember { mutableIntStateOf(0) }
    LaunchedEffect(encima) { if (encima) impulso++ }
    LaunchedEffect(impulso) {
        val dura = if (impulso == 0) 5f else 3.5f
        val inicio = withFrameNanos { it }
        var antes = inicio
        while (true) {
            val ahora = withFrameNanos { it }
            val s = (ahora - inicio) / 1_000_000_000f
            if (s >= dura) break
            val k = 1f - s / dura
            fase.floatValue += (ahora - antes) / 1_000_000_000f * 1.8f * minOf(1f, s / 0.5f) * k * (2f - k)
            antes = ahora
            kotlinx.coroutines.delay(28)
        }
    }
    return fase
}

/** Tarjeta oscura con hilos de luz de vela que se mecen un momento. */
@Composable
fun TarjetaLuz(modifier: Modifier = Modifier, pulso: Pulso? = null, contenido: @Composable BoxScope.() -> Unit) {
    // Con [pulso] se mueve al compás de la Musa y, en reposo, se queda quieta.
    val origen = remember { MutableInteractionSource() }
    val t: State<Float> = if (pulso == null) mecer(origen) else remember(pulso) { derivedStateOf { pulso.tiempo * 2f } }
    Box(
        modifier.hoverable(origen).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFF2A1A0E), Color(0xFF120A05)))),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(Brush.radialGradient(listOf(Color(0x99FF9A3C), Color.Transparent), Offset(w * 0.95f, h), w * 0.6f), w * 0.6f, Offset(w * 0.95f, h))
            val s = t.value
            for (i in 0 until 40) {
                val k = i / 40f
                val camino = Path().apply {
                    moveTo(w * (0.56f + 0.07f * k), h * 1.08f)
                    cubicTo(
                        w * (0.66f + 0.15f * k) + 28f * sin(s * 0.5f + k * 5f), h * 0.7f,
                        w * (1.03f - 0.3f * k) + 22f * sin(s * 0.4f + k * 7f), h * (0.59f + 0.1f * k),
                        w * 1.06f, h * (0.08f + 0.46f * k) + 18f * sin(s * 0.6f + k * 4f),
                    )
                }
                drawPath(camino, Color(1f, (0.43f + 0.43f * k), (0.16f + 0.2f * k), 0.05f + 0.13f * sin(k * 3.14f)), style = Stroke(1.4f), blendMode = BlendMode.Plus)
            }
        }
        contenido()
    }
}

/** La Musa como esfera de puntos: gira y ondula al compás de [pulso]; con él quieto, es un dibujo fijo. */
@Composable
fun OrbeDePuntos(pulso: Pulso, tamano: Dp, modifier: Modifier = Modifier) {
    val puntos = remember {
        List(420) { i ->
            val y = 1f - 2f * (i + 0.5f) / 420f
            val r = sqrt(1f - y * y)
            val a = i * 2.39996f
            floatArrayOf(r * cos(a), y, r * sin(a))
        }
    }
    Canvas(modifier.size(tamano)) {
        val cg = cos(pulso.giro)
        val sg = sin(pulso.giro)
        val onda = 0.09f * pulso.fuerza
        val fase = pulso.tiempo * 4f
        val radio = size.minDimension * 0.37f
        puntos.forEach { p ->
            val d = 1f + onda * sin(p[1] * 7f + fase)
            val x = (p[0] * cg + p[2] * sg) * d
            val z = (p[2] * cg - p[0] * sg) * d
            val cerca = ((z + 1.6f) / 2.6f).coerceIn(0f, 1f)
            drawCircle(
                Color(1f, 0.74f + 0.16f * cerca, 0.47f + 0.23f * cerca, 0.12f + 0.85f * cerca * cerca),
                radius = size.minDimension * (0.0024f + 0.006f * cerca),
                center = Offset(center.x + x * radio, center.y + p[1] * d * radio),
            )
        }
    }
}

/** La letra sobre un color vivo, de día y de noche. */
internal val TINTA_RETRATO = Color(0xFF22160C)
private val VIVOS = listOf(0xFFE0A860, 0xFFA3BFA0, 0xFFBFAEC6, 0xFFD3A39A, 0xFF9DB6D0, 0xFFD9C16E, 0xFFE29A78, 0xFF8FC2B4, 0xFFD9A3BE, 0xFFB5BE7E).map { Color(it) }

/** El color del personaje para llenar un retrato: el que escogiste, sin apagar, o uno cálido según la ficha. */
internal fun colorVivo(e: com.saerling.codice.datos.Entidad): Color {
    if (e.color == 0L) return VIVOS[Math.floorMod(e.id.hashCode(), VIVOS.size)]
    val c = Color(e.color.toInt())
    // Los muy oscuros se aclaran lo justo para que la letra se lea encima.
    return if (c.luminance() < 0.3f) androidx.compose.ui.graphics.lerp(c, Color(0xFFFFF6E4), 0.35f) else c
}

/** Carpeta de un tipo de ficha: al pasar el ratón se abre y asoman las fichas. */
@Composable
fun Carpeta(nombre: String, detalle: String, color: Color, iniciales: List<String>, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    val p = nord
    val origen = remember { MutableInteractionSource() }
    val encima by origen.collectIsHoveredAsState()
    val hundida by origen.collectIsPressedAsState()
    val abre by animateFloatAsState(if (encima) 1f else 0f, spring(0.62f, 380f), label = "carpeta")
    val escala by animateFloatAsState(if (hundida) 0.96f else 1f, spring(0.6f, 700f), label = "hundida")
    // Sin recorte ni mancha: las hojas asoman por encima al abrirse.
    Box(modifier.height(128.dp).aroSi(origen, 18.dp).graphicsLayer { scaleX = escala; scaleY = escala }.pointerHoverIcon(PointerIcon.Hand).clickable(origen, indication = null, onClickLabel = nombre, onClick = alPulsar)) {
        // La pestaña y el fondo.
        Box(Modifier.padding(top = 10.dp).size(72.dp, 30.dp).clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp)).background(color))
        Box(Modifier.fillMaxSize().padding(top = 22.dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 18.dp, bottomEnd = 18.dp)).background(color))
        val hojas = iniciales.take(3)
        hojas.forEachIndexed { i, letra ->
            // Una sola va al centro; dos o tres, en abanico.
            val lado = i - (hojas.size - 1) / 2f
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 24.dp).size(54.dp, 68.dp).graphicsLayer {
                    translationX = lado * (34f + 5f * abre) * density
                    rotationZ = lado * (8f + 5f * abre)
                    translationY = (kotlin.math.abs(lado) * 4f - abre * (18f - kotlin.math.abs(lado) * 6f)) * density
                }.shadow(3.dp, RoundedCornerShape(9.dp)).clip(RoundedCornerShape(9.dp)).background(Color(0xFFFFF6E4)).padding(top = 4.dp),
                contentAlignment = Alignment.TopCenter,
            ) { TextoPropio(letra, style = Tipo.subtitulo, color = TINTA_RETRATO) }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(66.dp)
                .graphicsLayer { rotationX = -18f * abre; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f); cameraDistance = 14f * density }
                .shadow(5.dp, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 18.dp, bottomEnd = 18.dp)).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 18.dp, bottomEnd = 18.dp)).background(p.solido).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(nombre, style = Tipo.pestana, color = p.texto, maxLines = 1)
            Text(detalle, style = Tipo.diminuto, color = p.tenue, maxLines = 1, traducir = false)
        }
    }
}

/** Dato suelto en una píldora: icono, cifra grande y de qué es. */
@Composable
fun Pildora(icono: ImageVector, cifra: String, de: String) {
    val p = nord
    Row(Modifier.clip(RoundedCornerShape(50)).background(p.tarjeta).padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(p.control), contentAlignment = Alignment.Center) { Icon(icono, null, tint = p.texto, modifier = Modifier.size(15.dp)) }
        Spacer(Modifier.width(8.dp))
        Text(cifra, style = Tipo.subtitulo, color = p.texto, traducir = false)
        Spacer(Modifier.width(6.dp))
        Text(de, style = Tipo.diminuto, color = p.tenue, maxLines = 1)
    }
}

/** La semana con sus fechas: hoy en tinta, lo escrito relleno y lo que falta por llegar solo con borde. */
@Composable
fun DiasDeLaSemana(dias: Map<String, Int>, hoy: LocalDate) {
    val p = nord
    val lunes = hoy.minusDays((hoy.dayOfWeek.value - 1).toLong())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom").forEachIndexed { i, nombre ->
            val d = lunes.plusDays(i.toLong())
            val esHoy = d == hoy
            val escrito = (dias[d.toString()] ?: 0) > 0
            Column(
                Modifier.weight(1f, fill = false).size(36.dp, 56.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (esHoy) p.lleno else if (escrito) p.control else Color.Transparent)
                    .then(if (!esHoy && !escrito) Modifier.border(1.dp, p.linea, RoundedCornerShape(18.dp)) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(nombre, style = Tipo.diminuto, maxLines = 1, color = if (esHoy) p.sobreLleno else p.tenue)
                Text("${d.dayOfMonth}", style = Tipo.pestana, color = if (esHoy) p.sobreLleno else p.texto, traducir = false)
            }
        }
    }
}

/** Borde de luz cálida alrededor de la ventana en el modo foco. No recibe clics. */
@Composable
fun BordeDeFoco() {
    // Se enciende al entrar y se queda quieto: mientras se escribe no gasta nada.
    var dentro by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dentro = true }
    val luz by animateFloatAsState(if (dentro) 1f else 0f, spring(1f, 60f), label = "foco")
    Canvas(Modifier.fillMaxSize()) {
        val fuerza = 0.3f * luz
        val calido = Color(0xFFFF8A2A).copy(alpha = fuerza)
        val g = 90.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(calido, Color.Transparent), 0f, g), size = androidx.compose.ui.geometry.Size(size.width, g))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, calido), size.height - g, size.height), topLeft = Offset(0f, size.height - g), size = androidx.compose.ui.geometry.Size(size.width, g))
        drawRect(Brush.horizontalGradient(listOf(calido, Color.Transparent), 0f, g), size = androidx.compose.ui.geometry.Size(g, size.height))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, calido), size.width - g, size.width), topLeft = Offset(size.width - g, 0f), size = androidx.compose.ui.geometry.Size(g, size.height))
    }
}

/** Clic derecho (en el PC, las mismas opciones que el menú de tres puntos). */
fun Modifier.clicDerecho(alHacer: () -> Unit): Modifier = pointerInput(alHacer) {
    awaitPointerEventScope {
        while (true) {
            val ev = awaitPointerEvent()
            if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed) {
                ev.changes.forEach { it.consume() }
                alHacer()
            }
        }
    }
}
