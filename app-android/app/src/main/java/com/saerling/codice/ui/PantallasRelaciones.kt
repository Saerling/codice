package com.saerling.codice.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.saerling.codice.datos.vinculoConSentido
import com.saerling.codice.estilo.Genealogia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.foundation.layout.fillMaxHeight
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
    var modo by rememberSaveable { mutableStateOf(modoInicial.coerceIn(0, 2)) }
    val pc = enPc()
    var nuevo by remember { mutableStateOf(false) }
    if (pc) {
        // Todo en un renglón: el alto es para el dibujo.
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(Iconos.atras, "${t("Volver")}: ${t("Mundo")}") { nav.atras() }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(listOf("Mapa de relaciones", "Árbol familiar", "Romance")[modo], style = Tipo.titulo, color = nord.texto, maxLines = 1)
                    if (modo == 0) Text("Arrastra la flecha de color de un personaje hasta otro.", style = Tipo.pequeno, color = nord.tenue, maxLines = 1)
                }
                Box(Modifier.width(290.dp)) { Segmentado(listOf(t("Mapa"), t("Árbol"), t("Romance")), modo) { modo = it } }
                if (modo == 0) { Spacer(Modifier.width(10.dp)); Boton("Vínculo", principal = true, pequeno = true, icono = Iconos.mas) { nuevo = true } }
            }
            when (modo) {
                0 -> MapaFlechas(nav, pr, Modifier.weight(1f).fillMaxWidth(), nuevo, { nuevo = false }, elegidaInicial = remember { PedidoMapa.tomar() })
                1 -> ArbolPc(pr) { nav.ir(Ruta.Ficha(it)) }
                else -> Column(Modifier.fillMaxSize().columna()) { Romance(pr) { nav.ir(Ruta.Ficha(it)) } }
            }
        }
        return
    }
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

/** «Ver sus vínculos» desde una ficha: el mapa se abre con esa persona elegida, una sola vez. */
object PedidoMapa {
    private var id = ""
    fun pedir(entidadId: String) { id = entidadId }
    fun tomar(): String = id.also { id = "" }
}

/** Reparte el grafo por todo el lienzo: centrado, y cada eje a su medida, para que quepan los nombres y los letreros. */
private fun encajar(pos: Map<String, Offset>, ancho: Float, alto: Float): Map<String, Offset> {
    if (pos.isEmpty()) return pos
    val x0 = pos.values.minOf { it.x }; val x1 = pos.values.maxOf { it.x }
    val y0 = pos.values.minOf { it.y }; val y1 = pos.values.maxOf { it.y }
    val fx = minOf(ancho * 0.76f / (x1 - x0).coerceAtLeast(1f), 2.6f)
    val fy = minOf(alto * 0.78f / (y1 - y0).coerceAtLeast(1f), 2.6f)
    return pos.mapValues { (_, o) -> Offset((o.x - (x0 + x1) / 2) * fx, (o.y - (y0 + y1) / 2) * fy) }
}

