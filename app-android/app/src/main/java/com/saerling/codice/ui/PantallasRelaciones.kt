package com.saerling.codice.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.CampoFicha
import com.saerling.codice.datos.Plantilla
import com.saerling.codice.datos.PlantillasBase
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Seccion
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.datos.VINCULOS_FAMILIA
import com.saerling.codice.datos.VINCULOS_ROMANCE
import com.saerling.codice.util.Texto
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun PantallaRelaciones(nav: Navegador, modoInicial: Int) {
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    var modo by remember { mutableStateOf(modoInicial) }
    Column(Modifier.fillMaxSize().columna(maximo = 1200.dp).padding(bottom = 100.dp)) {
        Encabezado(listOf(t("Mapa de relaciones"), t("Árbol familiar"), t("Romance"))[modo], volver = { nav.atras() }, textoVolver = t("Mundo"))
        Segmentado(listOf(t("Mapa"), t("Árbol"), t("Romance")), modo) { modo = it }
        Spacer(Modifier.height(10.dp))
        when (modo) {
            0 -> MapaRelaciones(pr, pr.relaciones.map { Triple(it.a, it.b, it.tipo) }) { nav.ir(Ruta.Ficha(it)) }
            1 -> ArbolFamiliar(pr) { nav.ir(Ruta.Ficha(it)) }
            else -> Romance(pr) { nav.ir(Ruta.Ficha(it)) }
        }
    }
}

/** Cuánto se abre el dibujo para llenar el cuadro sin que los puntos toquen el borde. */
private fun encaje(pos: Map<String, Offset>, ancho: Float, alto: Float): Float {
    val x = pos.values.maxOf { kotlin.math.abs(it.x) }.coerceAtLeast(1f)
    val y = pos.values.maxOf { kotlin.math.abs(it.y) }.coerceAtLeast(1f)
    return minOf(ancho * 0.36f / x, alto * 0.38f / y, 2.6f)
}

