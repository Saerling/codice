package com.saerling.codice.ui

import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Evento
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.util.Texto
import java.time.LocalDate
import java.time.YearMonth

/** Cronología del mundo: lista ordenable, horizontal, vertical o calendario, filtrable por personaje. */
@Composable
fun PantallaLineaTiempo(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var vista by rememberSaveable { mutableStateOf(0) }
    var filtro by rememberSaveable { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<Evento?>(null) }
    fun menuEvento(ev: Evento) = listOfNotNull(
        Opcion(t("Editar"), Iconos.pluma) { editando = ev },
        if (pr.escena(ev.escenaId) != null) Opcion(t("Abrir en el capítulo"), Iconos.libro) { nav.ir(Ruta.Editor(ev.escenaId)) } else null,
        Opcion(t("Eliminar evento"), Iconos.basura, peligro = true) { eliminarConDeshacer(a, ev) },
    )
    val eventos = pr.eventos.sortedBy { it.orden }.filter { filtro == null || filtro in it.entidades }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t("Cronología"), volver = { nav.atras() }, textoVolver = t("Mundo")) {
            BotonIcono(Iconos.mas, t("Nuevo evento")) { editando = Evento(Texto.nuevoId(), "", orden = -1.0) }
        }
        Segmentado(listOf(t("Lista"), t("Horizontal"), t("Vertical"), t("Calendario")), vista) { vista = it }
        FilaDeChips(Modifier.padding(vertical = 10.dp), 6.dp) {
            Chip(t("Todos"), elegido(filtro == null)) { filtro = null }
            pr.personajes().filter { c -> pr.eventos.any { c.id in it.entidades } }.forEach { c ->
                Chip(c.nombre, elegido(filtro == c.id)) { filtro = c.id }
            }
        }
        if (eventos.isEmpty()) Vacio("Sin eventos todavía. La Musa los arma al revisar escenas, o créalos tú con +.")
        when (vista) {
            0 -> ListaReordenable(eventos, { it.id }, { d, h -> a.repo.reordenarEventos(eventos.movido(d, h).map { it.id }) }) { ev, asa, _ ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Asa(asa)
                    ConMenu({ menuEvento(ev) }, Modifier.weight(1f)) { TarjetaEvento(pr, ev, Modifier.fillMaxWidth()) { editando = ev } }
                }
            }
            1 -> Row(Modifier.fillMaxWidth().filaCorrediza(rememberScrollState()).padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                eventos.forEachIndexed { i, ev ->
                    Column(Modifier.width(190.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(2.dp).background(if (i == 0) Color.Transparent else p.borde))
                            Box(Modifier.size(14.dp).clip(CircleShape).background(colorEvento(pr, ev, p)))
                            Box(Modifier.weight(1f).height(2.dp).background(if (i == eventos.lastIndex) Color.Transparent else p.borde))
                        }
                        TextoPropio(ev.momento.ifBlank { fechaVista(ev.fecha) }, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
                        ConMenu({ menuEvento(ev) }) { TarjetaEvento(pr, ev, Modifier.padding(6.dp).fillMaxWidth()) { editando = ev } }
                    }
                }
            }
            2 -> eventos.forEachIndexed { i, ev ->
                Row(Modifier.fillMaxWidth().then(if (ES_PC) Modifier.height(IntrinsicSize.Min) else Modifier).heightIn(min = 80.dp)) {
                    Column(Modifier.width(if (ES_PC) 124.dp else 76.dp).padding(top = 12.dp, end = 8.dp), horizontalAlignment = Alignment.End) {
                        TextoPropio(ev.momento.ifBlank { fechaVista(ev.fecha) }, style = Tipo.diminuto, color = p.tenue, textAlign = TextAlign.End)
                    }
                    Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.padding(top = 12.dp).size(12.dp).clip(CircleShape).background(colorEvento(pr, ev, p)))
                        if (i < eventos.lastIndex) Box(Modifier.width(2.dp).then(if (ES_PC) Modifier.weight(1f) else Modifier.height(70.dp)).background(p.borde))
                    }
                    ConMenu({ menuEvento(ev) }, Modifier.weight(1f)) { TarjetaEvento(pr, ev, Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp)) { editando = ev } }
                }
            }
            else -> Calendario(pr, eventos) { editando = it }
        }
    }

    editando?.let { ev ->
        var titulo by remember(ev.id) { mutableStateOf(ev.titulo) }
        var momento by remember(ev.id) { mutableStateOf(ev.momento) }
        var fecha by remember(ev.id) { mutableStateOf(if (ES_PC) fechaVista(ev.fecha) else ev.fecha) }
        var desc by remember(ev.id) { mutableStateOf(ev.descripcion) }
        var quienes by remember(ev.id) { mutableStateOf(ev.entidades) }
        var calendario by remember(ev.id) { mutableStateOf(false) }
        // Lo que no se entiende como fecha no se guarda en silencio: en Calendario no saldría.
        val dia = leerFecha(fecha)
        val fechaMala = ES_PC && fecha.isNotBlank() && dia == null
        fun guardar() {
            if (titulo.isBlank() || fechaMala) return
            a.repo.guardarEvento(ev.copy(titulo = titulo.trim(), momento = momento.trim(), fecha = dia?.toString() ?: fecha.trim(), descripcion = desc.trim(), entidades = quienes))
            editando = null
        }
        AlertDialog(
            onDismissRequest = { editando = null },
            containerColor = p.solido, shape = RoundedCornerShape(28.dp),
            title = { Text(if (ev.titulo.isBlank()) "Nuevo evento" else "Evento", style = Tipo.subtitulo, color = p.texto) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Campo(titulo, { titulo = it }, t("Qué pasa"), Modifier.fillMaxWidth(), alEntrar = ES_PC, alEnter = ::guardar, rotulo = true)
                    Campo(momento, { momento = it }, t("Cuándo, en tu mundo (Año 3 de la Ruptura…)"), Modifier.fillMaxWidth(), alEnter = ::guardar, rotulo = true)
                    if (ES_PC) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Campo(fecha, { fecha = it }, t("Fecha para el calendario: 27/12/2026 (opcional)"), Modifier.weight(1f), alEnter = ::guardar, rotulo = true)
                            BotonIcono(Iconos.calendario, t("Escoger en el calendario")) { calendario = true }
                        }
                        if (fechaMala) Text("No entiendo esa fecha. Escríbela como 27/12/2026.", style = Tipo.pequeno, color = p.rojo)
                        else if (dia != null) Text(diaLargo(dia), style = Tipo.pequeno, color = p.tenue, traducir = false)
                    } else Campo(fecha, { fecha = it }, t("Fecha para el calendario (AAAA-MM-DD, opcional)"), Modifier.fillMaxWidth(), rotulo = true)
                    Campo(desc, { desc = it }, t("Detalles"), Modifier.fillMaxWidth(), unaLinea = false, rotulo = true)
                    Etiqueta(t("Quiénes"))
                    FilaDeChips(espacio = 6.dp) {
                        pr.personajes().forEach { c -> Chip(c.nombre, elegido(c.id in quienes)) { quienes = if (c.id in quienes) quienes - c.id else quienes + c.id } }
                    }
                    if (ev.escenaId.isNotBlank()) Text(if (ES_PC) "${t("Abrir")}: ${nombreEscena(pr, ev.escenaId)}" else "${t("Escena")} ${pr.codigo(ev.escenaId)}", style = Tipo.pequeno, color = p.acento, traducir = false, modifier = Modifier.clickable { editando = null; nav.ir(Ruta.Editor(ev.escenaId)) })
                    if (pr.eventos.any { it.id == ev.id }) Text("Eliminar evento", style = Tipo.pequeno, color = p.rojo, modifier = Modifier.clickable { eliminarConDeshacer(a, ev); editando = null })
                    if (ES_PC && titulo.isBlank() && (momento.isNotBlank() || desc.isNotBlank() || fecha.isNotBlank())) Text("Falta escribir qué pasa.", style = Tipo.pequeno, color = p.rojo)
                }
            },
            confirmButton = {
                val listo = titulo.isNotBlank() && !fechaMala
                TextButton(onClick = ::guardar, enabled = listo) { Text("Guardar", color = if (listo) p.acento else p.tenue.copy(alpha = 0.6f)) }
            },
            dismissButton = { TextButton(onClick = { editando = null }) { Text("Cancelar", color = p.tenue) } },
        )
        if (calendario) DialogoFecha(t("Fecha en el calendario"), dia ?: LocalDate.now(), null, { calendario = false }) { fecha = fechaVista(it.toString()); calendario = false }
    }
}