/** Grafo de fuerzas: cada ficha es un punto; arrastra con dos dedos para mover y acercar. */
@Composable
private fun MapaRelaciones(pr: Proyecto, aristas: List<Triple<String, String, String>>, lienzo: Modifier = Modifier.height(560.dp), abrir: (String) -> Unit) {
    val p = nord
    val ids = aristas.flatMap { listOf(it.first, it.second) }.distinct().filter { pr.entidad(it) != null }
    if (ids.isEmpty()) { Vacio("Todavía no hay relaciones. Añádelas desde la ficha de cada personaje."); return }
    val posiciones = remember(ids, aristas) { disponer(ids, aristas.map { it.first to it.second }) }
    var escala by remember { mutableFloatStateOf(1f) }
    var desplazar by remember { mutableStateOf(Offset.Zero) }
    val a = app()
    val medidor = rememberTextMeasurer(cacheSize = 128)
    // Las fotos de las fichas, ya reducidas.
    val fotos by produceState<Map<String, ImageBitmap>>(emptyMap(), ids, pr.entidades) {
        value = withContext(Dispatchers.IO) { ids.mapNotNull { id -> pr.entidad(id)?.imagen?.takeIf { it.isNotBlank() }?.let { img -> cargarMiniatura(a.repo.archivo(img), 160)?.asImageBitmap()?.let { id to it } } }.toMap() }
    }
    val colores = remember(pr.entidades, p) { pr.entidades.associate { it.id to colorDe(it, p) } }
    Canvas(
        Modifier.fillMaxWidth().then(lienzo).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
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
                    encajar(posiciones, size.width.toFloat(), size.height.toFloat()).mapValues { (_, pos) -> ((c + desplazar + pos * escala) - toque).getDistance() }.minByOrNull { it.value }?.takeIf { it.value < 24.dp.toPx() * escala.coerceIn(1f, 1.4f) }?.let { abrir(it.key) }
                }
            },
    ) {
        val centro = Offset(size.width / 2f, size.height / 2f) + desplazar
        // Al acercar se separan las fichas, pero la letra no crece: así van cabiendo más letreros.
        withTransform({ translate(centro.x, centro.y) }) {
            val sitios = encajar(posiciones, size.width, size.height).mapValues { it.value * escala }
            val radio = 22.dp.toPx() * escala.coerceIn(0.7f, 1.4f)
            val m = 6.dp.toPx()
            val nombres = sitios.mapNotNull { (id, _) -> pr.entidad(id)?.let { id to medidor.measure(it.nombre, Tipo.pequeno.copy(color = p.texto, textAlign = TextAlign.Center)) } }.toMap()
            // Lo que ya está ocupado: cada círculo y su nombre. Un letrero que lo tape no se dibuja.
            val ocupado = ArrayList<Rect>()
            sitios.forEach { (id, pos) ->
                ocupado.add(Rect(pos, radio))
                nombres[id]?.let { ocupado.add(Rect(pos + Offset(-it.size.width / 2f - m, radio + 3.dp.toPx()), Size(it.size.width + 2 * m, it.size.height.toFloat()))) }
            }
            val porPar = aristas.distinct().groupBy { setOf(it.first, it.second) }
            val letreros = ArrayList<Triple<Offset, Offset, String>>()
            aristas.distinct().forEach { (x, y, tipo) ->
                val pa0 = sitios[x] ?: return@forEach
                val pb0 = sitios[y] ?: return@forEach
                // Dos vínculos entre las mismas fichas: líneas paralelas y un solo letrero con los dos nombres.
                val hermanas = porPar.getValue(setOf(x, y))
                val k = hermanas.indexOfFirst { it.first == x && it.second == y && it.third == tipo }
                val (i0, f0) = if (x < y) pa0 to pb0 else pb0 to pa0
                val lado = (f0 - i0).let { Offset(-it.y, it.x) / it.getDistance().coerceAtLeast(1f) } * ((k - (hermanas.size - 1) / 2f) * 6.dp.toPx())
                val pa = pa0 + lado
                val pb = pb0 + lado
                val romance = tipo in VINCULOS_ROMANCE
                val color = when { romance -> p.rojo; tipo in VINCULOS_FAMILIA -> p.verde; tipo.contains("Enemig") || tipo.contains("Rival") -> p.naranja; else -> p.borde }
                drawLine(color, pa, pb, strokeWidth = 1.5.dp.toPx(), pathEffect = if (tipo.contains("Ex") || tipo.contains("no correspondido")) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null)
                // La punta dice hacia quién va: «Maestro de» no es lo mismo de un lado que del otro.
                if (vinculoConSentido(tipo)) {
                    val d = (pb - pa).let { it / it.getDistance().coerceAtLeast(1f) }
                    // Si llega por debajo, la punta va antes del nombre, que la taparía.
                    val punta = pb - d * (radio + if (d.y < -0.35f) 24.dp.toPx() else 3.dp.toPx()); val l = 9.dp.toPx(); val n = Offset(-d.y, d.x) * (l * 0.5f)
                    drawPath(Path().apply { moveTo(punta.x, punta.y); (punta - d * l + n).let { lineTo(it.x, it.y) }; (punta - d * l - n).let { lineTo(it.x, it.y) }; close() }, color)
                }
                if (k == 0) letreros.add(Triple(pa0, pb0, hermanas.map { t(it.third) }.distinct().joinToString(" · ")))
            }
            for ((pa, pb, tipo) in letreros) {
                val tx = medidor.measure(tipo, Tipo.diminuto.copy(color = p.texto2))
                val caja = listOf(0.5f, 0.4f, 0.6f, 0.32f, 0.68f).firstNotNullOfOrNull { k ->
                    val medio = pa + (pb - pa) * k
                    Rect(medio - Offset(tx.size.width / 2f + m, tx.size.height / 2f + m / 4), Size(tx.size.width + 2 * m, tx.size.height + m / 2)).takeIf { r -> ocupado.none { it.overlaps(r) } }
                } ?: continue
                ocupado.add(caja)
                drawRoundRect(p.solido, caja.topLeft, caja.size, CornerRadius(tx.size.height.toFloat()))
                drawText(tx, topLeft = caja.topLeft + Offset(m, m / 4))
            }
            sitios.forEach { (id, pos) ->
                val e = pr.entidad(id) ?: return@forEach
                drawCircle(p.solido, radio, pos)
                drawCircle((colores[id] ?: p.acento).copy(alpha = 0.35f), radio, pos)
                val foto = fotos[id]
                if (foto != null) {
                    clipPath(Path().apply { addOval(Rect(pos, radio)) }) {
                        val lado = minOf(foto.width, foto.height)
                        drawImage(foto, IntOffset((foto.width - lado) / 2, (foto.height - lado) / 2), IntSize(lado, lado), IntOffset((pos.x - radio).toInt(), (pos.y - radio).toInt()), IntSize((radio * 2).toInt(), (radio * 2).toInt()))
                    }
                    drawCircle(colores[id] ?: p.acento, radio, pos, style = Stroke(2.dp.toPx()))
                } else {
                    val inicial = medidor.measure(e.nombre.take(1).uppercase(), Tipo.fuerte.copy(color = p.texto))
                    drawText(inicial, topLeft = pos - Offset(inicial.size.width / 2f, inicial.size.height / 2f))
                }
                val nombre = nombres[id] ?: return@forEach
                val bajo = pos + Offset(-nombre.size.width / 2f, radio + 3.dp.toPx())
                drawRoundRect(p.solido, bajo - Offset(m, 0f), Size(nombre.size.width + 2 * m, nombre.size.height.toFloat()), CornerRadius(nombre.size.height.toFloat()))
                drawText(nombre, topLeft = bajo)
            }
        }
    }
    Text(if (enPc()) "La rueda acerca, arrastra para mover y haz clic en un personaje para ver sus vínculos." else "Pellizca para acercar y leer todos los vínculos, arrastra para mover y toca un personaje para abrir su ficha.", style = Tipo.diminuto, color = nord.tenue, modifier = Modifier.padding(top = 8.dp))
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

