package com.saerling.codice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.delay

/**
 * Escribir a mano con lápiz (M-Pencil, S Pen) o con el dedo. El reconocimiento corre en el
 * dispositivo con ML Kit (no necesita Google Play Services); el modelo de español se descarga
 * una sola vez (~20 MB). Al dejar de escribir un momento, el texto reconocido se inserta en el cursor.
 */
@Composable
fun PanelEscrituraMano(alInsertar: (String) -> Unit, alCerrar: () -> Unit) {
    val p = nord
    val trazos = remember { mutableStateListOf<List<Triple<Float, Float, Long>>>() }
    var actual by remember { mutableStateOf<List<Triple<Float, Float, Long>>>(emptyList()) }
    var estado by remember { mutableStateOf(t("Preparando el reconocimiento…")) }
    var candidatos by remember { mutableStateOf<List<String>>(emptyList()) }
    var listo by remember { mutableStateOf(false) }
    var soloLapiz by remember { mutableStateOf(false) }
    var ultimoTrazo by remember { mutableStateOf(0L) }

    val modelo = remember {
        DigitalInkRecognitionModelIdentifier.fromLanguageTag("es")?.let { DigitalInkRecognitionModel.builder(it).build() }
    }
    val reconocedor = remember(modelo) { modelo?.let { DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(it).build()) } }

    LaunchedEffect(modelo) {
        if (modelo == null) { estado = t("El reconocimiento de escritura no está disponible."); return@LaunchedEffect }
        val gestor = RemoteModelManager.getInstance()
        gestor.isModelDownloaded(modelo).addOnSuccessListener { ya ->
            if (ya) { listo = true; estado = t("Escribe aquí; se inserta al detenerte.") }
            else {
                estado = t("Descargando el modelo de escritura en español (una sola vez)…")
                gestor.download(modelo, DownloadConditions.Builder().build())
                    .addOnSuccessListener { listo = true; estado = t("Listo. Escribe aquí; se inserta al detenerte.") }
                    .addOnFailureListener { estado = t("No se pudo descargar el modelo. Revisa la conexión.") }
            }
        }
    }

    fun reconocer() {
        val r = reconocedor ?: return
        if (trazos.isEmpty()) return
        val ink = Ink.builder()
        trazos.forEach { t -> ink.addStroke(Ink.Stroke.builder().apply { t.forEach { (x, y, ms) -> addPoint(Ink.Point.create(x, y, ms)) } }.build()) }
        r.recognize(ink.build()).addOnSuccessListener { res ->
            candidatos = res.candidates.map { it.text }.take(4)
            val mejor = candidatos.firstOrNull()
            if (mejor != null) { alInsertar(mejor); trazos.clear() }
        }
    }

    // Al soltar el lápiz 900 ms, se reconoce lo escrito.
    LaunchedEffect(ultimoTrazo) {
        if (ultimoTrazo == 0L || !listo) return@LaunchedEffect
        delay(900)
        reconocer()
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(18.dp)).background(p.tarjeta)
            .border(1.dp, p.linea, RoundedCornerShape(18.dp)).padding(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(estado, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
            Chip(t("Solo lápiz"), if (soloLapiz) TonoChip.ACENTO else TonoChip.NEUTRO) { soloLapiz = !soloLapiz }
            Chip(t("Espacio")) { alInsertar(" ") }
            Chip(t("Borrar")) { trazos.clear(); candidatos = emptyList() }
            Chip(t("Cerrar")) { alCerrar() }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp)).background(p.fondo)
                .pointerInput(soloLapiz) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull() ?: continue
                            if (soloLapiz && c.type != PointerType.Stylus) continue
                            val punto = Triple(c.position.x, c.position.y, System.currentTimeMillis())
                            when {
                                c.pressed && !c.previousPressed -> { actual = listOf(punto) }
                                c.pressed -> actual = actual + punto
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
                val path = Path().apply {
                    moveTo(t.first().first, t.first().second)
                    t.drop(1).forEach { lineTo(it.first, it.second) }
                }
                drawPath(path, p.tinta, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawLine(p.linea, Offset(0f, size.height * 0.72f), Offset(size.width, size.height * 0.72f), 1.dp.toPx())
        }
        if (candidatos.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t("¿Era otra?"), style = Tipo.diminuto, color = p.tenue)
                Spacer(Modifier.width(2.dp))
                candidatos.drop(1).forEach { c -> Chip(c) { alInsertar("\u0008" + c) } }
            }
        }
    }
}