/** Grafo de fuerzas: cada ficha es un punto; arrastra con dos dedos para mover y acercar. */
@Composable
private fun MapaRelaciones(pr: Proyecto, aristas: List<Triple<String, String, String>>, abrir: (String) -> Unit) {
    val p = nord
    val ids = aristas.flatMap { listOf(it.first, it.second) }.distinct().filter { pr.entidad(it) != null }
    if (ids.isEmpty()) { Vacio("Todavía no hay relaciones. Añádelas desde la ficha de cada personaje."); return }
    val posiciones = remember(ids, aristas) { disponer(ids, aristas.map { it.first to it.second }) }
    var escala by remember { mutableFloatStateOf(1f) }
    var desplazar by remember { mutableStateOf(Offset.Zero) }
    val medidor = rememberTextMeasurer()
    val colores = remember(pr.entidades, p) { pr.entidades.associate { it.id to colorDe(it, p) } }
    Canvas(
        Modifier.fillMaxWidth().height(560.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
            .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> escala = (escala * zoom).coerceIn(0.4f, 3f); desplazar += pan } }
            // La rueda del ratón acerca hacia donde apunta.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.type != PointerEventType.Scroll) continue
                        val c = ev.changes.first()
                        if (c.scrollDelta.y == 0f) continue
                        val antes = escala
                        escala = (escala * if (c.scrollDelta.y < 0) 1.12f else 1 / 1.12f).coerceIn(0.4f, 3f)
                        val punto = c.position - Offset(size.width / 2f, size.height / 2f)
                        desplazar = punto - (punto - desplazar) * (escala / antes)
                        c.consume()
                    }
                }
            }
            .pointerInput(posiciones, escala, desplazar) {
                detectTapGestures { toque ->
                    val c = Offset(size.width / 2f, size.height / 2f)
                    posiciones.entries.firstOrNull { (_, pos) -> ((c + desplazar + pos * (escala * encaje(posiciones, size.width.toFloat(), size.height.toFloat()))) - toque).getDistance() < 24.dp.toPx() }?.let { abrir(it.key) }
                }
            },
    ) {
        val centro = Offset(size.width / 2f, size.height / 2f) + desplazar
        withTransform({ translate(centro.x, centro.y); scale(escala, escala, Offset.Zero) }) {
            val abre = encaje(posiciones, size.width, size.height)
            val radio = 18.dp.toPx()
            aristas.forEachIndexed { i, (x, y, tipo) ->
                val pa = (posiciones[x] ?: return@forEachIndexed) * abre
                val pb = (posiciones[y] ?: return@forEachIndexed) * abre
                val romance = tipo in VINCULOS_ROMANCE
                val color = when { romance -> p.rojo; tipo in VINCULOS_FAMILIA -> p.verde; tipo.contains("Enemig") || tipo.contains("Rival") -> p.naranja; else -> p.borde }
                drawLine(color, pa, pb, strokeWidth = 1.5.dp.toPx(), pathEffect = if (tipo.contains("Ex") || tipo.contains("no correspondido")) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null)
                // Los letreros van a distinta altura para no taparse, cada uno sobre su propia píldora.
                val medio = pa + (pb - pa) * (if (i % 2 == 0) 0.42f else 0.6f)
                val tx = medidor.measure(t(tipo), Tipo.diminuto.copy(color = p.texto2))
                val esq = medio - Offset(tx.size.width / 2f, tx.size.height / 2f)
                val m = 6.dp.toPx()
                drawRoundRect(p.solido, esq - Offset(m, m / 4), Size(tx.size.width + 2 * m, tx.size.height + m / 2), CornerRadius(tx.size.height.toFloat()))
                drawText(tx, topLeft = esq)
            }
            posiciones.forEach { (id, pos0) ->
                val pos = pos0 * abre
                val e = pr.entidad(id) ?: return@forEach
                drawCircle(p.solido, radio, pos)
                drawCircle((colores[id] ?: p.acento).copy(alpha = 0.35f), radio, pos)
                val inicial = medidor.measure(e.nombre.take(1).uppercase(), Tipo.fuerte.copy(color = p.texto))
                drawText(inicial, topLeft = pos - Offset(inicial.size.width / 2f, inicial.size.height / 2f))
                val nombre = medidor.measure(e.nombre, Tipo.pequeno.copy(color = p.texto, textAlign = TextAlign.Center))
                val bajo = pos + Offset(-nombre.size.width / 2f, radio + 3.dp.toPx())
                val m = 6.dp.toPx()
                drawRoundRect(p.solido, bajo - Offset(m, 0f), Size(nombre.size.width + 2 * m, nombre.size.height.toFloat()), CornerRadius(nombre.size.height.toFloat()))
                drawText(nombre, topLeft = bajo)
            }
        }
    }
    Text("Pellizca para acercar, arrastra para mover y toca un personaje para abrir su ficha.", style = Tipo.diminuto, color = nord.tenue, modifier = Modifier.padding(top = 8.dp))
}

/** Disposición por fuerzas (Fruchterman-Reingold sencillo), estable para los mismos datos. */
private fun disponer(ids: List<String>, aristas: List<Pair<String, String>>): Map<String, Offset> {
    val n = ids.size
    val pos = HashMap<String, Offset>()
    ids.forEachIndexed { i, id -> val ang = 2 * Math.PI * i / n; pos[id] = Offset((cos(ang) * 220).toFloat(), (sin(ang) * 220).toFloat()) }
    val k = sqrt(250_000f / max(n, 1))
    repeat(220) { iter ->
        val mov = HashMap<String, Offset>()
        for (a in ids) {
            var d = Offset.Zero
            for (b in ids) if (a != b) {
                val v = pos[a]!! - pos[b]!!
                val dist = v.getDistance().coerceAtLeast(1f)
                d += v / dist * (k * k / dist)
            }
            mov[a] = d
        }
        for ((x, y) in aristas) {
            val px = pos[x] ?: continue
            val py = pos[y] ?: continue
            val v = px - py
            val dist = v.getDistance().coerceAtLeast(1f)
            val f = v / dist * (dist * dist / k)
            mov[x] = mov[x]!! - f
            mov[y] = mov[y]!! + f
        }
        val temp = 30f * (1 - iter / 220f) + 1f
        for (a in ids) {
            val d = mov[a]!!
            val len = d.getDistance().coerceAtLeast(0.01f)
            pos[a] = pos[a]!! + d / len * minOf(len, temp)
        }
    }
    return pos
}

