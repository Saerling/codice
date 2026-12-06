package com.saerling.codice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.TipoAviso
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PantallaEscritorio(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val tarea by a.musa.tarea.collectAsState()
    val hoy = LocalDate.now()
    val fecha = hoy.format(DateTimeFormatter.ofPattern("EEEE · d MMM", Locale.forLanguageTag(com.saerling.codice.util.Idioma.codigo))).replaceFirstChar { it.uppercase() }
    val hora = java.time.LocalTime.now().hour
    val saludo = when (hora) { in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(fecha.uppercase(), style = Tipo.antetitulo, color = p.tenue)
                Text(saludo, style = Tipo.titulo, color = p.texto, modifier = Modifier.padding(top = 2.dp))
            }
            BotonIcono(Iconos.carpeta, t("Proyectos")) { nav.ir(Ruta.Biblioteca) }
            Spacer(Modifier.width(8.dp))
            BotonIcono(Iconos.ajustes, t("Ajustes")) { nav.ir(Ruta.Ajustes) }
        }

        // Proyecto actual
        Tarjeta(relleno = PaddingValues(12.dp), alPulsar = { nav.raiz(Ruta.Manuscrito) }) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                if (pr.portada.isNotBlank()) ImagenArchivo(a.repo.archivo(pr.portada), Modifier.width(76.dp).height(108.dp).clip(RoundedCornerShape(12.dp)), lado = 300)
                else Portada(pr.titulo, Modifier.width(76.dp).height(108.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text(pr.genero.ifBlank { "Novela" }, style = Tipo.diminuto, color = p.tenue)
                    TextoPropio(pr.titulo, style = Tipo.subtitulo, color = p.texto, modifier = Modifier.padding(vertical = 3.dp))
                    if (pr.historias.size > 1) TextoPropio((if (pr.historia?.au == true) "AU · " else "") + pr.historia?.titulo.orEmpty(), style = Tipo.diminuto, color = p.acento)
                    if (pr.ejemplo) Chip("proyecto de ejemplo")
                    Spacer(Modifier.weight(1f))
                    val frac = pr.palabrasTotales.toFloat() / pr.ajustes.metaProyecto.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        Text("${miles(pr.palabrasTotales)} / ${miles(pr.ajustes.metaProyecto)} palabras", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
                        Text("${(frac * 100).toInt()} %", style = Tipo.diminuto, color = p.texto)
                    }
                    Barra(frac)
                }
            }
        }

        // Pista adaptativa: cambia según cómo va el día.
        val hoyPalabras = pr.palabrasHoy()
        val meta = pr.ajustes.metaDiaria
        val pista = when {
            hoyPalabras == 0 && pr.racha() > 0 -> "Aún no escribes hoy: unas líneas bastan para no romper la racha de ${pr.racha()} días."
            hoyPalabras == 0 -> "Hoy es buen día para empezar una racha."
            hoyPalabras < meta -> "Te faltan ${meta - hoyPalabras} palabras para tu meta de hoy."
            else -> "Meta cumplida. Lo que escribas ahora es extra."
        }
        Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(8.dp))
            Text(pista, style = Tipo.pequeno, color = p.texto2)
        }
        pr.retos.firstOrNull { it.activo() && it.palabraDelDia }?.let {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Text("${t("Palabra de hoy")}: «${palabraDelDia(ctx)}»", style = Tipo.pequeno, color = p.acento, traducir = false, modifier = Modifier.padding(horizontal = 2.dp))
        }

        // Continuar
        val ultima = pr.escena(pr.ultimaEscenaId) ?: pr.escenasOrdenadas().firstOrNull()?.third
        if (ultima != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(p.acento)
                    .clickable { nav.ir(Ruta.Editor(ultima.id)) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.pluma, null, tint = p.sobreAcento, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Continuar", style = Tipo.fuerte, color = p.sobreAcento)
                    Text("${etiquetaEscena(pr.codigo(ultima.id))} — ${ultima.titulo}", style = Tipo.diminuto, color = p.sobreAcento.copy(alpha = 0.75f))
                }
                Icon(Iconos.derecha, null, tint = p.sobreAcento, modifier = Modifier.size(20.dp))
            }
        }

        // Meta de hoy y racha
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tarjeta(Modifier.fillMaxHeight(), alPulsar = { nav.ir(Ruta.Progreso) }) {
                val hoyPal = pr.palabrasHoy()
                Anillo(hoyPal.toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1), 74.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$hoyPal", style = Tipo.subtitulo, color = p.texto)
                        Text("de ${pr.ajustes.metaDiaria}", style = Tipo.diminuto.copy(fontSize = 9.5.sp), color = p.tenue)
                    }
                }
                Text("hoy", style = Tipo.diminuto, color = p.tenue, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            Tarjeta(Modifier.weight(1f).fillMaxHeight(), alPulsar = { nav.ir(Ruta.Progreso) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.llama, null, tint = p.naranja, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${pr.racha()} días", style = Tipo.subtitulo, color = p.texto)
                    Spacer(Modifier.width(6.dp))
                    Text("de racha", style = Tipo.diminuto, color = p.tenue)
                }
                Spacer(Modifier.height(8.dp))
                Semana(pr.palabrasPorDia, hoy)
                Spacer(Modifier.height(8.dp))
                val semana = (0..6).sumOf { pr.palabrasPorDia[hoy.minusDays(it.toLong()).toString()] ?: 0 }
                Text("${miles(semana)} palabras esta semana", style = Tipo.diminuto, color = p.tenue)
            }
        }

        if (!pr.ajustes.iaApagada) {
        // Lo que hizo la Musa
        val abiertos = pr.avisosAbiertos
        val continuidad = abiertos.count { it.tipo == TipoAviso.DUDA || it.tipo == TipoAviso.CONTRADICCION || it.tipo == TipoAviso.HUECO }
        val propuestas = pr.entidades.count { it.propuesta }
        val sinopsis = pr.escenasOrdenadas().count { it.third.sinopsisMusa }
        Tarjeta(relleno = PaddingValues(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Orbe(18.dp, pensando = tarea != null)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(if (tarea != null) "La Musa está trabajando" else "La Musa", style = Tipo.fuerte, color = p.texto)
                    Text(tarea ?: "Lee tus escenas cuando el celular está cargando", style = Tipo.pequeno, color = p.tenue)
                }
            }
            Spacer(Modifier.height(4.dp))
            FilaMusa(Iconos.alerta, p.amarillo, "$continuidad avisos de continuidad") { nav.raiz(Ruta.Manuscrito) }
            FilaMusa(Iconos.mas, p.acento, "$propuestas cosas nuevas para tu mundo") { nav.raiz(Ruta.Mundo) }
            FilaMusa(Iconos.lineas, p.verde, "$sinopsis sinopsis escritas por la Musa") { nav.raiz(Ruta.Manuscrito) }
        }
        }
    }
}

