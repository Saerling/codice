package com.saerling.codice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import com.saerling.codice.datos.PlanMeta
import com.saerling.codice.util.Idioma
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.saerling.codice.datos.Proyecto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado("Progreso", volver = { nav.atras() }, textoVolver = "Escritorio")

        Tarjeta(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hoyPal = pr.palabrasHoy()
                Anillo(hoyPal.toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1), 112.dp, 8.dp) {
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

        if (ES_PC) Tarjeta(Modifier.fillMaxWidth()) { AnoDeEscritura(pr, hoy) } else Tarjeta(Modifier.fillMaxWidth()) {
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
                        Chip("$m", elegido(m == minutos)) { minutos = m }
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
            val plan = remember(pr.ajustes, pr.capitulos, pr.palabrasPorDia) { PlanMeta.de(pr) }
            var elegirFecha by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Fecha límite", style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
                if (plan != null) { BotonIcono(Iconos.cerrar, t("Quitar la fecha")) { a.repo.ajustes { it.copy(fechaLimite = "") } }; Spacer(Modifier.width(4.dp)) }
                Chip(if (plan == null) t("Ponerla") else fechaLarga(LocalDate.parse(pr.ajustes.fechaLimite)), if (plan == null) TonoChip.ACENTO else TonoChip.NEUTRO, Iconos.calendario, traducir = false) { elegirFecha = true }
            }
            if (elegirFecha) DialogoFecha(t("¿Para cuándo quieres terminar?"), runCatching { LocalDate.parse(pr.ajustes.fechaLimite) }.getOrNull() ?: hoy.plusMonths(3), hoy, { elegirFecha = false }) { d -> a.repo.ajustes { it.copy(fechaLimite = d.toString()) }; elegirFecha = false }
            val faltan = (pr.ajustes.metaProyecto - pr.palabrasTotales).coerceAtLeast(0)
            if (plan == null) Text(
                "Faltan ${miles(faltan)} palabras: a tu meta diaria, unos ${(faltan + pr.ajustes.metaDiaria - 1) / pr.ajustes.metaDiaria.coerceAtLeast(1)} días.",
                style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp),
            ) else {
                Text("Los días que descansas", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                // A partes iguales: los siete caben en cualquier teléfono.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..7).forEach { d ->
                        val si = d in pr.ajustes.descanso
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (si) p.lleno else p.control).clickable { a.repo.ajustes { x -> x.copy(descanso = if (d in x.descanso) x.descanso - d else (x.descanso + d).takeIf { it.size < 7 } ?: x.descanso) } },
                            contentAlignment = Alignment.Center,
                        ) { Text(inicialDia(d), style = Tipo.pequeno, color = if (si) p.sobreLleno else p.texto, traducir = false, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (plan.faltan == 0) Text("Ya llegaste a la meta del libro.", style = Tipo.fuerte, color = p.verde)
                else if (plan.dias == 0 && !hoy.isAfter(LocalDate.parse(pr.ajustes.fechaLimite))) Text("Hasta esa fecha solo quedan días de descanso. Faltan ${miles(plan.faltan)} palabras.", style = Tipo.cuerpo, color = p.texto)
                else if (plan.dias == 0) Text("La fecha ya pasó. Faltan ${miles(plan.faltan)} palabras: elige otra fecha o baja la meta.", style = Tipo.cuerpo, color = p.texto)
                else {
                    Text("${miles(plan.porDia)} palabras al día", style = Tipo.subtitulo, color = p.texto)
                    Text(if (plan.dias == 1) "para escribir ${miles(plan.faltan)} en un día" else "para escribir ${miles(plan.faltan)} en ${plan.dias} días de escritura", style = Tipo.pequeno, color = p.tenue)
                    plan.fin?.let { f ->
                        val sobra = java.time.temporal.ChronoUnit.DAYS.between(f, LocalDate.parse(pr.ajustes.fechaLimite)).toInt()
                        Text(
                            "A tu ritmo de ahora (${miles(plan.ritmo)} al día) terminas el ${fechaLarga(f)}" + if (sobra == 1) ", un día antes." else if (sobra == -1) ", un día después." else if (sobra > 0) ", $sobra días antes." else if (sobra == 0) ", justo a tiempo." else ", ${-sobra} días después.",
                            style = Tipo.pequeno, color = if (sobra >= 0) p.verde else p.naranja, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (plan.porDia != pr.ajustes.metaDiaria && plan.porDia >= 50) Boton("Usarla como meta diaria", Modifier.padding(top = 8.dp), pequeno = true) { a.repo.ajustes { it.copy(metaDiaria = plan.porDia) } }
                }
            }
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
    var aMedida by remember { mutableStateOf(false) }
    if (aMedida) RetoAMedida({ aMedida = false }) { a.repo.guardarReto(it); aMedida = false }
    Tarjeta(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Etiqueta(t("Retos"), Modifier.weight(1f))
            Anadir(t("Reto"), Modifier) { nuevo = true }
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
                if (r.activo() && hechas < r.meta) Text("${miles(r.porDia(hechas, pr.palabrasHoy()))} ${t("palabras al día para lograrlo")}", style = Tipo.pequeno, color = p.texto2, traducir = false, modifier = Modifier.padding(top = 3.dp))
                Text(rangoFechas(r.inicio, r.fin) + if (r.activo()) "" else " · " + t("terminado"), style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = Modifier.padding(top = 3.dp))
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
        DialogoElegir(t("Elige un reto"), opciones, { it.first.first }, { nuevo = false }, extra = {
            Boton("Uno a tu medida", Modifier.fillMaxWidth().padding(bottom = 6.dp), principal = true, icono = Iconos.mas) { nuevo = false; aMedida = true }
        }) { (d, fechas) ->
            a.repo.guardarReto(com.saerling.codice.datos.Reto(com.saerling.codice.util.Texto.nuevoId(), d.first, fechas.first.toString(), fechas.second.toString(), d.second, d.third))
            nuevo = false
        }
    }
}

/** Un reto con tu nombre, tus palabras y tus fechas. */
@Composable
private fun RetoAMedida(alCerrar: () -> Unit, alGuardar: (com.saerling.codice.datos.Reto) -> Unit) {
    val p = nord
    val hoy = remember { LocalDate.now() }
    var nombre by remember { mutableStateOf("") }
    var palabras by remember { mutableStateOf("") }
    var inicio by remember { mutableStateOf(hoy) }
    var fin by remember { mutableStateOf(hoy.plusDays(29)) }
    var palabraDia by remember { mutableStateOf(false) }
    var fecha by remember { mutableStateOf("") }
    val meta = palabras.filter { it.isDigit() }.take(7).toIntOrNull() ?: 0
    val dias = (java.time.temporal.ChronoUnit.DAYS.between(inicio, fin) + 1).toInt()
    if (fecha == "inicio") { DialogoFecha(t("Empieza"), inicio, null, { fecha = "" }) { inicio = it; if (fin.isBefore(it)) fin = it; fecha = "" }; return }
    if (fecha == "fin") { DialogoFecha(t("Termina"), fin, inicio, { fecha = "" }) { fin = it; fecha = "" }; return }
    AlertDialog(
        onDismissRequest = alCerrar, containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text("Un reto a tu medida", style = Tipo.subtitulo, color = p.texto) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(nombre, { nombre = it }, t("Cómo se llama"), Modifier.fillMaxWidth())
                Campo(palabras, { palabras = it.filter { c -> c.isDigit() }.take(7) }, t("Cuántas palabras"), Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("${t("Del")} ${fechaLarga(inicio)}", icono = Iconos.calendario, traducir = false) { fecha = "inicio" }
                    Chip("${t("al")} ${fechaLarga(fin)}", traducir = false) { fecha = "fin" }
                }
                FilaInterruptor("Con palabra del día", "Una palabra al azar para arrancar", Iconos.chispa, palabraDia) { palabraDia = it }
                if (meta > 0) Text(if (dias == 1) "${miles(meta)} palabras en un día." else "$dias días, ${miles((meta + dias - 1) / dias)} palabras al día.", style = Tipo.pequeno, color = p.tenue)
            }
        },
        confirmButton = {
            TextButton(enabled = meta > 0, onClick = {
                alGuardar(com.saerling.codice.datos.Reto(com.saerling.codice.util.Texto.nuevoId(), nombre.trim().ifBlank { "${miles(meta)} ${t("palabras")}" }, inicio.toString(), fin.toString(), meta, palabraDia))
            }) { Text("Empezar", color = if (meta > 0) p.acento else p.tenue) }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar", color = p.tenue) } },
    )
}

private val idiomaFecha: java.util.Locale get() = java.util.Locale.forLanguageTag(Idioma.codigo)

/** «24 dic 2026», en el idioma de la app. */
internal fun fechaLarga(d: LocalDate): String = d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", idiomaFecha)).replace(".", "")

/** «1 dic → 31 dic 2026»; el año del comienzo solo si es otro. Una fecha mal guardada sale tal cual. */
internal fun rangoFechas(desde: String, hasta: String): String = runCatching {
    val a = LocalDate.parse(desde); val b = LocalDate.parse(hasta)
    "${if (a.year == b.year) a.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", idiomaFecha)).replace(".", "") else fechaLarga(a)} → ${fechaLarga(b)}"
}.getOrDefault("$desde → $hasta")
private fun inicialDia(d: Int): String = java.time.DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.SHORT, idiomaFecha).take(if (Idioma.codigo == "pt") 3 else 2).replaceFirstChar { it.uppercaseChar() }

