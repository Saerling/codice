package com.saerling.codice.ui

/* El mapa de relaciones del PC: se escoge una clase de flecha y se arrastra de un personaje a otro. Puede haber
   varias flechas entre los mismos dos, cada una ligada al fragmento que la provocó. Sin arrastrar: «Vínculo». */

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.produceState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Relacion
import com.saerling.codice.datos.VINCULOS_FAMILIA
import com.saerling.codice.datos.VINCULOS_ROMANCE
import com.saerling.codice.datos.vinculoConSentido
import com.saerling.codice.util.Texto
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private fun colorVinculo(tipo: String, p: Paleta): Color = when {
    tipo in VINCULOS_ROMANCE || tipo.contains("Amor") -> p.rojo
    tipo in VINCULOS_FAMILIA -> p.verde
    tipo.contains("Enemig") -> p.texto
    tipo.contains("Rival") -> p.naranja
    tipo.contains("Maestr") || tipo.contains("Discíp") -> p.morado
    tipo.contains("Amig") -> p.verde
    else -> p.acento
}

private fun rayas(tipo: String): PathEffect? = when {
    tipo.contains("Rival") || tipo.contains("Enemig") -> PathEffect.dashPathEffect(floatArrayOf(14f, 9f))
    tipo.contains("Ex") || tipo.contains("no correspondido") || tipo.contains("Secreto") -> PathEffect.dashPathEffect(floatArrayOf(4f, 8f))
    else -> null
}

private fun DrawScope.punta(en: Offset, desde: Offset, color: Color) {
    val v = en - desde
    val d = v / v.getDistance().coerceAtLeast(1f)
    val n = Offset(-d.y, d.x)
    val l = 13.dp.toPx()
    drawPath(Path().apply { moveTo(en.x, en.y); (en - d * l + n * (l * 0.5f)).let { lineTo(it.x, it.y) }; (en - d * l - n * (l * 0.5f)).let { lineTo(it.x, it.y) }; close() }, color)
}

private class Curva(val r: Relacion, val ini: Offset, val control: Offset, val fin: Offset) {
    fun en(t: Float) = ini * ((1 - t) * (1 - t)) + control * (2 * (1 - t) * t) + fin * (t * t)
}