/** Árbol familiar: las parejas juntas, los hijos debajo y las líneas que los unen. Se arrastra en las dos direcciones. */
@Composable
private fun ArbolFamiliar(pr: Proyecto, abrir: (String) -> Unit) {
    val p = nord
    val arbol = remember(pr.relaciones, pr.entidades) { Genealogia.armar(pr.relaciones) { pr.entidad(it) != null } }
    if (arbol.lugar.isEmpty()) { Vacio("Añade vínculos «Padre o madre de», «Hijo o hija de», «Pareja» o «Adoptó a» en las fichas y aquí aparece el árbol."); return }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(20.dp)).background(p.tarjeta).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
            DibujoArbol(pr, arbol, abrir)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { LeyendasArbol(arbol) }
    }
}

/** En el PC el árbol va centrado y ocupa todo: la rueda acerca y se arrastra, como el mapa. */
@Composable
private fun ArbolPc(pr: Proyecto, abrir: (String) -> Unit) {
    val p = nord
    val arbol = remember(pr.relaciones, pr.entidades) { Genealogia.armar(pr.relaciones) { pr.entidad(it) != null } }
    if (arbol.lugar.isEmpty()) { Vacio("Añade vínculos «Padre o madre de», «Hijo o hija de», «Pareja» o «Adoptó a» en las fichas y aquí aparece el árbol."); return }
    val vista = remember(pr.id) { Vista.de("árbol ${pr.id}") }
    val alcance = rememberCoroutineScope()
    val densidad = LocalDensity.current.density
    var dibujo by remember { mutableStateOf(IntSize.Zero) }
    fun caja() = Rect(0f, 0f, dibujo.width.toFloat(), dibujo.height.toFloat())
    fun util(t: Size) = Rect(20 * densidad, 20 * densidad, (t.width - 20 * densidad).coerceAtLeast(100f), (t.height - 56 * densidad).coerceAtLeast(100f))
    var marco by remember { mutableStateOf(Size.Zero) }
    LaunchedEffect(dibujo, marco) { if (dibujo != IntSize.Zero && marco != Size.Zero) vista.medir(marco, caja(), util(marco)) }
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(p.tarjeta).onSizeChanged { marco = Size(it.width.toFloat(), it.height.toFloat()) }
            .ruedaAcerca(vista)
            .pointerInput(vista) { detectDragGestures { c, d -> c.consume(); vista.mover(d) } }
            .pointerInput(vista) { detectTapGestures(onDoubleTap = { vista.verTodo(alcance, caja(), util(marco)) }) },
    ) {
        Box(
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).onSizeChanged { dibujo = it }.graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f); scaleX = vista.escala; scaleY = vista.escala
                translationX = vista.corrido.x; translationY = vista.corrido.y
                alpha = if (dibujo == IntSize.Zero) 0f else 1f
            },
        ) { DibujoArbol(pr, arbol, abrir) }
        Row(Modifier.align(Alignment.BottomStart).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { LeyendasArbol(arbol) }
        BotonesDeVista(vista, Modifier.align(Alignment.TopEnd).padding(14.dp)) { vista.verTodo(alcance, caja(), util(marco)) }
    }
}