private val DIA_VISTO = java.time.format.DateTimeFormatter.ofPattern("d/M/uuuu")

/** 27/12/2026, 27-12-2026 o 2026-12-27. Null si no es una fecha. */
internal fun leerFecha(s: String): LocalDate? {
    val x = s.trim()
    runCatching { LocalDate.parse(x) }.getOrNull()?.let { return it }
    val n = Regex("(\\d{1,4})[/.\\- ](\\d{1,2})[/.\\- ](\\d{1,4})").matchEntire(x)?.groupValues?.drop(1) ?: return null
    val (d, m, y) = if (n[0].length > 2) n.reversed() else n
    return runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull()
}

/** Se guarda como AAAA-MM-DD; en el PC se lee como se escribe. */
private fun fechaVista(s: String): String = if (!ES_PC) s else leerFecha(s)?.format(DIA_VISTO) ?: s

private fun diaLargo(d: LocalDate): String = d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM uuuu", java.util.Locale.forLanguageTag(com.saerling.codice.util.Idioma.codigo)))

private fun eliminarConDeshacer(a: com.saerling.codice.CodiceApp, ev: Evento) {
    a.repo.eliminarEvento(ev.id)
    if (ES_PC) avisarConBoton(a, t("Evento eliminado")) { a.repo.actual.papelera.lastOrNull { it.tipo == "evento" && it.datos["id"] == ev.id }?.let { a.repo.restaurar(it.id) } }
}

