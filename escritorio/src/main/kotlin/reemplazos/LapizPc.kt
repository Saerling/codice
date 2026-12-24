package com.saerling.codice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Surface

/** Trazos en negro sobre blanco, recortados y con aire alrededor, como los espera el modelo. */
fun trazosAPng(trazos: List<List<Offset>>): ByteArray {
    val xs = trazos.flatten()
    val x0 = xs.minOf { it.x }; val y0 = xs.minOf { it.y }
    val ancho = (xs.maxOf { it.x } - x0).coerceAtLeast(1f); val alto = (xs.maxOf { it.y } - y0).coerceAtLeast(1f)
    val esc = minOf(1400f / ancho, 220f / alto, 4f)
    val aire = 48f
    val s = Surface.makeRasterN32Premul((ancho * esc + 2 * aire).toInt(), (alto * esc + 2 * aire).toInt())
    s.canvas.clear(-0x1)
    val pincel = Paint().apply { color = -0x1000000; mode = PaintMode.STROKE; strokeWidth = 7f; strokeCap = PaintStrokeCap.ROUND; strokeJoin = PaintStrokeJoin.ROUND; isAntiAlias = true }
    trazos.filter { it.size > 1 }.forEach { t ->
        val c = PathBuilder()
        t.forEachIndexed { i, o -> val x = (o.x - x0) * esc + aire; val y = (o.y - y0) * esc + aire; if (i == 0) c.moveTo(x, y) else c.lineTo(x, y) }
        s.canvas.drawPath(c.detach(), pincel)
    }
    return s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}

/**
 * Escribir a mano con tableta gráfica, pantalla táctil o ratón. En Linux no existe ML Kit, así que lee la Musa
 * (Gemma 4 entiende imágenes), también sin conexión. Al dejar de escribir un momento, el texto se inserta.
 */
@Composable
fun PanelEscrituraMano(alInsertar: (String) -> Unit, alCerrar: () -> Unit) {
    val p = nord
    val a = app()
    val alcance = rememberCoroutineScope()
    val trazos = remember { mutableStateListOf<List<Offset>>() }
    var actual by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var estado by remember { mutableStateOf(t("Preparando el reconocimiento…")) }
    var listo by remember { mutableStateOf(false) }
    var leyendo by remember { mutableStateOf(false) }
    var ultimoTrazo by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        listo = !a.repo.actual.ajustes.iaApagada && a.asegurarMotor()
        estado = t(
            if (listo) "Escribe aquí; se inserta al detenerte."
            else if (a.repo.actual.ajustes.iaApagada) "La IA está apagada en este proyecto (Ajustes › IA)."
            else "Para leer tu letra, descarga el modelo en Musa › Modelo.",
        )
    }

    // Al soltar el lápiz 1,2 s, la Musa lee lo escrito.
    LaunchedEffect(ultimoTrazo) {
        if (ultimoTrazo == 0L || !listo || leyendo) return@LaunchedEffect
        delay(1200)
        if (trazos.isEmpty()) return@LaunchedEffect
        val hechos = trazos.toList()
        leyendo = true
        estado = t("Leyendo tu letra…")
        alcance.launch {
            try {
                val r = a.motor.leerImagen(trazosAPng(hechos))
                if (r.isNotBlank()) alInsertar(r)
                repeat(hechos.size) { if (trazos.isNotEmpty()) trazos.removeAt(0) }
                estado = t("Escribe aquí; se inserta al detenerte.")
            } catch (e: Exception) {
                estado = "${t("No se pudo leer:")} ${e.message}"
            }
            leyendo = false
            if (trazos.isNotEmpty()) ultimoTrazo = System.currentTimeMillis()
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(18.dp)).background(p.tarjeta)
            .border(1.dp, p.linea, RoundedCornerShape(18.dp)).padding(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(estado, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f), traducir = false)
            Chip(t("Espacio")) { alInsertar(" ") }
            Chip(t("Borrar")) { trazos.clear() }
            Chip(t("Cerrar")) { alCerrar() }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp)).background(p.fondo)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull() ?: continue
                            when {
                                c.pressed && !c.previousPressed -> actual = listOf(c.position)
                                c.pressed -> actual = actual + c.position
                                !c.pressed && c.previousPressed -> {
                                    if (actual.size > 1) trazos.add(actual)
                                    actual = emptyList()
                                    ultimoTrazo = System.currentTimeMillis()
                                }
                            }
                            c.consume()
                        }
                    }
                },
        ) {
            (trazos + listOf(actual)).forEach { t ->
                if (t.size < 2) return@forEach
                val path = Path().apply { moveTo(t.first().x, t.first().y); t.drop(1).forEach { lineTo(it.x, it.y) } }
                drawPath(path, p.tinta, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawLine(p.linea, Offset(0f, size.height * 0.72f), Offset(size.width, size.height * 0.72f), 1.dp.toPx())
        }
    }
}
