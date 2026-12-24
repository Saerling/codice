package com.saerling.codice.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * La luz de Códice: una sola, quieta detrás de toda la app. Es una imagen de 5 KB que no guarda colores sino
 * cuánto hay de cada uno (rojo = del tono medio, verde = del más claro); el tema pone los tres tonos. Por eso los
 * catorce temas llevan la misma luz, cada uno con la suya. No se anima y en reposo no pinta nada.
 */

/** Los tres tonos de una luz, del fondo al brillo. */
data class TonosLuz(val a: Color, val b: Color, val c: Color)

/** Cuánto se sosiega la luz: 0 en la portada, 1 donde se lee. Se lee al dibujar: cambiarla no recompone nada. */
var luzCalma by mutableFloatStateOf(1f)

private fun filtroDe(p: Paleta, calma: Float): ColorFilter {
    val a = lerp(p.luzViva.a, p.luz.a, calma)
    val b = lerp(p.luzViva.b, p.luz.b, calma)
    val c = lerp(p.luzViva.c, p.luz.c, calma)
    fun fila(x: Float, y: Float, z: Float) = floatArrayOf(y - x, z - x, 0f, 0f, x * 255f)
    return ColorFilter.colorMatrix(ColorMatrix(fila(a.red, b.red, c.red) + fila(a.green, b.green, c.green) + fila(a.blue, b.blue, c.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** Pinta la luz del tema. [calma] nula = la de toda la app, que cambia al subir a la portada. */
fun Modifier.luz(calma: Float? = null): Modifier = composed {
    val p = nord
    val mapa = mapaLuz()
    val guardado = remember(p) { arrayOfNulls<Any>(2) }
    drawBehind {
        val k = calma ?: luzCalma
        if (guardado[0] != k) { guardado[0] = k; guardado[1] = filtroDe(p, k) }
        val e = max(size.width / mapa.width, size.height / mapa.height)
        val w = mapa.width * e
        val h = mapa.height * e
        clipRect {
            drawImage(
                mapa, IntOffset.Zero, IntSize(mapa.width, mapa.height), IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
                IntSize(w.toInt() + 1, h.toInt() + 1), colorFilter = guardado[1] as ColorFilter, filterQuality = FilterQuality.Medium,
            )
            drawRect(pincelGrano)
        }
    }
}

/** El fondo de toda la app, en su propia capa: al mover lo de encima, el teléfono solo la copia. */
@Composable
fun FondoLuz() {
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.luz())
}

// ---------------- El signo: una hoja, cuatro veces ----------------

private fun mezcla(a: Float, b: Float, k: Float) = a + (b - a) * k

private fun Path.hoja(q: Array<Offset>, junta: Float, esquina: Float) {
    for (i in 0..3) {
        val r = if (i == 1 || i == 2) esquina else junta
        val v = q[i]
        val antes = q[(i + 3) % 4]
        val luego = q[(i + 1) % 4]
        fun hacia(o: Offset): Offset { val d = hypot(o.x - v.x, o.y - v.y); return v + (o - v) * (min(r, d / 2) / max(d, 0.001f)) }
        val e = hacia(antes)
        val s = hacia(luego)
        if (i == 0) moveTo(e.x, e.y) else lineTo(e.x, e.y)
        quadraticTo(v.x, v.y, s.x, s.y)
    }
    close()
}

/**
 * Un códice de pie. [abierto] 1 = cuatro hojas sueltas (en reposo), 0 = un libro abierto de frente; [ojos] cuánto los abre.
 * Los ojos son huecos: se ve la luz de atrás.
 */
fun DrawScope.signo(c: Offset, r: Float, color: Color, abierto: Float = 1f, ojos: Float = 0f) {
    val k = abierto
    fun cuerpo() {
        val camino = Path()
        for (s in intArrayOf(-1, 1)) {
            val sube = if (s > 0) 0.13f * k else 0f
            val a = mezcla(0.468f, 0.47f, k)
            val b = mezcla(0.9f, 1.06f, k)
            val g = 0.045f * k - 0.01f * (1 - k)
            fun q(x: Float, y: Float) = Offset(c.x + s * x * r, c.y + y * r)
            val x = a + 2 * g
            val junta = 0.1f * k * r
            val esquina = mezcla(0.13f, 0.1f, k) * r
            camino.hoja(arrayOf(q(g, mezcla(-0.56f, -0.62f, k) - sube), q(a, mezcla(-0.654f, -0.98f, k) - sube), q(a, mezcla(0.717f, 0.62f, k) - sube), q(g, mezcla(0.8f, 0.94f, k) - sube)), junta, junta)
            camino.hoja(arrayOf(q(x, mezcla(-0.654f, -0.86f, k)), q(b, mezcla(-0.74f, -0.62f, k)), q(b, mezcla(0.64f, 0.94f, k)), q(x, mezcla(0.717f, 0.72f, k))), junta, esquina)
        }
        drawPath(camino, color)
    }
    if (ojos <= 0.03f) { cuerpo(); return }
    val alto = max(0.42f * r * ojos, 0.05f * r)
    val ancho = 0.17f * r
    val huecos = Path().apply {
        for (s in intArrayOf(-1, 1)) addRoundRect(RoundRect(Rect(Offset(c.x + s * 0.3f * r - ancho / 2, c.y - 0.16f * r - alto / 2), Size(ancho, alto)), CornerRadius(ancho / 2)))
    }
    clipPath(huecos, ClipOp.Difference) { cuerpo() }
}

/** El signo que se cierra y abre los ojos cuando pasa algo, parpadea una vez y vuelve a abrirse. */
class EstadoSigno {
    val abierto = Animatable(1f)
    val ojos = Animatable(0f)
    suspend fun despertar() {
        abierto.animateTo(0f, spring(0.62f, 190f, 0.02f))
        ojos.animateTo(1f, spring(0.59f, 260f))
        delay(900)
        ojos.animateTo(0.08f, spring(1f, 2200f)); ojos.animateTo(1f, spring(0.7f, 700f))
    }
    suspend fun dormir() {
        ojos.animateTo(0f, spring(1f, 900f))
        abierto.animateTo(1f, spring(0.62f, 190f))
    }
}

@Composable
fun Signo(tamano: Dp, modifier: Modifier = Modifier, color: Color = nord.texto, despierto: Boolean = false) {
    val e = remember { EstadoSigno() }
    LaunchedEffect(despierto) { if (despierto) e.despertar() else if (e.abierto.value < 1f) e.dormir() }
    Canvas(modifier.size(tamano)) { signo(center, size.minDimension / 2 * 0.86f, color, e.abierto.value, e.ojos.value) }
}

/** Puntos en órbita: el indicador de carga de todas las apps hermanas. Solo gira mientras se ve. */
@Composable
fun PuntosOrbita(tamano: Dp, color: Color = nord.texto) {
    val giro by rememberInfiniteTransition(label = "orbita").animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "giro")
    Canvas(Modifier.size(tamano)) {
        val r = size.minDimension / 2
        drawCircle(color, r * 0.26f)
        drawCircle(color, r * 0.17f, center + Offset(cos(giro), sin(giro)) * (r * 0.8f))
        drawCircle(color.copy(alpha = 0.6f), r * 0.12f, center + Offset(cos(giro + 2.4f), sin(giro + 2.4f)) * (r * 0.8f))
    }
}