private fun colorEvento(pr: Proyecto, ev: Evento, p: Paleta) = ev.entidades.firstOrNull()?.let { colorDe(pr.entidad(it), p) } ?: if (ev.deMusa) p.acento else p.acento3

@Composable
private fun TarjetaEvento(pr: Proyecto, ev: Evento, modifier: Modifier, alPulsar: () -> Unit) {
    val p = nord
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(p.tarjeta).clickable(onClick = alPulsar).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (ev.deMusa) { Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)) }
            TextoPropio(ev.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f, fill = false))
        }
        val info = listOf(ev.momento, fechaVista(ev.fecha), ev.escenaId.takeIf { it.isNotBlank() }?.let { nombreEscena(pr, it) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        if (info.isNotBlank()) TextoPropio(info, style = Tipo.diminuto, color = p.tenue)
        if (ev.descripcion.isNotBlank()) TextoPropio(ev.descripcion, style = Tipo.pequeno, color = p.texto2, maxLines = 3)
        if (ev.entidades.isNotEmpty()) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ev.entidades.mapNotNull { pr.entidad(it) }.take(4).forEach { c -> Box(Modifier.size(8.dp).clip(CircleShape).background(colorDe(c, p))) }
        }
    }
}

@Composable
private fun Calendario(pr: Proyecto, eventos: List<Evento>, abrir: (Evento) -> Unit) {
    val p = nord
    val conFecha = eventos.mapNotNull { ev -> leerFecha(ev.fecha)?.let { it to ev } }
    var mes by remember { mutableStateOf(conFecha.firstOrNull()?.first?.let { YearMonth.from(it) } ?: YearMonth.now()) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Iconos.atras, null, tint = p.texto, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { mes = mes.minusMonths(1) }.padding(7.dp))
        Text("${mes.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag(com.saerling.codice.util.Idioma.codigo))} ${mes.year}", style = Tipo.subtitulo, color = p.texto, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), traducir = false)
        Icon(Iconos.derecha, null, tint = p.texto, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { mes = mes.plusMonths(1) }.padding(7.dp))
    }
    if (ES_PC) Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        java.time.DayOfWeek.entries.forEach { d -> Text(d.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.forLanguageTag(com.saerling.codice.util.Idioma.codigo)).removeSuffix("."), style = Tipo.diminuto, color = p.tenue, textAlign = TextAlign.Center, traducir = false, modifier = Modifier.weight(1f)) }
    }
    val primero = mes.atDay(1)
    val vacios = primero.dayOfWeek.value - 1
    val dias = (1..mes.lengthOfMonth()).toList()
    (List<Int?>(vacios) { null } + dias).chunked(7).forEach { semana ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            semana.forEach { d ->
                val delDia = d?.let { n -> conFecha.filter { it.first == mes.atDay(n) }.map { it.second } }.orEmpty()
                Column(Modifier.weight(1f).height(if (ES_PC) 88.dp else 64.dp).padding(vertical = 2.dp).clip(RoundedCornerShape(if (ES_PC) 12.dp else 8.dp)).background(if (d != null) p.tarjeta else Color.Transparent).padding(if (ES_PC) 5.dp else 3.dp)) {
                    if (d != null) Text("$d", style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = if (ES_PC) Modifier.padding(start = 4.dp) else Modifier)
                    delDia.take(2).forEach { ev ->
                        TextoPropio(ev.titulo, style = Tipo.diminuto, color = p.texto, maxLines = 1, modifier = Modifier.then(if (ES_PC) Modifier.fillMaxWidth().padding(bottom = 2.dp) else Modifier).clip(RoundedCornerShape(if (ES_PC) 7.dp else 4.dp)).background(colorEvento(pr, ev, p).copy(alpha = 0.22f)).clickable { abrir(ev) }.padding(horizontal = if (ES_PC) 6.dp else 2.dp))
                    }
                    if (delDia.size > 2) Text("+${delDia.size - 2}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                }
            }
            repeat(7 - semana.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val sinFecha = eventos.size - conFecha.size
    if (sinFecha > 0) Text("$sinFecha ${t(if (ES_PC) "eventos sin fecha: ponles una para verlos aquí." else "eventos sin fecha: ponles una (AAAA-MM-DD) para verlos aquí.")}", style = Tipo.pequeno, color = p.tenue, traducir = false, modifier = Modifier.padding(top = 8.dp))
}

/** Una fila más ancha que la pantalla. En el PC la corren la rueda y el arrastre del ratón, y el borde se desvanece donde hay más. */
@Composable
internal fun Modifier.filaCorrediza(estado: ScrollState): Modifier {
    if (!ES_PC) return horizontalScroll(estado)
    val alcance = rememberCoroutineScope()
    var meta by remember { mutableFloatStateOf(0f) }
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val g = 36.dp.toPx()
            val izq = (estado.value / g).coerceIn(0f, 1f)
            val der = ((estado.maxValue - estado.value) / g).coerceIn(0f, 1f)
            if (izq > 0f) drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 1f - izq), Color.Black), 0f, g), size = Size(g, size.height), blendMode = BlendMode.DstIn)
            if (der > 0f) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - der)), size.width - g, size.width), topLeft = Offset(size.width - g, 0f), size = Size(g, size.height), blendMode = BlendMode.DstIn)
        }
        .pointerInput(estado) {
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull() ?: continue
                    val dy = c.scrollDelta.y
                    // En la punta, la rueda vuelve a bajar la página.
                    if (ev.type != PointerEventType.Scroll || dy == 0f || (if (dy > 0) !estado.canScrollForward else !estado.canScrollBackward)) continue
                    val base = if (estado.isScrollInProgress) meta else estado.value.toFloat()
                    meta = (base + dy * 90.dp.toPx()).coerceIn(0f, estado.maxValue.toFloat())
                    c.consume()
                    alcance.launch { estado.animateScrollTo(meta.toInt(), spring(1f, 420f)) }
                }
            }
        }
        .draggable(
            rememberDraggableState { estado.dispatchRawDelta(-it) }, Orientation.Horizontal,
            onDragStopped = { v -> estado.animateScrollBy(-v * 0.12f, spring(1f, 220f)) },
        )
        .horizontalScroll(estado)
}
