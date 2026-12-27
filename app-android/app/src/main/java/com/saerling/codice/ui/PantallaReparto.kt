package com.saerling.codice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.estilo.Reparto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cómo se reparte la historia: quién habla más, quién sale en cada escena, desde qué ojos y quiénes coinciden. */
@Composable
fun PantallaReparto(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var hid by rememberSaveable { mutableStateOf(pr.historia?.id.orEmpty()) }
    val escenas = remember(pr.capitulos, pr.historias, hid) { pr.escenasDe(hid) }
    val r by produceState<Reparto.Resultado?>(null, escenas, pr.entidades) {
        value = withContext(Dispatchers.IO) {
            Reparto.calcular(escenas.map { (cod, _, e) -> Reparto.EscenaTexto(e.id, cod, a.repo.texto(e.id), povDe(pr, e)?.id.orEmpty(), e.dialogos) }, pr.personajes())
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado(t("Cómo se reparte"), volver = { nav.atras() }, textoVolver = t("Mundo"))
        if (pr.historias.size > 1) FilaDeChips(espacio = 6.dp) {
            pr.historias.forEach { h -> Chip(h.titulo, elegido(h.id == hid), traducir = false) { hid = h.id } }
        }
        val res = r
        if (res == null) { Text("Leyendo tus escenas…", style = Tipo.pequeno, color = p.tenue); return@Column }
        if (res.filas.isEmpty()) { Vacio("Cuando tus personajes tengan ficha y salgan en las escenas, aquí ves quién habla, quién mira y quiénes coinciden."); return@Column }

        if (res.dichas > 0) Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Quién habla"), Modifier.padding(bottom = 2.dp))
            Text("Palabras dichas en los diálogos. El narrador se lleva ${porciento(res.narradas, res.total)} del texto.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 8.dp))
            val hablan = res.filas.filter { it.dichas > 0 }.sortedByDescending { it.dichas }
            val tope = maxOf(hablan.maxOfOrNull { it.dichas } ?: 1, res.sinHablante)
            hablan.take(12).forEach { f -> BarraHabla(pr, f.id, f.dichas, tope, "${porciento(f.dichas, res.dichas)} · ${miles(f.veces)} ${if (f.veces == 1) t("vez") else t("veces")}") { nav.ir(Ruta.Ficha(f.id)) } }
            if (res.sinHablante > 0) BarraHabla(pr, "", res.sinHablante, tope, porciento(res.sinHablante, res.dichas)) {}
        }

        val miran = res.filas.filter { it.mirando > 0 }.sortedByDescending { it.mirando }
        if (miran.isNotEmpty()) Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Desde los ojos de quién"), Modifier.padding(bottom = 8.dp))
            // Una sola tira: se ve de un vistazo si alguien se queda con toda la historia.
            Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(p.control)) {
                miran.forEach { f -> Box(Modifier.weight(f.mirando.toFloat()).fillMaxHeight().background(colorDe(pr.entidad(f.id), p))) }
                (res.total - miran.sumOf { it.mirando }).takeIf { it > 0 }?.let { Spacer(Modifier.weight(it.toFloat())) }
            }
            Spacer(Modifier.height(8.dp))
            miran.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colorDe(pr.entidad(f.id), p)))
                    TextoPropio(pr.entidad(f.id)?.nombre.orEmpty(), style = Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    Text(porciento(f.mirando, res.total), style = Tipo.pequeno, color = p.tenue, traducir = false)
                }
            }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Quién sale en cada escena"), Modifier.padding(bottom = 2.dp))
            Text("Cada columna es una escena. Toca una para abrirla.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 8.dp))
            val filas = res.filas.take(14)
            val alto = if (ES_PC) 30.dp else 26.dp
            val colores = filas.map { colorDe(pr.entidad(it.id), p) }
            // En el PC las columnas llenan la tarjeta y, al pasar el ratón, arriba sale qué capítulo es.
            var bajo by remember { mutableStateOf(-1) }
            BoxWithConstraints {
                val nombres = if (ES_PC) 130.dp else 92.dp
                val lado = if (ES_PC) ((maxWidth - nombres) / escenas.size.coerceAtLeast(1)).coerceIn(22.dp, 64.dp) else 18.dp
                Row {
                    Column(Modifier.width(nombres).padding(top = if (ES_PC) 36.dp else 0.dp)) {
                        filas.forEach { f -> Box(Modifier.height(alto).clickable { nav.ir(Ruta.Ficha(f.id)) }, contentAlignment = Alignment.CenterStart) { TextoPropio(pr.entidad(f.id)?.nombre.orEmpty(), style = Tipo.pequeno, color = p.texto, maxLines = 1) } }
                    }
                    Box(Modifier.filaCorrediza(rememberScrollState())) {
                        Column(Modifier.width(lado * escenas.size)) {
                            if (ES_PC) Box(Modifier.fillMaxWidth().height(36.dp)) {
                                val quien = escenas.getOrNull(bajo)
                                if (quien != null) {
                                    val x by animateFloatAsState(bajo + 0.5f, spring(0.8f, 480f), label = "columna")
                                    TextoPropio(
                                        nombreEscena(pr, quien.third.id), style = Tipo.diminuto, color = p.sobreLleno, maxLines = 1,
                                        modifier = Modifier.layout { m, c ->
                                            val pl = m.measure(c.copy(minWidth = 0))
                                            layout(c.maxWidth, pl.height) { pl.place((x * lado.toPx() - pl.width / 2).toInt().coerceIn(0, (c.maxWidth - pl.width).coerceAtLeast(0)), 0) }
                                        }.clip(CircleShape).background(p.lleno).padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            Canvas(
                                Modifier.size(lado * escenas.size, alto * filas.size).pointerInput(escenas, lado) {
                                    detectTapGestures { o -> escenas.getOrNull((o.x / lado.toPx()).toInt())?.let { nav.ir(Ruta.Editor(it.third.id)) } }
                                }.then(if (!ES_PC) Modifier else Modifier.pointerHoverIcon(PointerIcon.Hand).pointerInput(escenas, lado) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            bajo = if (ev.type == PointerEventType.Exit) -1 else (ev.changes.first().position.x / lado.toPx()).toInt()
                                        }
                                    }
                                }),
                            ) {
                                val w = lado.toPx(); val h = alto.toPx(); val m = 2.dp.toPx()
                                if (bajo in escenas.indices) drawRoundRect(p.acento, Offset(bajo * w, 0f), Size(w, size.height), CornerRadius(8.dp.toPx()), alpha = 0.16f)
                                var antes = ""
                                escenas.forEachIndexed { i, (_, c, _) ->
                                    if (i > 0 && c.id != antes) drawLine(p.linea, Offset(i * w, 0f), Offset(i * w, size.height), 1.dp.toPx())
                                    antes = c.id
                                }
                                filas.forEachIndexed { j, f ->
                                    for (i in escenas.indices) drawRoundRect(if (i in f.escenas) colores[j] else p.control, Offset(i * w + m, j * h + 4.dp.toPx()), Size(w - 2 * m, h - 8.dp.toPx()), CornerRadius(4.dp.toPx()))
                                }
                            }
                        }
                    }
                }
            }
            val pocas = res.filas.filter { it.escenas.size == 1 }
            if (pocas.isNotEmpty() && escenas.size > 3) TextoPropio("${t("Salen en una sola escena")}: ${pocas.take(6).mapNotNull { pr.entidad(it.id)?.nombre }.joinToString()}.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 8.dp))
        }

        val juntos = res.juntos.filter { it.third > 0 }
        if (res.filas.size > 1) Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Quiénes coinciden"), Modifier.padding(bottom = 6.dp))
            if (juntos.isEmpty()) Text("Ninguna escena junta a dos de tus personajes.", style = Tipo.pequeno, color = p.tenue)
            juntos.take(10).forEach { (x, y, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    pr.entidad(x)?.let { MiniaturaFicha(pr, it, 26.dp) }
                    Spacer(Modifier.width(4.dp))
                    pr.entidad(y)?.let { MiniaturaFicha(pr, it, 26.dp) }
                    TextoPropio("${pr.entidad(x)?.nombre} · ${pr.entidad(y)?.nombre}", style = Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    Text("$n ${if (n == 1) t("escena") else t("escenas")}", style = Tipo.pequeno, color = p.tenue, traducir = false)
                }
            }
            // Entre los que más salen, quiénes no se han visto nunca.
            val grandes = res.filas.take(5).filter { it.escenas.size > 1 }.map { it.id }
            val nunca = res.juntos.filter { it.third == 0 && it.first in grandes && it.second in grandes }
            if (nunca.isNotEmpty()) TextoPropio("${t("Nunca coinciden")}: ${nunca.take(4).joinToString { (x, y, _) -> "${pr.entidad(x)?.nombre} ${t("y")} ${pr.entidad(y)?.nombre}" }}.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private fun porciento(n: Int, de: Int) = if (de <= 0) "0 %" else if (n > 0 && n * 100 < de) "< 1 %" else "${Math.round(n * 100f / de)} %"

@Composable
private fun BarraHabla(pr: Proyecto, id: String, n: Int, tope: Int, detalle: String, alPulsar: () -> Unit) {
    val p = nord
    val e = pr.entidad(id)
    val color: Color = if (e == null) p.tenue.copy(alpha = 0.5f) else colorDe(e, p)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = e != null, onClick = alPulsar).padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextoPropio(e?.nombre ?: t("Sin hablante"), style = Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
            Text("${miles(n)} · $detalle", style = Tipo.diminuto, color = p.tenue, traducir = false)
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(CircleShape).background(p.control)) {
            Box(Modifier.fillMaxWidth((n.toFloat() / tope.coerceAtLeast(1)).coerceIn(0.01f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}