/** Elegir un día en un mes, sin salir de la app ni de sus colores. */
@Composable
fun DialogoFecha(titulo: String, inicial: LocalDate, desde: LocalDate?, alCerrar: () -> Unit, alElegir: (LocalDate) -> Unit) {
    val p = nord
    var mes by remember { mutableStateOf(java.time.YearMonth.from(inicial)) }
    AlertDialog(
        onDismissRequest = alCerrar, containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text(titulo, style = Tipo.subtitulo, color = p.texto) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tecla(Iconos.atras, t("Mes anterior"), desde == null || mes.isAfter(java.time.YearMonth.from(desde))) { mes = mes.minusMonths(1) }
                    Text(mes.format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy", idiomaFecha)), style = Tipo.fuerte, color = p.texto, traducir = false, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Tecla(Iconos.derecha, t("Mes siguiente"), true) { mes = mes.plusMonths(1) }
                }
                Row { (1..7).forEach { Text(inicialDia(it), style = Tipo.diminuto, color = p.tenue, traducir = false, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
                val huecos = mes.atDay(1).dayOfWeek.value - 1
                for (fila in 0 until 6) {
                    if (fila * 7 - huecos >= mes.lengthOfMonth()) break
                    Row {
                        for (col in 1..7) {
                            val n = fila * 7 + col - huecos
                            val d = if (n in 1..mes.lengthOfMonth()) mes.atDay(n) else null
                            val vale = d != null && (desde == null || !d.isBefore(desde))
                            Box(
                                Modifier.weight(1f).height(40.dp).clip(CircleShape).then(if (d == inicial) Modifier.background(p.lleno) else Modifier).clickable(enabled = vale) { d?.let(alElegir) },
                                contentAlignment = Alignment.Center,
                            ) { if (d != null) Text("$n", style = Tipo.cuerpo, color = if (d == inicial) p.sobreLleno else if (vale) p.texto else p.tenue.copy(alpha = 0.4f), traducir = false) }
                        }
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar", color = p.tenue) } },
    )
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
        if (ES_PC) { NumeroAjustable(valor, paso, alCambiar); return@Row }
        Chip("−") { alCambiar(valor - paso) }
        Text(miles(valor), style = Tipo.fuerte, color = p.texto, modifier = Modifier.padding(horizontal = 10.dp))
        Chip("+") { alCambiar(valor + paso) }
    }
}

/** − número +: los botones no se mueven, apretados siguen contando y el número se puede escribir. */
@Composable
private fun NumeroAjustable(valor: Int, paso: Int, alCambiar: (Int) -> Unit) {
    val p = nord
    var texto by remember { mutableStateOf<TextFieldValue?>(null) }
    val foco = remember { FocusRequester() }
    fun soltar() { val n = texto?.text?.toIntOrNull(); texto = null; if (n != null && n != valor) alCambiar(n) }
    fun mover(d: Int) { val n = texto?.text?.toIntOrNull() ?: valor; texto = null; alCambiar(n + d) }
    @Composable fun Paso(letra: String, d: Int) = Box(Modifier.size(40.dp, 32.dp).clip(CircleShape).background(p.control).mientrasAprieta { mover(d) }, contentAlignment = Alignment.Center) {
        Text(letra, style = Tipo.fuerte, color = p.texto, traducir = false)
    }
    Paso("−", -paso)
    Box(Modifier.padding(horizontal = 6.dp).size(96.dp, 32.dp).clip(RoundedCornerShape(12.dp)).background(if (texto != null) p.control else Color.Transparent), contentAlignment = Alignment.Center) {
        val t = texto
        if (t == null) AnimatedContent(
            valor, label = "numero",
            transitionSpec = { val d = if (targetState > initialState) 1 else -1; (slideInVertically(spring(0.8f, 500f)) { it * d } + fadeIn(tween(120))) togetherWith (slideOutVertically(tween(140)) { -it * d } + fadeOut(tween(90))) },
        ) { n ->
            Box(Modifier.size(96.dp, 32.dp).pointerHoverIcon(PointerIcon.Text).clickable(onClickLabel = t("Escribir el número")) { texto = TextFieldValue("$valor", TextRange(0, "$valor".length)) }, contentAlignment = Alignment.Center) {
                Text(miles(n), style = Tipo.fuerte, color = p.texto, traducir = false)
            }
        } else {
            var tuvo by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
            BasicTextField(
                t, { v -> texto = v.copy(text = v.text.filter { it.isDigit() }.take(8)) }, singleLine = true, cursorBrush = SolidColor(p.acento),
                textStyle = Tipo.fuerte.copy(color = p.texto, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().focusRequester(foco).onFocusChanged { if (it.isFocused) tuvo = true else if (tuvo) soltar() }.onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                        Key.Enter, Key.NumPadEnter -> { soltar(); true }
                        Key.Escape -> { texto = null; true }
                        Key.DirectionUp -> { mover(paso); true }
                        Key.DirectionDown -> { mover(-paso); true }
                        else -> false
                    }
                },
            )
        }
    }
    Paso("+", paso)
}

/** Hace [accion] al apretar y la repite, cada vez más rápido, mientras no se suelte. */
@Composable
private fun Modifier.mientrasAprieta(accion: () -> Unit): Modifier {
    val hacer by rememberUpdatedState(accion)
    val alcance = rememberCoroutineScope()
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown().consume()
            val repetir = alcance.launch { hacer(); delay(400); var ms = 110L; while (true) { hacer(); delay(ms); ms = (ms * 9 / 10).coerceAtLeast(35) } }
            waitForUpOrCancellation()
            repetir.cancel()
        }
    }.pointerHoverIcon(PointerIcon.Hand)
}

/** Un año de escritura, un cuadrito por día: con los meses arriba, y al pasar el ratón dice el día y las palabras. */
@Composable
private fun AnoDeEscritura(pr: Proyecto, hoy: LocalDate) {
    val p = nord
    val semanas = 53
    val lunes = hoy.minusDays((hoy.dayOfWeek.value - 1).toLong()).minusWeeks(semanas - 1L)
    val meta = pr.ajustes.metaDiaria.coerceAtLeast(1)
    fun nivel(n: Int) = if (n <= 0) 0 else if (n < meta / 3) 1 else if (n < meta * 2 / 3) 2 else if (n < meta) 3 else 4
    fun color(n: Int) = when (n) { 0 -> p.control; 1 -> p.acento.copy(alpha = 0.3f); 2 -> p.acento.copy(alpha = 0.55f); 3 -> p.acento.copy(alpha = 0.8f); else -> p.acento }
    val niveles = remember(pr.palabrasPorDia, meta, hoy) { (0 until semanas * 7).map { i -> lunes.plusDays(i.toLong()).let { d -> if (d.isAfter(hoy)) -1 else nivel(pr.palabrasPorDia[d.toString()] ?: 0) } } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Etiqueta("El último año", Modifier.weight(1f))
        Text("Menos", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(end = 4.dp))
        (0..4).forEach { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.5.dp)).background(color(it))) }
        Text("Más", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(start = 4.dp))
    }
    Spacer(Modifier.height(10.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 3.dp
        val lado = (maxWidth - gap * (semanas - 1)) / semanas
        val paso = lado + gap
        var dia by remember { mutableStateOf<Int?>(null) }
        Column {
            Box(Modifier.fillMaxWidth().height(20.dp)) {
                (0 until semanas).forEach { s ->
                    val d = lunes.plusWeeks(s.toLong())
                    // El mes se escribe en su primera semana, si le cabe el nombre.
                    if (d.dayOfMonth <= 7 && s < semanas - 2) Text(d.format(java.time.format.DateTimeFormatter.ofPattern("MMM", idiomaFecha)).replace(".", ""), style = Tipo.diminuto, color = p.tenue, traducir = false, maxLines = 1, modifier = Modifier.offset(x = paso * s))
                }
            }
            Canvas(
                Modifier.fillMaxWidth().height(paso * 7 - gap).pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            val o = e.changes.first().position
                            val i = (o.x / paso.toPx()).toInt() * 7 + (o.y / paso.toPx()).toInt().coerceIn(0, 6)
                            dia = if (e.type == PointerEventType.Exit) null else i.takeIf { it in 0 until semanas * 7 && !lunes.plusDays(it.toLong()).isAfter(hoy) }
                        }
                    }
                },
            ) {
                val l = lado.toPx(); val g = paso.toPx(); val r = CornerRadius(3.5.dp.toPx())
                niveles.forEachIndexed { i, n -> if (n >= 0) drawRoundRect(color(n), Offset((i / 7) * g, (i % 7) * g), Size(l, l), r) }
                dia?.let { i -> drawRoundRect(p.texto, Offset((i / 7) * g, (i % 7) * g), Size(l, l), r, style = Stroke(1.5.dp.toPx())) }
            }
        }
        dia?.let { i ->
            val d = lunes.plusDays(i.toLong())
            val n = pr.palabrasPorDia[d.toString()] ?: 0
            val dicho = d.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", idiomaFecha)).replace(".", "") + " · " + (if (n == 0) t("sin escribir") else if (n == 1) "1 ${t("palabra")}" else "${miles(n)} ${t("palabras")}")
            // Encima del cuadrito y sin salirse por los lados. No atrapa el ratón.
            Box(Modifier.layout { m, c ->
                val x = m.measure(c.copy(minWidth = 0, minHeight = 0))
                layout(0, 0) { x.place((paso.toPx() * (i / 7) + lado.toPx() / 2 - x.width / 2).toInt().coerceIn(0, (c.maxWidth - x.width).coerceAtLeast(0)), (20.dp.toPx() + paso.toPx() * (i % 7) - x.height - 6.dp.toPx()).toInt()) }
            }.clip(RoundedCornerShape(10.dp)).background(p.lleno).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text(dicho, style = Tipo.diminuto, color = p.sobreLleno, traducir = false, maxLines = 1)
            }
        }
    }
}
