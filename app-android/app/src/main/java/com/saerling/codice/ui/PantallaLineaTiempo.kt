package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    var vista by remember { mutableStateOf(0) }
    var filtro by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<Evento?>(null) }
    val eventos = pr.eventos.sortedBy { it.orden }.filter { filtro == null || filtro in it.entidades }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp)) {
        Encabezado(t("Cronología"), volver = { nav.atras() }, textoVolver = t("Mundo")) {
            BotonIcono(Iconos.mas, t("Nuevo evento")) { editando = Evento(Texto.nuevoId(), "", orden = -1.0) }
        }
        Segmentado(listOf(t("Lista"), t("Horizontal"), t("Vertical"), t("Calendario")), vista) { vista = it }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(t("Todos"), if (filtro == null) TonoChip.ACENTO else TonoChip.NEUTRO) { filtro = null }
            pr.personajes().filter { c -> pr.eventos.any { c.id in it.entidades } }.forEach { c ->
                Chip(c.nombre, if (filtro == c.id) TonoChip.ACENTO else TonoChip.NEUTRO) { filtro = c.id }
            }
        }
        if (eventos.isEmpty()) Vacio("Sin eventos todavía. La Musa los arma al revisar escenas, o créalos tú con +.")
        when (vista) {
            0 -> ListaReordenable(eventos, { it.id }, { d, h -> a.repo.reordenarEventos(eventos.movido(d, h).map { it.id }) }) { ev, asa, _ ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Asa(asa)
                    TarjetaEvento(pr, ev, Modifier.weight(1f)) { editando = ev }
                }
            }
            1 -> Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                eventos.forEachIndexed { i, ev ->
                    Column(Modifier.width(190.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(85.dp).height(2.dp).background(if (i == 0) p.fondo else p.borde))
                            Box(Modifier.size(14.dp).clip(CircleShape).background(colorEvento(pr, ev, p)))
                            Box(Modifier.width(85.dp).height(2.dp).background(if (i == eventos.lastIndex) p.fondo else p.borde))
                        }
                        TextoPropio(ev.momento.ifBlank { ev.fecha }, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
                        TarjetaEvento(pr, ev, Modifier.padding(6.dp).fillMaxWidth()) { editando = ev }
                    }
                }
            }
            2 -> eventos.forEachIndexed { i, ev ->
                Row(Modifier.fillMaxWidth().heightIn(min = 80.dp)) {
                    Column(Modifier.width(76.dp).padding(top = 12.dp, end = 8.dp), horizontalAlignment = Alignment.End) {
                        TextoPropio(ev.momento.ifBlank { ev.fecha }, style = Tipo.diminuto, color = p.tenue, textAlign = TextAlign.End)
                    }
                    Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.padding(top = 12.dp).size(12.dp).clip(CircleShape).background(colorEvento(pr, ev, p)))
                        if (i < eventos.lastIndex) Box(Modifier.width(2.dp).height(70.dp).background(p.borde))
                    }
                    TarjetaEvento(pr, ev, Modifier.weight(1f).padding(start = 8.dp, bottom = 8.dp)) { editando = ev }
                }
            }
            else -> Calendario(pr, eventos) { editando = it }
        }
    }

    editando?.let { ev ->
        var titulo by remember(ev.id) { mutableStateOf(ev.titulo) }
        var momento by remember(ev.id) { mutableStateOf(ev.momento) }
        var fecha by remember(ev.id) { mutableStateOf(ev.fecha) }
        var desc by remember(ev.id) { mutableStateOf(ev.descripcion) }
        var quienes by remember(ev.id) { mutableStateOf(ev.entidades) }
        AlertDialog(
            onDismissRequest = { editando = null },
            containerColor = p.tarjeta,
            title = { Text(if (ev.titulo.isBlank()) "Nuevo evento" else "Evento", style = Tipo.subtitulo, color = p.texto) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Campo(titulo, { titulo = it }, t("Qué pasa"), Modifier.fillMaxWidth())
                    Campo(momento, { momento = it }, t("Cuándo, en tu mundo (Año 3 de la Ruptura…)"), Modifier.fillMaxWidth())
                    Campo(fecha, { fecha = it }, t("Fecha para el calendario (AAAA-MM-DD, opcional)"), Modifier.fillMaxWidth())
                    Campo(desc, { desc = it }, t("Detalles"), Modifier.fillMaxWidth(), unaLinea = false)
                    Etiqueta(t("Quiénes"))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pr.personajes().forEach { c -> Chip(c.nombre, if (c.id in quienes) TonoChip.ACENTO else TonoChip.NEUTRO) { quienes = if (c.id in quienes) quienes - c.id else quienes + c.id } }
                    }
                    if (ev.escenaId.isNotBlank()) Text("${t("Escena")} ${pr.codigo(ev.escenaId)}", style = Tipo.pequeno, color = p.acento, traducir = false, modifier = Modifier.clickable { editando = null; nav.ir(Ruta.Editor(ev.escenaId)) })
                    if (pr.eventos.any { it.id == ev.id }) Text("Eliminar evento", style = Tipo.pequeno, color = p.rojo, modifier = Modifier.clickable { a.repo.eliminarEvento(ev.id); editando = null })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (titulo.isNotBlank()) a.repo.guardarEvento(ev.copy(titulo = titulo.trim(), momento = momento.trim(), fecha = fecha.trim(), descripcion = desc.trim(), entidades = quienes))
                    editando = null
                }) { Text("Guardar", color = p.acento) }
            },
            dismissButton = { TextButton(onClick = { editando = null }) { Text("Cancelar", color = p.tenue) } },
        )
    }
}