@Composable
private fun FilaMusa(icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, texto: String, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(icono, color, 26.dp)
        Spacer(Modifier.width(10.dp))
        Text(texto, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun Semana(dias: Map<String, Int>, hoy: LocalDate) {
    val p = nord
    val lunes = hoy.minusDays((hoy.dayOfWeek.value - 1).toLong())
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { i, letra ->
            val d = lunes.plusDays(i.toLong())
            val escrito = (dias[d.toString()] ?: 0) > 0
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
                    .background(if (escrito) p.acento.copy(alpha = 0.35f) else p.control)
                    .then(if (d == hoy) Modifier.border(1.5.dp, p.acento, RoundedCornerShape(7.dp)) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Text(letra, style = Tipo.diminuto.copy(fontSize = 9.5.sp), color = if (escrito) p.texto else p.tenue) }
        }
    }
}

/** Portada generada: círculo rúnico sobre degradado Polar Night. */
@Composable
fun Portada(titulo: String, modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4C566A), Color(0xFF2E3440)))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.41f)
            val r = size.width * 0.29f
            drawCircle(Color(0x8C88C0D0), r, c, style = Stroke(1.2.dp.toPx()))
            drawCircle(Color(0xFFB48EAD), r * 0.27f, c, style = Stroke(1.2.dp.toPx()))
            for (k in 0 until 8) {
                val ang = Math.toRadians(k * 45.0)
                val dx = Math.cos(ang).toFloat()
                val dy = Math.sin(ang).toFloat()
                drawLine(Color(0x8C88C0D0), Offset(c.x + dx * r * 1.12f, c.y + dy * r * 1.12f), Offset(c.x + dx * r * 1.4f, c.y + dy * r * 1.4f), 1.2.dp.toPx())
            }
        }
        Text(
            titulo.uppercase(), style = Tipo.etiqueta.copy(fontFamily = Literata), color = Color(0xFFECEFF4),
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp), maxLines = 2,
        )
    }
}

fun miles(n: Int): String = "%,d".format(Locale.forLanguageTag("es-CO"), n).replace(',', ' ').replace('.', ' ')

/** "E3.2" -> "Cap. 3 · Esc. 2" */
fun etiquetaEscena(codigo: String): String {
    val partes = codigo.removePrefix("E").split('.')
    return if (partes.size == 2) "Cap. ${partes[0]} · Esc. ${partes[1]}" else codigo
}