/** Árbol familiar por generaciones a partir de los vínculos padre/hijo, pareja y adopción. */
@Composable
private fun ArbolFamiliar(pr: Proyecto, abrir: (String) -> Unit) {
    val p = nord
    val padres = HashMap<String, MutableSet<String>>() // hijo → padres
    val parejas = ArrayList<Pair<String, String>>()
    pr.relaciones.forEach { r ->
        when (r.tipo) {
            "Padre o madre de", "Adoptó a" -> padres.getOrPut(r.b) { mutableSetOf() }.add(r.a)
            "Hijo o hija de" -> padres.getOrPut(r.a) { mutableSetOf() }.add(r.b)
            "Pareja", "Prometidos", "Expareja" -> parejas.add(r.a to r.b)
        }
    }
    val miembros = (padres.keys + padres.values.flatten() + parejas.flatMap { listOf(it.first, it.second) }).filter { pr.entidad(it) != null }.toSet()
    if (miembros.isEmpty()) { Vacio("Añade vínculos «Padre o madre de», «Hijo o hija de», «Pareja» o «Adoptó a» en las fichas y aquí aparece el árbol."); return }
    val gen = HashMap<String, Int>()
    fun generacion(id: String, visto: Set<String> = emptySet()): Int = gen.getOrPut(id) {
        if (id in visto) 0 else (padres[id]?.maxOfOrNull { generacion(it, visto + id) + 1 } ?: 0)
    }
    miembros.forEach { generacion(it) }
    // Las parejas quedan en la misma generación.
    repeat(3) { parejas.forEach { (x, y) -> val g = maxOf(gen[x] ?: 0, gen[y] ?: 0); gen[x] = g; gen[y] = g } }
    val filas = miembros.groupBy { gen[it] ?: 0 }.toSortedMap()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        filas.forEach { (g, ids) ->
            Etiqueta("${t("Generación")} ${g + 1}", Modifier.padding(top = 10.dp, bottom = 6.dp))
            val ordenados = ids.sortedBy { id -> parejas.indexOfFirst { it.first == id || it.second == id }.let { if (it < 0) 999 else it } }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ordenados.forEachIndexed { i, id ->
                    val e = pr.entidad(id) ?: return@forEachIndexed
                    val siguiente = ordenados.getOrNull(i + 1)
                    Column(Modifier.width(92.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta).clickable { abrir(id) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        MiniaturaFicha(pr, e, 44.dp)
                        TextoPropio(e.nombre, style = Tipo.pequeno, color = p.texto, maxLines = 2, textAlign = TextAlign.Center)
                        val de = padres[id]?.mapNotNull { pr.entidad(it)?.nombre }.orEmpty()
                        if (de.isNotEmpty()) TextoPropio("${t("de")} ${de.joinToString(" y ")}", style = Tipo.diminuto, color = p.tenue, maxLines = 2, textAlign = TextAlign.Center)
                    }
                    if (siguiente != null && parejas.any { (x, y) -> (x == id && y == siguiente) || (y == id && x == siguiente) }) {
                        Icon(Iconos.corazon, null, tint = p.rojo, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** Parejas, exparejas y amores no correspondidos, con su mapa propio. */
@Composable
private fun Romance(pr: Proyecto, abrir: (String) -> Unit) {
    val p = nord
    val a = app()
    val rom = pr.relaciones.filter { it.tipo in VINCULOS_ROMANCE }
    if (rom.isEmpty()) { Vacio("Sin romances todavía. Añade «Pareja», «Expareja», «Prometidos» o «Amor no correspondido» en las fichas."); return }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        rom.forEach { r ->
            val x = pr.entidad(r.a) ?: return@forEach
            val y = pr.entidad(r.b) ?: return@forEach
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { abrir(x.id) }, horizontalAlignment = Alignment.CenterHorizontally) { MiniaturaFicha(pr, x, 46.dp); TextoPropio(x.nombre, style = Tipo.pequeno, color = p.texto) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Iconos.corazon, null, tint = if (r.tipo == "Expareja") p.tenue else p.rojo, modifier = Modifier.size(22.dp))
                    Text(r.tipo, style = Tipo.diminuto, color = p.tenue)
                }
                Column(Modifier.weight(1f).clickable { abrir(y.id) }, horizontalAlignment = Alignment.CenterHorizontally) { MiniaturaFicha(pr, y, 46.dp); TextoPropio(y.nombre, style = Tipo.pequeno, color = p.texto) }
            }
            // Escenas donde aparecen juntos.
            val juntos = pr.escenasOrdenadas().filter { (_, _, e) -> val tx = a.repo.texto(e.id); x.nombres.any { tx.contains(it) } && y.nombres.any { tx.contains(it) } }
            if (juntos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Juntos en", style = Tipo.diminuto, color = p.tenue)
                juntos.take(10).forEach { (cod, _, _) -> Text(cod, style = Tipo.diminuto, color = p.acento, traducir = false) }
            }
        }
        Spacer(Modifier.height(12.dp))
        MapaRelaciones(pr, rom.map { Triple(it.a, it.b, it.tipo) }, abrir)
    }
}

// =====================================================================
// Estaturas
// =====================================================================

@Composable
fun PantallaEstaturas(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val con = pr.personajes().filter { it.estatura > 0 }
    var elegidos by remember { mutableStateOf(con.take(6).map { it.id }.toSet()) }
    var pies by remember { mutableStateOf(false) }
    val medidor = rememberTextMeasurer()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t("Comparar estaturas"), volver = { nav.atras() }, textoVolver = t("Mundo")) {
            Chip(if (pies) "ft" else "cm", TonoChip.ACENTO) { pies = !pies }
        }
        if (con.isEmpty()) { Vacio("Pon la estatura en la ficha de tus personajes (en centímetros) y compáralos aquí."); return@Column }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            con.forEach { c -> Chip(c.nombre, elegido(c.id in elegidos)) { elegidos = if (c.id in elegidos) elegidos - c.id else elegidos + c.id } }
        }
        val lista = con.filter { it.id in elegidos }.sortedByDescending { it.estatura }
        val maxima = (lista.maxOfOrNull { it.estatura } ?: 180.0).coerceAtLeast(50.0)
        Canvas(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)) {
            val base = size.height - 48.dp.toPx()
            val escala = (size.height - 68.dp.toPx()) / maxima.toFloat()
            // Líneas cada 50 cm
            var m = 0.0
            while (m <= maxima) {
                val y = base - (m * escala).toFloat()
                drawLine(p.linea, Offset(0f, y), Offset(size.width, y), 1f)
                drawText(medidor.measure(if (pies) "%.1f ft".format(m / 30.48) else "${m.toInt()}", Tipo.diminuto.copy(color = p.tenue)), topLeft = Offset(12.dp.toPx(), y - 20.dp.toPx()))
                m += 50.0
            }
            val ancho = size.width / (lista.size + 1)
            lista.forEachIndexed { i, c ->
                val alto = (c.estatura * escala).toFloat()
                val cx = ancho * (i + 1)
                val color = colorDe(c, p)
                val cabeza = alto * 0.065f
                translate(cx, base - alto) {
                    drawCircle(color, cabeza, Offset(0f, cabeza))
                    val cuerpo = Path().apply {
                        moveTo(-cabeza * 1.5f, cabeza * 2.4f); lineTo(cabeza * 1.5f, cabeza * 2.4f)
                        lineTo(cabeza * 1.2f, alto * 0.55f); lineTo(cabeza * 0.9f, alto); lineTo(cabeza * 0.15f, alto)
                        lineTo(0f, alto * 0.58f); lineTo(-cabeza * 0.15f, alto); lineTo(-cabeza * 0.9f, alto); lineTo(-cabeza * 1.2f, alto * 0.55f); close()
                    }
                    drawPath(cuerpo, color.copy(alpha = 0.85f))
                }
                val etiqueta = medidor.measure("${c.nombre}\n" + if (pies) "%.1f ft".format(c.estatura / 30.48) else "${c.estatura.toInt()} cm", Tipo.diminuto.copy(color = p.texto, textAlign = TextAlign.Center))
                drawText(etiqueta, topLeft = Offset(cx - etiqueta.size.width / 2f, base + 4f))
            }
        }
    }
}

