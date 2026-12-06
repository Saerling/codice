package com.saerling.codice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun PantallaProgreso(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val hoy = LocalDate.now()
    val sprint by a.sprint.collectAsState()
    val resultado by a.resultadoSprint.collectAsState()
    var minutos by remember { mutableIntStateOf(25) }
    var fijar by remember { mutableStateOf(true) }
    val corriendo = sprint != null
    val restante = sprint?.restante ?: 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado("Progreso", volver = { nav.atras() }, textoVolver = "Escritorio")

        Tarjeta(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hoyPal = pr.palabrasHoy()
                Anillo(hoyPal.toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1), 92.dp, 8.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$hoyPal", style = Tipo.subtitulo.copy(fontSize = Tipo.titulo.fontSize * 0.7f), color = p.texto)
                        Text("de ${pr.ajustes.metaDiaria} hoy", style = Tipo.diminuto, color = p.tenue)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dato("Racha", "${pr.racha()} días")
                    Dato("Mejor racha", "${pr.mejorRacha()} días")
                    Dato("Esta semana", miles((0..6).sumOf { pr.palabrasPorDia[hoy.minusDays(it.toLong()).toString()] ?: 0 }))
                }
            }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Row {
                Etiqueta("Últimas 15 semanas", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            val niveles = remember(pr.palabrasPorDia) {
                val inicio = hoy.minusDays((hoy.dayOfWeek.value - 1).toLong()).minusWeeks(14)
                (0 until 105).map { i ->
                    val d = inicio.plusDays(i.toLong())
                    if (d.isAfter(hoy)) -1 else {
                        val n = pr.palabrasPorDia[d.toString()] ?: 0
                        when {
                            n == 0 -> 0
                            n < pr.ajustes.metaDiaria / 3 -> 1
                            n < pr.ajustes.metaDiaria * 2 / 3 -> 2
                            n < pr.ajustes.metaDiaria -> 3
                            else -> 4
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxWidth().height(116.dp)) {
                val gap = 3.5.dp.toPx()
                val lado = minOf((size.width - gap * 14) / 15, (size.height - gap * 6) / 7)
                niveles.forEachIndexed { i, nivel ->
                    if (nivel < 0) return@forEachIndexed
                    val col = i / 7
                    val fila = i % 7
                    val color = when (nivel) {
                        0 -> p.control
                        1 -> p.acento.copy(alpha = 0.3f)
                        2 -> p.acento.copy(alpha = 0.55f)
                        3 -> p.acento.copy(alpha = 0.8f)
                        else -> p.acento
                    }
                    drawRoundRect(color, Offset(col * (lado + gap), fila * (lado + gap)), Size(lado, lado), CornerRadius(3.5.dp.toPx()))
                }
            }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (corriendo) "%d:%02d".format(restante / 60, restante % 60) else "Sprint de $minutos min", style = Tipo.subtitulo, color = p.texto)
                    Text(if (corriendo) "Escribe sin parar" else "Toca los minutos para cambiarlos", style = Tipo.diminuto, color = p.tenue)
                }
                if (!corriendo) {
                    listOf(15, 25, 45).forEach { m ->
                        Chip("$m", if (m == minutos) TonoChip.ACENTO else TonoChip.NEUTRO) { minutos = m }
                        Spacer(Modifier.width(4.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Boton(if (corriendo) "Terminar" else "Empezar", Modifier.fillMaxWidth(), principal = !corriendo, icono = Iconos.reloj) {
                if (corriendo) {
                    a.terminarSprint()
                } else {
                    a.empezarSprint(minutos, fijar)
                    val id = a.repo.actual.ultimaEscenaId
                    if (id.isNotBlank()) nav.ir(Ruta.Editor(id))
                }
            }
            Separador()
            FilaInterruptor(
                "Bloquear distracciones", "Fija la pantalla en Códice durante el sprint (Android pide confirmarlo)",
                Iconos.candado, fijar,
            ) { fijar = it }
            resultado?.let { Text(it, style = Tipo.pequeno, color = p.verde, modifier = Modifier.padding(top = 6.dp)) }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("Metas", Modifier.padding(bottom = 6.dp))
            Ajustador("Meta diaria", pr.ajustes.metaDiaria, 50) { v -> a.repo.ajustes { it.copy(metaDiaria = v.coerceAtLeast(50)) } }
            Ajustador("Meta del libro", pr.ajustes.metaProyecto, 5000) { v -> a.repo.ajustes { it.copy(metaProyecto = v.coerceAtLeast(5000)) } }
            val faltan = (pr.ajustes.metaProyecto - pr.palabrasTotales).coerceAtLeast(0)
            Text(
                "Faltan ${miles(faltan)} palabras: a tu meta diaria, unos ${(faltan + pr.ajustes.metaDiaria - 1) / pr.ajustes.metaDiaria.coerceAtLeast(1)} días.",
                style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp),
            )
        }
        TarjetaRetos()
    }
}

/** Palabra del día (sin conexión) para quien quiera un empujón. */
fun palabraDelDia(ctx: android.content.Context, dia: java.time.LocalDate = java.time.LocalDate.now()): String {
    val l = runCatching { ctx.assets.open("palabras_dia.txt").bufferedReader().readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    return if (l.isEmpty()) "" else l[(dia.dayOfYear + dia.year) % l.size]
}

/** Retos con principio y fin: «20 000 palabras en diciembre», o 500 al día con una palabra de inspiración. */
@Composable
fun TarjetaRetos() {
    val a = app()
    val p = nord
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pr by a.repo.proyecto.collectAsState()
    var nuevo by remember { mutableStateOf(false) }
    Tarjeta(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Etiqueta(t("Retos"), Modifier.weight(1f))
            Text("+ " + t("Reto"), style = Tipo.pequeno, color = p.acento, traducir = false, modifier = Modifier.clickable { nuevo = true })
        }
        if (pr.retos.isEmpty()) Text("Ponte un reto con fecha de inicio y fin: el progreso se cuenta solo.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp))
        pr.retos.sortedByDescending { it.fin }.forEach { r ->
            val hechas = r.palabras(pr)
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextoPropio(r.nombre, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f))
                    Text("${miles(hechas)} / ${miles(r.meta)}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                    MenuPuntos(listOf(("!" + t("Quitar reto")) to { a.repo.eliminarReto(r.id) }))
                }
                Barra(hechas.toFloat() / r.meta.coerceAtLeast(1))
                Text("${r.inicio} → ${r.fin}" + if (r.activo()) "" else " · " + t("terminado"), style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = Modifier.padding(top = 3.dp))
                if (r.palabraDelDia && r.activo()) Text("${t("Palabra de hoy")}: «${palabraDelDia(ctx)}»", style = Tipo.pequeno, color = p.acento, traducir = false)
            }
        }
    }
    if (nuevo) {
        val hoy = java.time.LocalDate.now()
        val opciones = listOf(
            Triple(t("500 palabras al día este mes, con palabra del día"), 500 * hoy.lengthOfMonth(), true) to (hoy.withDayOfMonth(1) to hoy.withDayOfMonth(hoy.lengthOfMonth())),
            Triple(t("20 000 palabras en 30 días"), 20000, false) to (hoy to hoy.plusDays(29)),
            Triple(t("50 000 palabras en 30 días (estilo NaNoWriMo)"), 50000, false) to (hoy to hoy.plusDays(29)),
            Triple(t("10 000 palabras en una semana"), 10000, false) to (hoy to hoy.plusDays(6)),
            Triple(t("Terminar un capítulo por semana durante un mes"), 12000, false) to (hoy to hoy.plusDays(27)),
        )
        DialogoElegir(t("Elige un reto"), opciones, { it.first.first }, { nuevo = false }) { (d, fechas) ->
            a.repo.guardarReto(com.saerling.codice.datos.Reto(com.saerling.codice.util.Texto.nuevoId(), d.first, fechas.first.toString(), fechas.second.toString(), d.second, d.third))
            nuevo = false
        }
    }
}

@Composable
private fun Dato(nombre: String, valor: String) {
    val p = nord
    Row(Modifier.fillMaxWidth()) {
        Text(nombre, style = Tipo.pequeno, color = p.tenue, modifier = Modifier.weight(1f))
        Text(valor, style = Tipo.fuerte, color = p.texto)
    }
}

@Composable
fun Ajustador(nombre: String, valor: Int, paso: Int, alCambiar: (Int) -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nombre, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
        Chip("−") { alCambiar(valor - paso) }
        Text(miles(valor), style = Tipo.fuerte, color = p.texto, modifier = Modifier.padding(horizontal = 10.dp))
        Chip("+") { alCambiar(valor + paso) }
    }
}