@Composable
private fun LeyendasArbol(arbol: Genealogia.Arbol) {
    val p = nord
    Leyenda(p.rojo, t("Pareja"), false)
    if (arbol.uniones.any { it.tipo == "Expareja" }) Leyenda(p.rojo, t("Expareja"), true)
    if (arbol.descendencias.any { !it.adoptivo }) Leyenda(p.verde, t("Hijos"), false)
    if (arbol.descendencias.any { it.adoptivo }) Leyenda(p.morado, t("Adopción"), true)
    if (arbol.hermanos.isNotEmpty()) Leyenda(p.borde, t("Hermanos"), true)
}

@Composable
private fun DibujoArbol(pr: Proyecto, arbol: Genealogia.Arbol, abrir: (String) -> Unit) {
    val p = nord
    val pc = enPc()
    val ancho = if (pc) 168.dp else 104.dp; val alto = if (pc) 148.dp else 96.dp; val hueco = if (pc) 72.dp else 54.dp; val margen = 16.dp; val aire = if (pc) 24.dp else 14.dp
    Box(Modifier.size(ancho * arbol.ancho + margen * 2, alto * arbol.alto + hueco * (arbol.alto - 1).coerceAtLeast(0) + margen * 2)) {
        Canvas(Modifier.matchParentSize()) {
            val an = ancho.toPx(); val al = alto.toPx(); val h = hueco.toPx(); val m = margen.toPx(); val grosor = 1.5.dp.toPx()
            val raya = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
            fun centro(id: String) = arbol.lugar.getValue(id).let { (x, g) -> Offset(m + (x + 0.5f) * an, m + g * (al + h) + al / 2) }
            // Pareja: una línea entre las dos tarjetas, partida si ya no lo son.
            for (u in arbol.uniones) {
                val x = centro(u.a); val y = centro(u.b)
                val (i, d) = if (x.x < y.x) x to y else y to x
                if (d.x - i.x < an * 1.2f) drawLine(p.rojo, i + Offset(an / 2 - 7.dp.toPx(), 0f), d - Offset(an / 2 - 7.dp.toPx(), 0f), grosor * 1.4f, pathEffect = if (u.tipo == "Expareja") raya else null)
                else {
                    // Con alguien en medio, la línea pasa por encima.
                    val arriba = minOf(i.y, d.y) - al / 2 - 7.dp.toPx()
                    drawPath(Path().apply { moveTo(i.x, i.y - al / 2); lineTo(i.x, arriba); lineTo(d.x, arriba); lineTo(d.x, d.y - al / 2) }, p.rojo, style = Stroke(grosor, pathEffect = if (u.tipo == "Expareja") raya else null))
                }
            }
            // Hijos: se baja desde el punto medio de sus padres hasta una altura común, y de ahí a cada uno.
            val niveles = (arbol.descendencias.maxOfOrNull { it.nivel } ?: 0) + 1
            for (d in arbol.descendencias) {
                val hijo = centro(d.hijo)
                val ps = d.padres.map { centro(it) }
                val fondo = ps.maxOf { it.y } + al / 2
                // Cada familia a su altura, para que las líneas de dos familias vecinas no se confundan.
                val barra = fondo + h * (if (niveles == 1) 0.4f else 0.2f + 0.55f * d.nivel / (niveles - 1))
                val color = if (d.adoptivo) p.morado else p.verde
                val medio = ps.map { it.x }.average().toFloat()
                val trazo = Path().apply {
                    ps.forEach { q -> moveTo(q.x, q.y + al / 2); lineTo(q.x, barra) }
                    moveTo(minOf(ps.minOf { it.x }, hijo.x, medio), barra); lineTo(maxOf(ps.maxOf { it.x }, hijo.x, medio), barra)
                    moveTo(hijo.x, barra); lineTo(hijo.x, hijo.y - al / 2)
                }
                drawPath(trazo, color, style = Stroke(grosor, pathEffect = if (d.adoptivo) raya else null))
            }
            for ((x, y) in arbol.hermanos) {
                val a0 = centro(x); val b0 = centro(y); val arriba = minOf(a0.y, b0.y) - al / 2 - 9.dp.toPx()
                drawPath(Path().apply { moveTo(a0.x, a0.y - al / 2); lineTo(a0.x, arriba); lineTo(b0.x, arriba); lineTo(b0.x, b0.y - al / 2) }, p.borde, style = Stroke(grosor, pathEffect = raya))
            }
        }
        arbol.lugar.forEach { (id, sitio) ->
            val e = pr.entidad(id) ?: return@forEach
            Column(
                Modifier.offset(margen + ancho * sitio.first + aire / 2, margen + (alto + hueco) * sitio.second).size(ancho - aire, alto).clip(RoundedCornerShape(18.dp)).background(if (p.claro) p.solido else androidx.compose.ui.graphics.lerp(p.solido, p.texto, 0.08f)).clickable { abrir(id) }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                if (pc) Retrato(e, 72.dp) else MiniaturaFicha(pr, e, 42.dp)
                TextoPropio(e.nombre, style = if (pc) Tipo.pestana else Tipo.pequeno, color = p.texto, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = if (pc) 8.dp else 0.dp))
            }
        }
    }
}