// =====================================================================
// Plantillas
// =====================================================================

@Composable
fun PantallaPlantillas(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var nueva by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t("Plantillas de fichas"), volver = { nav.atras() }, textoVolver = t("Mundo")) {
            BotonIcono(Iconos.mas, t("Nueva plantilla")) { nueva = true }
        }
        Text("Una plantilla guarda las secciones y campos en su orden. Las fichas nuevas de ese tipo la usan, y puedes aplicarla a fichas existentes desde su menú.", style = Tipo.pequeno, color = p.tenue)
        Spacer(Modifier.height(10.dp))
        if (pr.plantillas.isEmpty()) Vacio("Todavía no tienes plantillas. Crea una aquí o, desde cualquier ficha, «Guardar como plantilla».")
        pr.plantillas.forEach { pl ->
            var ed by remember(pl.id) { mutableStateOf(pl) }
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Campo(ed.nombre, { ed = ed.copy(nombre = it); a.repo.guardarPlantilla(ed) }, t("Nombre"), Modifier.weight(1f), estilo = Tipo.fuerte)
                    MenuPuntos(listOf(
                        t("Añadir sección") to { ed = ed.copy(secciones = ed.secciones + Seccion(t("Sección"), listOf(CampoFicha(t("Campo"))))); a.repo.guardarPlantilla(ed) },
                        ("!" + t("Eliminar plantilla")) to { a.repo.eliminarPlantilla(pl.id) },
                    ))
                }
                Text(t(pl.tipo.etiqueta), style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(vertical = 4.dp))
                ListaReordenable(ed.secciones.withIndex().toList(), { it.index }, { d, h -> ed = ed.copy(secciones = ed.secciones.movido(d, h)); a.repo.guardarPlantilla(ed) }) { (si, s), asa, _ ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Asa(asa)
                        Campo(s.titulo, { v -> ed = ed.copy(secciones = ed.secciones.toMutableList().also { it[si] = s.copy(titulo = v) }); a.repo.guardarPlantilla(ed) }, t("Sección"), Modifier.weight(1f), estilo = Tipo.etiqueta)
                    }
                    Campo(s.campos.joinToString(", ") { it.etiqueta }, { v -> ed = ed.copy(secciones = ed.secciones.toMutableList().also { it[si] = s.copy(campos = v.split(',').map { c -> CampoFicha(c.trim()) }.filter { c -> c.etiqueta.isNotBlank() }) }); a.repo.guardarPlantilla(ed) },
                        t("Campos, separados por comas"), Modifier.fillMaxWidth().padding(start = 30.dp, top = 4.dp, bottom = 6.dp), estilo = Tipo.pequeno)
                }
            }
        }
    }
    if (nueva) DialogoElegir(t("¿Para qué tipo de ficha?"), TipoEntidad.entries.filter { it != TipoEntidad.PROPIO }, { t(it.etiqueta) }, { nueva = false }) { tp ->
        a.repo.guardarPlantilla(Plantilla(Texto.nuevoId(), "${t("Plantilla")} ${t(tp.etiqueta).lowercase()}", tp, PlantillasBase.para(tp).ifEmpty { listOf(Seccion(t("Datos"), listOf(CampoFicha("")))) }))
        nueva = false
    }
}