@Composable
fun MapaFlechas(nav: Navegador, pr: Proyecto, modifier: Modifier = Modifier, elegir: (String) -> Unit) {
    val a = app()
    val p = nord
    val tipos = pr.tiposDeVinculo()
    var tipo by remember { mutableStateOf(tipos.first()) }
    var editar by remember { mutableStateOf<Relacion?>(null) }
    var nuevo by remember { mutableStateOf(false) }
    val gente = remember(pr.entidades, pr.relaciones) {
        (pr.personajes().filter { !it.propuesta }.map { it.id } + pr.relaciones.flatMap { listOf(it.a, it.b) }).distinct().filter { pr.entidad(it) != null }
    }
    var tam by remember { mutableStateOf(Size.Zero) }
    // En círculo, para que ninguno quede encima de otro; luego cada quien se puede acomodar arrastrando su nombre.
    val movidos = remember { mutableStateMapOf<String, Offset>() }
    var escala by remember { mutableStateOf(1f) }
    var corrido by remember { mutableStateOf(Offset.Zero) }
    fun sitio(id: String): Offset {
        val i = gente.indexOf(id).coerceAtLeast(0)
        val base = if (gente.size < 2) Offset.Zero else {
            val ang = 2 * Math.PI * i / gente.size - Math.PI / 2
            Offset(cos(ang).toFloat() * tam.width * 0.36f, sin(ang).toFloat() * tam.height * 0.36f)
        }
        return Offset(tam.width / 2, tam.height / 2) + corrido + (base + (movidos[id] ?: Offset.Zero)) * escala
    }
    val medidor = rememberTextMeasurer(cacheSize = 64)
    fun curvas(radio: Float, separa: Float): List<Curva> {
        val porPar = pr.relaciones.filter { it.a in gente && it.b in gente && it.a != it.b }.groupBy { setOf(it.a, it.b) }
        return porPar.values.flatMap { grupo ->
            grupo.mapIndexed { k, r ->
                val (x, y) = if (r.a < r.b) r.a to r.b else r.b to r.a
                val ab = sitio(y) - sitio(x)
                val normal = Offset(-ab.y, ab.x) / ab.getDistance().coerceAtLeast(1f)
                val control = (sitio(x) + sitio(y)) / 2f + normal * ((k - (grupo.size - 1) / 2f) * separa)
                // La punta queda fuera del círculo y, si la flecha pasa por el nombre, más allá de él.
                // separa/15 son 6 dp: el margen de la píldora del nombre.
                fun borde(id: String, extra: Float): Offset {
                    val s = sitio(id)
                    val v = control - s
                    val largo = v.getDistance().coerceAtLeast(1f)
                    val d = v / largo
                    var t = radio + extra
                    if (d.y > 0f) {
                        val nombre = medidor.measure(pr.entidad(id)?.nombre.orEmpty(), Tipo.pestana).size
                        val m = separa / 15f
                        val arriba = radio + m
                        val ancho = nombre.width / 2f + m
                        if (arriba / d.y * abs(d.x) <= ancho)
                            t = maxOf(t, minOf((arriba + nombre.height) / d.y, ancho / abs(d.x).coerceAtLeast(0.001f)) + m / 2)
                    }
                    // Nunca más allá de la curva: la punta no se voltea cuando dos están muy juntos.
                    return s + d * minOf(t, largo * 0.8f)
                }
                Curva(r, borde(r.a, 4f), control, borde(r.b, 6f))
            }
        }
    }
    val fotos by produceState<Map<String, ImageBitmap>>(emptyMap(), gente, pr.entidades) {
        value = withContext(Dispatchers.IO) { gente.mapNotNull { id -> pr.entidad(id)?.imagen?.takeIf { it.isNotBlank() }?.let { img -> cargarMiniatura(a.repo.archivo(img), 160)?.asImageBitmap()?.let { id to it } } }.toMap() }
    }
    var tirando by remember { mutableStateOf<Pair<String, Offset>?>(null) }

    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.tarjeta).onSizeChanged { tam = Size(it.width.toFloat(), it.height.toFloat()) }) {
            if (gente.size < 2) Text("Crea dos personajes y podrás unirlos con flechas.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp))
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(pr.relaciones, gente, tipo) {
                        var moviendo: String? = null
                        var fondo = false
                        detectDragGestures(
                            onDragStart = { en ->
                                val radio = 30.dp.toPx()
                                val bajo = gente.firstOrNull { (sitio(it) - en).getDistance() < radio }
                                if (bajo != null) tirando = bajo to en
                                // Arrastrar el nombre (debajo del círculo) acomoda al personaje.
                                else {
                                    moviendo = gente.firstOrNull { val s = sitio(it); hypot(en.x - s.x, en.y - (s.y + radio + 14.dp.toPx())) < 40.dp.toPx() }
                                    fondo = moviendo == null
                                }
                            },
                            onDrag = { c, d ->
                                c.consume()
                                tirando?.let { tirando = it.first to c.position }
                                moviendo?.let { movidos[it] = (movidos[it] ?: Offset.Zero) + d / escala }
                                if (fondo) corrido += d
                            },
                            onDragEnd = {
                                tirando?.let { (de, hasta) ->
                                    val a0 = gente.firstOrNull { it != de && (sitio(it) - hasta).getDistance() < 40.dp.toPx() }
                                    if (a0 != null) editar = Relacion(Texto.nuevoId(), de, a0, tipo)
                                }
                                tirando = null; moviendo = null; fondo = false
                            },
                            onDragCancel = { tirando = null; moviendo = null; fondo = false },
                        )
                    }
                    // La rueda del ratón acerca y aleja.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull() ?: continue
                                if (ev.type != PointerEventType.Scroll || c.scrollDelta.y == 0f) continue
                                escala = (escala * if (c.scrollDelta.y < 0) 1.12f else 1 / 1.12f).coerceIn(0.4f, 3f)
                                c.consume()
                            }
                        }
                    }
                    .pointerInput(pr.relaciones, gente) {
                        detectTapGestures { en ->
                            val radio = 30.dp.toPx()
                            val persona = gente.firstOrNull { (sitio(it) - en).getDistance() < radio }
                            if (persona != null) elegir(persona)
                            else curvas(radio, 90.dp.toPx()).firstOrNull { c -> (0..20).any { (c.en(it / 20f) - en).getDistance() < 14.dp.toPx() } }?.let { editar = it.r }
                        }
                    },
            ) {
                val radio = 30.dp.toPx()
                curvas(radio, 90.dp.toPx()).forEach { c ->
                    val color = colorVinculo(c.r.tipo, p)
                    drawPath(Path().apply { moveTo(c.ini.x, c.ini.y); quadraticTo(c.control.x, c.control.y, c.fin.x, c.fin.y) }, color, style = Stroke(2.5.dp.toPx(), pathEffect = rayas(c.r.tipo)))
                    punta(c.fin, c.control, color)
                    if (!vinculoConSentido(c.r.tipo)) punta(c.ini, c.control, color)
                    val tx = medidor.measure(t(c.r.tipo) + if (c.r.cita.isNotBlank()) " · ❞" else "", Tipo.diminuto.copy(color = p.texto))
                    val medio = c.en(0.5f)
                    val caja = Size(tx.size.width + 20.dp.toPx(), tx.size.height + 6.dp.toPx())
                    val esquina = medio - Offset(caja.width / 2, caja.height / 2)
                    drawRoundRect(p.solido, esquina, caja, CornerRadius(caja.height))
                    drawRoundRect(color, esquina, caja, CornerRadius(caja.height), style = Stroke(1.dp.toPx()))
                    drawText(tx, topLeft = medio - Offset(tx.size.width / 2f, tx.size.height / 2f))
                }
                tirando?.let { (de, hasta) ->
                    val color = colorVinculo(tipo, p)
                    drawLine(color, sitio(de), hasta, 3.dp.toPx(), pathEffect = rayas(tipo))
                    punta(hasta, sitio(de), color)
                }
                gente.forEach { id ->
                    val e = pr.entidad(id) ?: return@forEach
                    val s = sitio(id)
                    drawCircle(p.solido, radio + 5.dp.toPx(), s)
                    drawCircle(colorDe(e, p).copy(alpha = 0.35f), radio, s)
                    val letra = medidor.measure(e.nombre.take(1).uppercase(), Tipo.subtitulo.copy(color = p.texto))
                    val foto = fotos[id]
                    if (foto == null) drawText(letra, topLeft = s - Offset(letra.size.width / 2f, letra.size.height / 2f))
                    else clipPath(Path().apply { addOval(Rect(s, radio)) }) {
                        val lado = minOf(foto.width, foto.height)
                        drawImage(foto, IntOffset((foto.width - lado) / 2, (foto.height - lado) / 2), IntSize(lado, lado), IntOffset((s.x - radio).toInt(), (s.y - radio).toInt()), IntSize((radio * 2).toInt(), (radio * 2).toInt()))
                    }
                    val nombre = medidor.measure(e.nombre, Tipo.pestana.copy(color = p.texto))
                    val enNombre = s + Offset(-nombre.size.width / 2f, radio + 6.dp.toPx())
                    drawRoundRect(p.solido, enNombre - Offset(6.dp.toPx(), 0f), Size(nombre.size.width + 12.dp.toPx(), nombre.size.height.toFloat()), CornerRadius(nombre.size.height.toFloat()))
                    drawText(nombre, topLeft = enNombre)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tipos.forEach { tp ->
                    Row(
                        Modifier.clip(CircleShape).background(if (tp == tipo) p.lleno else p.tarjeta).clickable { tipo = tp }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val color = if (tp == tipo) p.sobreLleno else colorVinculo(tp, p)
                        Canvas(Modifier.size(24.dp, 10.dp)) {
                            drawLine(color, Offset(0f, size.height / 2), Offset(size.width - 6.dp.toPx(), size.height / 2), 2.5.dp.toPx(), pathEffect = rayas(tp))
                            punta(Offset(size.width, size.height / 2), Offset(0f, size.height / 2), color)
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(t(tp), style = Tipo.diminuto, color = if (tp == tipo) p.sobreLleno else p.texto, traducir = false)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Boton("Vínculo", pequeno = true, icono = Iconos.mas) { nuevo = true }
        }
        Text("Escoge la flecha y arrástrala de un personaje a otro. La rueda acerca, arrastra el fondo o un nombre para acomodar y haz clic en una flecha para cambiarla.", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 6.dp))
    }

    editar?.let { r ->
        val existe = pr.relaciones.any { it.id == r.id }
        DialogoVinculo(pr, r, r.cita, { editar = null }, if (existe) ({ a.repo.eliminarRelacion(r.id); editar = null }) else null,
            if (pr.escena(r.escena) != null) ({ editar = null; abrirFragmento(a.repo, nav, r.escena, r.cita) }) else null,
        ) { a.repo.guardarRelacion(it); editar = null }
    }
    if (nuevo) DialogoVinculo(pr, null, "", { nuevo = false }) { a.repo.guardarRelacion(it); nuevo = false }
}

/** Quién con quién y qué clase de flecha. [r] es el vínculo que se cambia (o el recién tirado); null = uno nuevo. */
@Composable
fun DialogoVinculo(pr: Proyecto, r: Relacion?, cita: String, alCerrar: () -> Unit, alBorrar: (() -> Unit)? = null, alAbrir: (() -> Unit)? = null, alGuardar: (Relacion) -> Unit) {
    val p = nord
    val gente = pr.personajes().filter { !it.propuesta }
    var de by remember { mutableStateOf(r?.a ?: gente.getOrNull(0)?.id.orEmpty()) }
    var para by remember { mutableStateOf(r?.b ?: gente.getOrNull(1)?.id.orEmpty()) }
    var tipo by remember { mutableStateOf(r?.tipo ?: pr.tiposDeVinculo().first()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.solido,
        title = { Text("Vínculo", style = Tipo.subtitulo, color = p.texto) },
        text = {
            Column(Modifier.width(420.dp)) {
                if (cita.isNotBlank()) TextoPropio("«$cita»", style = Tipo.pequeno, color = p.texto2, maxLines = 4, modifier = Modifier.padding(bottom = 10.dp))
                if (gente.size < 2) Text("Hacen falta dos personajes: créalos en Mundo.", style = Tipo.pequeno, color = p.tenue)
                Etiqueta("De", Modifier.padding(bottom = 4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { gente.forEach { c -> Chip(c.nombre, elegido(c.id == de), traducir = false) { de = c.id } } }
                Etiqueta("Hacia", Modifier.padding(top = 10.dp, bottom = 4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { gente.forEach { c -> Chip(c.nombre, elegido(c.id == para), traducir = false) { para = c.id } } }
                Etiqueta("Clase de flecha", Modifier.padding(top = 10.dp, bottom = 4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { pr.tiposDeVinculo().forEach { tp -> Chip(tp, elegido(tp == tipo)) { tipo = tp } } }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (alAbrir != null) Text("Abrir en el capítulo", style = Tipo.pequeno, color = p.acento, modifier = Modifier.clickable(onClick = alAbrir))
                    if (alBorrar != null) Text("Borrar vínculo", style = Tipo.pequeno, color = p.rojo, modifier = Modifier.clickable(onClick = alBorrar))
                }
            }
        },
        confirmButton = {
            Boton("Guardar", principal = true, habilitado = de.isNotBlank() && para.isNotBlank() && de != para) {
                alGuardar((r ?: Relacion(Texto.nuevoId(), de, para, tipo)).copy(a = de, b = para, tipo = tipo))
            }
        },
        dismissButton = { Boton("Cancelar", alPulsar = alCerrar) },
    )
}