@Composable
private fun Leyenda(color: Color, texto: String, partida: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(22.dp, 10.dp)) { drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), pathEffect = if (partida) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null) }
        Spacer(Modifier.width(6.dp))
        Text(texto, style = Tipo.diminuto, color = nord.tenue, traducir = false)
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
            if (juntos.isNotEmpty()) FilaDeChips(Modifier.padding(start = 8.dp, bottom = 6.dp), 4.dp) {
                Text("Juntos en", style = Tipo.diminuto, color = p.tenue)
                juntos.take(10).forEachIndexed { i, (cod, _, es) -> Text(if (ES_PC) nombreEscena(pr, es.id) + if (i < minOf(juntos.size, 10) - 1) "," else "" else cod, style = Tipo.diminuto, color = p.acento, traducir = false) }
            }
        }
        Spacer(Modifier.height(12.dp))
        MapaRelaciones(pr, rom.map { Triple(it.a, it.b, it.tipo) }, abrir = abrir)
    }
}

// =====================================================================
// Estaturas
// =====================================================================

/** 165 cm → 5′5″. */
private fun enPies(cm: Double): String = Math.round(cm / 2.54).toInt().let { "${it / 12}′${it % 12}″" }

@Composable
fun PantallaEstaturas(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val con = pr.personajes().filter { it.estatura > 0 }
    var elegidos by remember { mutableStateOf(con.take(6).map { it.id }.toSet()) }
    var pies by rememberSaveable { mutableStateOf(false) }
    val medidor = rememberTextMeasurer()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t("Comparar estaturas"), volver = { nav.atras() }, textoVolver = t("Mundo")) {
            Chip(if (pies) "ft" else "cm", TonoChip.ACENTO) { pies = !pies }
        }
        if (con.isEmpty()) { Vacio("Pon la estatura en la ficha de tus personajes (en centímetros) y compáralos aquí."); return@Column }
        FilaDeChips(Modifier.padding(bottom = 10.dp), 6.dp) {
            con.forEach { c -> Chip(c.nombre, elegido(c.id in elegidos)) { elegidos = if (c.id in elegidos) elegidos - c.id else elegidos + c.id } }
        }
        val lista = con.filter { it.id in elegidos }.sortedByDescending { it.estatura }
        val maxima = (lista.maxOfOrNull { it.estatura } ?: 180.0).coerceAtLeast(50.0)
        Canvas(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)) {
            val base = size.height - 48.dp.toPx()
            val escala = (size.height - 68.dp.toPx()) / maxima.toFloat()
            // Líneas cada 50 cm o cada pie
            val paso = if (pies) 30.48 else 50.0
            var m = 0.0
            while (m <= maxima) {
                val y = base - (m * escala).toFloat()
                drawLine(p.linea, Offset(0f, y), Offset(size.width, y), 1f)
                drawText(medidor.measure(if (pies) "${Math.round(m / 30.48)}′" else "${m.toInt()}", Tipo.diminuto.copy(color = p.tenue)), topLeft = Offset(12.dp.toPx(), y - 20.dp.toPx()))
                m += paso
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
                val etiqueta = medidor.measure("${c.nombre}\n" + if (pies) enPies(c.estatura) else "${c.estatura.toInt()} cm", Tipo.diminuto.copy(color = p.texto, textAlign = TextAlign.Center))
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
                    CampoLista(s.campos.map { it.etiqueta }, { l -> ed = ed.copy(secciones = ed.secciones.toMutableList().also { it[si] = s.copy(campos = l.map { c -> CampoFicha(c) }) }); a.repo.guardarPlantilla(ed) },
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