private fun colorEvento(pr: Proyecto, ev: Evento, p: Paleta) = ev.entidades.firstOrNull()?.let { colorDe(pr.entidad(it), p) } ?: if (ev.deMusa) p.acento else p.acento3

@Composable
private fun TarjetaEvento(pr: Proyecto, ev: Evento, modifier: Modifier, alPulsar: () -> Unit) {
    val p = nord
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(p.tarjeta).border(1.dp, p.linea, RoundedCornerShape(13.dp)).clickable(onClick = alPulsar).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (ev.deMusa) { Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)) }
            TextoPropio(ev.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f, fill = false))
        }
        val info = listOf(ev.momento, ev.fecha, ev.escenaId.takeIf { it.isNotBlank() }?.let { pr.codigo(it) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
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
    val conFecha = eventos.mapNotNull { ev -> runCatching { LocalDate.parse(ev.fecha) }.getOrNull()?.let { it to ev } }
    var mes by remember { mutableStateOf(conFecha.firstOrNull()?.first?.let { YearMonth.from(it) } ?: YearMonth.now()) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Iconos.atras, null, tint = p.texto, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { mes = mes.minusMonths(1) }.padding(7.dp))
        Text("${mes.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag(com.saerling.codice.util.Idioma.codigo))} ${mes.year}", style = Tipo.subtitulo, color = p.texto, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), traducir = false)
        Icon(Iconos.derecha, null, tint = p.texto, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { mes = mes.plusMonths(1) }.padding(7.dp))
    }
    val primero = mes.atDay(1)
    val vacios = primero.dayOfWeek.value - 1
    val dias = (1..mes.lengthOfMonth()).toList()
    (List<Int?>(vacios) { null } + dias).chunked(7).forEach { semana ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            semana.forEach { d ->
                val delDia = d?.let { n -> conFecha.filter { it.first == mes.atDay(n) }.map { it.second } }.orEmpty()
                Column(Modifier.weight(1f).height(64.dp).padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp)).background(if (d != null) p.tarjeta else p.fondo).padding(3.dp)) {
                    if (d != null) Text("$d", style = Tipo.diminuto, color = p.tenue, traducir = false)
                    delDia.take(2).forEach { ev ->
                        TextoPropio(ev.titulo, style = Tipo.diminuto, color = p.texto, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(colorEvento(pr, ev, p).copy(alpha = 0.22f)).clickable { abrir(ev) }.padding(horizontal = 2.dp))
                    }
                    if (delDia.size > 2) Text("+${delDia.size - 2}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                }
            }
            repeat(7 - semana.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val sinFecha = eventos.size - conFecha.size
    if (sinFecha > 0) Text("$sinFecha ${t("eventos sin fecha: ponles una (AAAA-MM-DD) para verlos aquí.")}", style = Tipo.pequeno, color = p.tenue, traducir = false, modifier = Modifier.padding(top = 8.dp))
}
