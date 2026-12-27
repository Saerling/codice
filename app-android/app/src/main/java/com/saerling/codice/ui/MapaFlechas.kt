package com.saerling.codice.ui

/* El mapa de relaciones del PC: cada personaje tiene una manija del color de la flecha escogida; se arrastra hasta otro
   y queda el vínculo, que se cuenta en el panel de la derecha. Los personajes se acomodan arrastrándolos y su sitio se
   guarda en el proyecto. Puede haber varias flechas entre los mismos dos, cada una ligada al fragmento que la provocó. */

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Relacion
import com.saerling.codice.datos.Sitio
import com.saerling.codice.datos.VINCULOS_FAMILIA
import com.saerling.codice.datos.VINCULOS_ROMANCE
import com.saerling.codice.datos.vinculoConSentido
import com.saerling.codice.util.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal fun colorVinculo(tipo: String, p: Paleta): Color = when {
    tipo in VINCULOS_ROMANCE || tipo.contains("Amor") -> p.rojo
    tipo in VINCULOS_FAMILIA -> if (p.claro) Color(0xFF255F7D) else Color(0xFF93C5E0)
    tipo.contains("Enemig") -> p.texto
    tipo.contains("Rival") -> p.naranja
    tipo.contains("Maestr") || tipo.contains("Mentor") || tipo.contains("Discíp") -> p.morado
    tipo.contains("Amig", ignoreCase = true) || tipo.contains("Aliad") -> p.verde
    else -> p.acento
}

private fun DrawScope.rayas(tipo: String): PathEffect? {
    fun de(a: Float, b: Float) = PathEffect.dashPathEffect(floatArrayOf(a.dp.toPx(), b.dp.toPx()))
    return when {
        tipo.contains("Rival") -> de(10f, 6f)
        tipo.contains("Enemig") -> de(4f, 5f)
        tipo.contains("Ex") || tipo.contains("no correspondido") || tipo.contains("Secreto") -> de(2.5f, 5f)
        else -> null
    }
}

private fun DrawScope.punta(en: Offset, desde: Offset, color: Color, largo: Dp = 13.dp) {
    val v = en - desde
    val d = v / v.getDistance().coerceAtLeast(1f)
    val n = Offset(-d.y, d.x)
    val l = largo.toPx()
    drawPath(Path().apply { moveTo(en.x, en.y); (en - d * l + n * (l * 0.5f)).let { lineTo(it.x, it.y) }; (en - d * l - n * (l * 0.5f)).let { lineTo(it.x, it.y) }; close() }, color)
}

private class Curva(val r: Relacion, val ini: Offset, val control: Offset, val fin: Offset) {
    fun en(t: Float) = ini * ((1 - t) * (1 - t)) + control * (2 * (1 - t) * t) + fin * (t * t)
}

/** Las clases que se ofrecen a la mano en la barra; las demás están en «Más». */
private val A_LA_MANO = listOf("Amigos", "Rivales", "Pareja", "Padre o madre de", "Maestro de", "Enemigos", "Hermanos")

/** Qué hay bajo el ratón. */
private sealed interface Bajo {
    data class Persona(val id: String) : Bajo
    data class Manija(val id: String) : Bajo
    data class Flecha(val id: String) : Bajo
}

@Composable
fun MapaFlechas(nav: Navegador, pr: Proyecto, modifier: Modifier = Modifier, nuevo: Boolean = false, alAbrirNuevo: () -> Unit = {}, elegidaInicial: String = "") {
    val a = app()
    val p = nord
    val densidad = LocalDensity.current
    fun Dp.px() = with(densidad) { toPx() }
    val alcance = rememberCoroutineScope()
    val medidor = rememberTextMeasurer(cacheSize = 128)
    val tipos = pr.tiposDeVinculo()
    var tipo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Amigos") }
    if (tipo !in tipos) tipo = tipos.first()
    var elegida by remember { mutableStateOf(elegidaInicial) }
    // El vínculo que se está contando en el panel: se ve en el mapa mientras lo cambias.
    var borrador by remember { mutableStateOf<Relacion?>(null) }
    LaunchedEffect(nuevo) { if (nuevo) { borrador = relacionNueva(pr, elegida, tipo); elegida = ""; alAbrirNuevo() } }
    val gente = remember(pr.entidades, pr.relaciones) {
        (pr.personajes().filter { !it.propuesta }.map { it.id } + pr.relaciones.flatMap { listOf(it.a, it.b) }).distinct().filter { pr.entidad(it) != null }
    }
    val radio = 34.dp.px()
    val vista = remember(pr.id) { Vista.de("mapa ${pr.id}") }
    // Lo que se arrastra ahora manda sobre lo guardado.
    val movidos = remember { mutableStateMapOf<String, Offset>() }
    LaunchedEffect(pr.mapa) { movidos.clear() }
    // Quien no se ha acomodado va en círculo, para que ninguno quede encima de otro.
    fun sitio(id: String): Offset = movidos[id] ?: pr.mapa[id]?.let { Offset(it.x.dp.px(), it.y.dp.px()) } ?: run {
        val i = gente.indexOf(id).coerceAtLeast(0)
        if (gente.size < 2) Offset.Zero else {
            val ang = 2 * Math.PI * i / gente.size - Math.PI / 2
            Offset(cos(ang).toFloat() * maxOf(320f, gente.size * 44f).dp.px(), sin(ang).toFloat() * maxOf(180f, gente.size * 28f).dp.px())
        }
    }
    fun caja(): Rect {
        if (gente.isEmpty()) return Rect(-100f, -100f, 100f, 100f)
        val s = gente.map { sitio(it) }
        return Rect(s.minOf { it.x } - 80.dp.px(), s.minOf { it.y } - 56.dp.px(), s.maxOf { it.x } + 80.dp.px(), s.maxOf { it.y } + 80.dp.px())
    }
    // Lo que tapan la barra de flechas y los botones no cuenta.
    fun util(): Rect = Rect(24.dp.px(), 20.dp.px(), (vista.tam.width - 72.dp.px()).coerceAtLeast(200f), (vista.tam.height - 84.dp.px()).coerceAtLeast(200f))
    LaunchedEffect(gente, vista.todo) { if (vista.todo && vista.tam != Size.Zero) vista.medir(vista.tam, caja(), util()) }

    val relaciones = borrador?.let { b -> pr.relaciones.filter { it.id != b.id } + b } ?: pr.relaciones
    fun curvas(): List<Curva> {
        val separa = 100.dp.px()
        val porPar = relaciones.filter { it.a in gente && it.b in gente && it.a != it.b }.groupBy { setOf(it.a, it.b) }
        return porPar.values.flatMap { grupo ->
            grupo.mapIndexed { k, r ->
                val (x, y) = if (r.a < r.b) r.a to r.b else r.b to r.a
                val ab = sitio(y) - sitio(x)
                val normal = Offset(-ab.y, ab.x) / ab.getDistance().coerceAtLeast(1f)
                val control = (sitio(x) + sitio(y)) / 2f + normal * ((k - (grupo.size - 1) / 2f) * separa)
                // La punta queda fuera del círculo y, si la flecha pasa por el nombre, más allá de él.
                fun borde(id: String, extra: Float): Offset {
                    val s = sitio(id)
                    val v = control - s
                    val largo = v.getDistance().coerceAtLeast(1f)
                    val d = v / largo
                    var t = radio + extra
                    if (d.y > 0f) {
                        val nombre = medidor.measure(pr.entidad(id)?.nombre.orEmpty(), Tipo.pestana).size
                        val m = 6.dp.px()
                        val arriba = radio + m
                        val ancho = nombre.width / 2f + m
                        if (arriba / d.y * abs(d.x) <= ancho)
                            t = maxOf(t, minOf((arriba + nombre.height) / d.y, ancho / abs(d.x).coerceAtLeast(0.001f)) + m / 2)
                    }
                    // Nunca más allá de la curva: la punta no se voltea cuando dos están muy juntos.
                    return s + d * minOf(t, largo * 0.8f)
                }
                Curva(r, borde(r.a, 4.dp.px()), control, borde(r.b, 6.dp.px()))
            }
        }
    }
    fun dicho(r: Relacion) = t(r.tipo) + if (r.cita.isNotBlank()) " · ❞" else ""
    /** Dónde va el letrero de cada flecha: a la mitad o, si ahí hay otro o un personaje, un poco más allá. */
    fun letreros(cs: List<Curva>): Map<String, Rect> {
        val ocupado = ArrayList<Rect>()
        gente.forEach { ocupado.add(Rect(sitio(it), radio + 2.dp.px())) }
        return cs.associate { c ->
            val tx = medidor.measure(dicho(c.r), Tipo.diminuto).size
            val w = tx.width + 20.dp.px(); val h = tx.height + 6.dp.px()
            fun en(k: Float) = c.en(k).let { Rect(it.x - w / 2, it.y - h / 2, it.x + w / 2, it.y + h / 2) }
            val caja = listOf(0.5f, 0.4f, 0.6f, 0.32f, 0.68f, 0.25f, 0.75f).map { en(it) }.firstOrNull { l -> ocupado.none { it.overlaps(l) } } ?: en(0.5f)
            ocupado.add(caja)
            c.r.id to caja
        }
    }
    val fotos by produceState<Map<String, ImageBitmap>>(emptyMap(), gente, pr.entidades) {
        value = withContext(Dispatchers.IO) { gente.mapNotNull { id -> pr.entidad(id)?.imagen?.takeIf { it.isNotBlank() }?.let { img -> cargarMiniatura(a.repo.archivo(img), 240)?.asImageBitmap()?.let { id to it } } }.toMap() }
    }
    val alManija = Offset(27.dp.px(), -25.dp.px())
    val radioManija = 13.dp.px()
    var tirando by remember { mutableStateOf<Pair<String, Offset>?>(null) }
    var blanco by remember { mutableStateOf<String?>(null) }
    var moviendo by remember { mutableStateOf<String?>(null) }
    var bajo by remember { mutableStateOf<Bajo?>(null) }
    var menu by remember { mutableStateOf<Pair<Offset, Bajo?>?>(null) }
    val alza by animateFloatAsState(if (moviendo != null) 1f else 0f, spring(0.65f, 420f), label = "alza")
    val aro by animateFloatAsState(if (blanco != null) 1f else 0f, spring(0.6f, 480f), label = "blanco")

    /** Qué hay en un punto del dibujo. */
    fun que(o: Offset): Bajo? {
        gente.lastOrNull { (sitio(it) + alManija - o).getDistance() < radioManija + 4.dp.px() }?.let { return Bajo.Manija(it) }
        gente.lastOrNull { val s = sitio(it); (s - o).getDistance() < radio + 4.dp.px() || hypot((o.x - s.x) * 0.5f, o.y - (s.y + radio + 16.dp.px())) < 15.dp.px() }?.let { return Bajo.Persona(it) }
        val cs = curvas()
        letreros(cs).entries.lastOrNull { it.value.contains(o) }?.let { return Bajo.Flecha(it.key) }
        return cs.lastOrNull { c -> (0..24).any { (c.en(it / 24f) - o).getDistance() < 13.dp.px() } }?.let { Bajo.Flecha(it.r.id) }
    }
    fun borrar(r: Relacion) {
        a.repo.eliminarRelacion(r.id)
        if (borrador?.id == r.id) borrador = null
        avisarConBoton(a, t("Vínculo borrado")) { a.repo.guardarRelacion(r) }
    }
    fun editar(id: String) { pr.relaciones.firstOrNull { it.id == id }?.let { elegida = ""; borrador = it } }

    Box(
        modifier.clip(RoundedCornerShape(20.dp)).background(p.tarjeta).border(1.dp, p.linea, RoundedCornerShape(20.dp))
            .onSizeChanged { vista.medir(Size(it.width.toFloat(), it.height.toFloat()), caja(), Rect(24.dp.px(), 20.dp.px(), (it.width - 72.dp.px()).coerceAtLeast(200f), (it.height - 84.dp.px()).coerceAtLeast(200f))) },
    ) {
        Canvas(
            Modifier.fillMaxSize()
                .pointerHoverIcon(if (bajo != null || tirando != null || moviendo != null) PointerIcon.Hand else PointerIcon.Default)
                .clicDerechoEn(listOf(pr.relaciones, gente, pr.mapa)) { menu = it to que(vista.enDibujo(it)) }
                .pointerInput(relaciones, gente, pr.mapa) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.type == PointerEventType.Exit) bajo = null
                            else if (ev.type == PointerEventType.Move && ev.changes.none { it.pressed }) bajo = que(vista.enDibujo(ev.changes.first().position))
                        }
                    }
                }
                .pointerInput(relaciones, gente, tipo, pr.mapa) {
                    var fondo = false
                    arrastrar(
                        alEmpezar = { en ->
                            val o = vista.enDibujo(en)
                            when (val q = que(o)) {
                                is Bajo.Manija -> tirando = q.id to o
                                is Bajo.Persona -> { moviendo = q.id; movidos[q.id] = sitio(q.id) }
                                else -> fondo = true
                            }
                        },
                        alMover = { en, d ->
                            val o = vista.enDibujo(en)
                            tirando?.let { (de, _) ->
                                tirando = de to o
                                blanco = gente.filter { it != de }.minByOrNull { (sitio(it) - o).getDistance() }?.takeIf { (sitio(it) - o).getDistance() < radio + 26.dp.px() }
                            }
                            moviendo?.let { movidos[it] = sitio(it) + d / vista.escala }
                            if (fondo) vista.mover(d)
                        },
                        alSoltar = {
                            tirando?.let { (de, hasta) ->
                                val b = blanco
                                if (b != null) { elegida = ""; borrador = Relacion(Texto.nuevoId(), de, b, tipo); tirando = null }
                                // Sin nadie debajo, la flecha se recoge.
                                else alcance.launch {
                                    animate(1f, 0f, animationSpec = spring(1f, 600f)) { v, _ -> if (tirando?.first == de) tirando = de to sitio(de) + (hasta - sitio(de)) * v }
                                    tirando = null
                                }
                            }
                            moviendo?.let { id -> movidos[id]?.let { o -> with(densidad) { a.repo.ponerEnMapa(id, Sitio(Math.round(o.x.toDp().value * 10) / 10f, Math.round(o.y.toDp().value * 10) / 10f)) } } }
                            blanco = null; moviendo = null; fondo = false
                        },
                        alCancelar = { tirando = null; blanco = null; moviendo?.let { movidos.remove(it) }; moviendo = null; fondo = false },
                    )
                }
                .ruedaAcerca(vista)
                .pointerInput(relaciones, gente, pr.mapa) {
                    detectTapGestures(onDoubleTap = { en -> if (que(vista.enDibujo(en)) == null) vista.verTodo(alcance, caja(), util()) else (que(vista.enDibujo(en)) as? Bajo.Persona)?.let { nav.ir(Ruta.Ficha(it.id)) } }) { en ->
                        when (val q = que(vista.enDibujo(en))) {
                            is Bajo.Persona -> { borrador = null; elegida = if (elegida == q.id) "" else q.id }
                            is Bajo.Flecha -> editar(q.id)
                            is Bajo.Manija -> { elegida = ""; borrador = relacionNueva(pr, q.id, tipo) }
                            null -> elegida = ""
                        }
                    }
                },
        ) {
            withTransform({ translate(vista.corrido.x, vista.corrido.y); scale(vista.escala, vista.escala, Offset.Zero) }) {
                val cs = curvas()
                val rotulos = letreros(cs)
                cs.forEach { c ->
                    val color = colorVinculo(c.r.tipo, p)
                    val viva = (bajo as? Bajo.Flecha)?.id == c.r.id || borrador?.id == c.r.id
                    // Con alguien elegido, sus vínculos resaltan y los demás se apagan un poco.
                    val ajena = elegida.isNotBlank() && c.r.a != elegida && c.r.b != elegida
                    val tono = color.copy(alpha = if (ajena) 0.35f else 1f)
                    drawPath(Path().apply { moveTo(c.ini.x, c.ini.y); quadraticTo(c.control.x, c.control.y, c.fin.x, c.fin.y) }, tono, style = Stroke((if (viva) 4f else 2.5f).dp.toPx(), pathEffect = rayas(c.r.tipo), cap = StrokeCap.Round))
                    punta(c.fin, c.control, tono)
                    if (!vinculoConSentido(c.r.tipo)) punta(c.ini, c.control, tono)
                }
                // Los letreros van sobre todas las líneas.
                cs.forEach { c ->
                    val viva = (bajo as? Bajo.Flecha)?.id == c.r.id || borrador?.id == c.r.id
                    val ajena = elegida.isNotBlank() && c.r.a != elegida && c.r.b != elegida
                    val tono = colorVinculo(c.r.tipo, p).copy(alpha = if (ajena) 0.35f else 1f)
                    val tx = medidor.measure(dicho(c.r), Tipo.diminuto.copy(color = if (ajena) p.tenue else p.texto))
                    val caja = rotulos.getValue(c.r.id)
                    drawRoundRect(p.solido, caja.topLeft, caja.size, CornerRadius(caja.height))
                    drawRoundRect(tono, caja.topLeft, caja.size, CornerRadius(caja.height), style = Stroke((if (viva) 2f else 1.2f).dp.toPx()))
                    drawText(tx, topLeft = caja.center - Offset(tx.size.width / 2f, tx.size.height / 2f))
                }
                gente.forEach { id ->
                    val e = pr.entidad(id) ?: return@forEach
                    val s = sitio(id)
                    val tono = colorVivo(e)
                    scale(if (id == moviendo) 1f + 0.07f * alza else 1f, s) {
                        if (id == moviendo) for (i in 6 downTo 1) drawCircle(Color.Black, radio + (i * 3).dp.toPx() * alza, s + Offset(0f, 6.dp.toPx() * alza), alpha = 0.03f * alza)
                        if (id == blanco) drawCircle(colorVinculo(tipo, p), radio + 5.dp.toPx() + 6.dp.toPx() * aro, s, alpha = 0.35f)
                        drawCircle(p.solido, radio + 5.dp.toPx(), s)
                        drawCircle(tono, radio, s)
                        val foto = fotos[id]
                        if (foto == null) {
                            val letra = medidor.measure(e.nombre.take(1).uppercase(), Tipo.titulo.copy(color = TINTA_RETRATO))
                            drawText(letra, topLeft = s - Offset(letra.size.width / 2f, letra.size.height / 2f))
                        } else clipPath(Path().apply { addOval(Rect(s, radio)) }) {
                            val lado = minOf(foto.width, foto.height)
                            drawImage(foto, IntOffset((foto.width - lado) / 2, (foto.height - lado) / 2), IntSize(lado, lado), IntOffset((s.x - radio).toInt(), (s.y - radio).toInt()), IntSize((radio * 2).toInt(), (radio * 2).toInt()))
                        }
                        if (id == elegida || (bajo as? Bajo.Persona)?.id == id) drawCircle(p.texto, radio + 5.dp.toPx(), s, style = Stroke((if (id == elegida) 2.5f else 1.5f).dp.toPx()))
                        val nombre = medidor.measure(e.nombre, Tipo.pestana.copy(color = p.texto))
                        val enNombre = s + Offset(-nombre.size.width / 2f, radio + 7.dp.toPx())
                        drawRoundRect(p.solido, enNombre - Offset(8.dp.toPx(), 0f), Size(nombre.size.width + 16.dp.toPx(), nombre.size.height + 2.dp.toPx()), CornerRadius(nombre.size.height.toFloat()))
                        drawText(nombre, topLeft = enNombre + Offset(0f, 1.dp.toPx()))
                        // La manija: de aquí se saca la flecha.
                        val m = s + alManija
                        val viva = (bajo as? Bajo.Manija)?.id == id || tirando?.first == id
                        val rm = radioManija * if (viva) 1.18f else 1f
                        drawCircle(p.solido, rm + 2.dp.toPx(), m)
                        drawCircle(colorVinculo(tipo, p), rm, m)
                        val l = rm * 0.45f
                        val claro = if (p.claro) Color(0xFFFFF6E4) else Color(0xFF1A0F02)
                        drawLine(claro, m - Offset(l, 0f), m + Offset(l, 0f), 2.dp.toPx(), StrokeCap.Round)
                        drawPath(Path().apply { moveTo(m.x + l * 0.1f, m.y - l * 0.8f); lineTo(m.x + l, m.y); lineTo(m.x + l * 0.1f, m.y + l * 0.8f) }, claro, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
                tirando?.let { (de, hasta) ->
                    val color = colorVinculo(tipo, p)
                    val desde = sitio(de)
                    val fin = blanco?.let { b -> val v = sitio(b) - desde; sitio(b) - v / v.getDistance().coerceAtLeast(1f) * (radio + 8.dp.toPx()) } ?: hasta
                    val v = fin - desde
                    if (v.getDistance() > radio + 8.dp.toPx()) {
                        drawLine(color, desde + v / v.getDistance() * (radio + 6.dp.toPx()), fin, 3.dp.toPx(), StrokeCap.Round, pathEffect = rayas(tipo))
                        punta(fin + v / v.getDistance() * 3.dp.toPx(), desde, color, 15.dp)
                    }
                }
            }
        }
        if (gente.size < 2) Text("Crea dos personajes y podrás unirlos con flechas.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp))

        menu?.let { (en, q) ->
            val persona = (q as? Bajo.Persona)?.id ?: (q as? Bajo.Manija)?.id
            val flecha = (q as? Bajo.Flecha)?.let { f -> pr.relaciones.firstOrNull { it.id == f.id } }
            MenuEn(en, when {
                persona != null -> listOf(
                    Opcion(t("Abrir ficha"), Iconos.persona) { nav.ir(Ruta.Ficha(persona)) },
                    Opcion(t("Nuevo vínculo"), Iconos.red) { elegida = ""; borrador = relacionNueva(pr, persona, tipo) },
                    Opcion(t("Ver sus vínculos"), Iconos.hilo) { borrador = null; elegida = persona },
                )
                flecha != null -> listOfNotNull(
                    Opcion(t("Editar vínculo"), Iconos.pluma) { editar(flecha.id) },
                    if (vinculoConSentido(flecha.tipo)) Opcion(t("Dar la vuelta"), Iconos.sincronizar) { a.repo.voltearRelacion(flecha.id) } else null,
                    if (pr.escena(flecha.escena) != null) Opcion(t("Abrir en el capítulo"), Iconos.libro) { abrirFragmento(a.repo, nav, flecha.escena, flecha.cita) } else null,
                    Opcion(t("Borrar vínculo"), Iconos.basura, peligro = true) { borrar(flecha) },
                )
                else -> listOf(
                    Opcion(t("Ver todo"), Iconos.verTodo) { vista.verTodo(alcance, caja(), util()) },
                    Opcion(t("Nuevo vínculo"), Iconos.red) { elegida = ""; borrador = relacionNueva(pr, "", tipo) },
                )
            }) { menu = null }
        }

        // La barra de flechas flota abajo: las de siempre a la mano y el resto en «Más».
        BoxWithConstraints(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            val caben = ((maxWidth - 130.dp) / 122.dp).toInt().coerceIn(1, A_LA_MANO.size)
            var mas by remember { mutableStateOf(false) }
            val visibles = A_LA_MANO.filter { it in tipos }.take(caben).let { l -> if (tipo in l) l else l.dropLast(1) + tipo }
            Row(
                Modifier.shadow(10.dp, CircleShape).clip(CircleShape).background(p.solido).border(1.dp, p.linea, CircleShape).padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                visibles.forEach { tp -> ClaseDeFlecha(tp, tp == tipo) { tipo = tp } }
                Box {
                    Row(Modifier.toque { mas = true }.height(36.dp).clip(CircleShape).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Más", style = Tipo.diminuto, color = p.texto)
                        Icon(Iconos.arriba, null, tint = p.texto, modifier = Modifier.size(14.dp))
                    }
                    DropdownMenu(mas, { mas = false }) { ClasesDeFlecha(pr, tipo, Modifier.width(420.dp).padding(horizontal = 12.dp)) { tipo = it; mas = false } }
                }
            }
        }
        BotonesDeVista(vista, Modifier.align(Alignment.TopEnd).padding(14.dp)) { vista.verTodo(alcance, caja(), util()) }

        // Los paneles flotan encima: el dibujo no se mueve.
        val entra = slideInHorizontally(spring(0.82f, 420f)) { it / 3 } + fadeIn(tween(160))
        val sale = slideOutHorizontally(tween(160)) { it / 4 } + fadeOut(tween(130))
        val ficha = pr.entidad(elegida)
        var ultimaFicha by remember { mutableStateOf(ficha) }
        if (ficha != null) ultimaFicha = ficha
        BackHandler(enabled = ficha != null) { elegida = "" }
        AnimatedVisibility(ficha != null, Modifier.align(Alignment.TopEnd).padding(10.dp), entra, sale) {
            ultimaFicha?.let { f -> PanelRelacion(nav, f, pr, { elegida = "" }, { borrador = relacionNueva(pr, f.id, tipo); elegida = "" }) { editar(it.id) } }
        }
        var ultimo by remember { mutableStateOf(borrador) }
        borrador?.let { ultimo = it }
        AnimatedVisibility(borrador != null, Modifier.align(Alignment.TopEnd).padding(10.dp), entra, sale) {
            ultimo?.let { r ->
                key(r.id) {
                    val vieja = pr.relaciones.firstOrNull { it.id == r.id }
                    PanelVinculo(
                        nav, pr, r, nueva = vieja == null, alCambiar = { if (borrador != null) borrador = it }, alCerrar = { borrador = null },
                        alBorrar = vieja?.let { { borrar(it) } },
                    ) { a.repo.guardarRelacion(it); borrador = null }
                }
            }
        }
    }
}

/** Arrastrar con el ratón desde el punto exacto donde se apretó, aunque el primer movimiento sea largo. */
private suspend fun PointerInputScope.arrastrar(alEmpezar: (Offset) -> Unit, alMover: (Offset, Offset) -> Unit, alSoltar: () -> Unit, alCancelar: () -> Unit) = awaitEachGesture {
    val abajo = awaitFirstDown(requireUnconsumed = false)
    val primero = awaitTouchSlopOrCancellation(abajo.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
    var empezado = true
    try {
        alEmpezar(abajo.position)
        alMover(primero.position, primero.position - abajo.position)
        val bien = drag(primero.id) { c -> alMover(c.position, c.positionChange()); c.consume() }
        empezado = false
        if (bien) alSoltar() else alCancelar()
    } finally { if (empezado) alCancelar() }
}

/** Un vínculo por contar: desde [de] (o el primero) hacia alguien con quien no tenga todavía. */
private fun relacionNueva(pr: Proyecto, de: String, tipo: String): Relacion {
    val gente = pr.personajes().filter { !it.propuesta }.map { it.id }
    val a = de.ifBlank { gente.firstOrNull().orEmpty() }
    val con = pr.relacionesDe(a).flatMap { listOf(it.a, it.b) }.toSet()
    return Relacion(Texto.nuevoId(), a, (gente.firstOrNull { it != a && it !in con } ?: gente.firstOrNull { it != a }).orEmpty(), tipo)
}

/** El trazo de una clase de vínculo con su punta. */
@Composable
private fun TrazoDeFlecha(tipo: String, color: Color, ancho: Dp = 24.dp) {
    Canvas(Modifier.size(ancho, 10.dp)) {
        drawLine(color, Offset(1.dp.toPx(), size.height / 2), Offset(size.width - 7.dp.toPx(), size.height / 2), 2.5.dp.toPx(), StrokeCap.Round, pathEffect = rayas(tipo))
        punta(Offset(size.width, size.height / 2), Offset(0f, size.height / 2), color, 9.dp)
    }
}

@Composable
private fun ClaseDeFlecha(tipo: String, elegida: Boolean, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    val p = nord
    Row(
        modifier.toque(alPulsar = alPulsar).height(36.dp).clip(CircleShape).background(if (elegida) p.lleno else Color.Transparent).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        TrazoDeFlecha(tipo, if (elegida) p.sobreLleno else colorVinculo(tipo, p))
        Text(tipo, style = Tipo.diminuto, color = if (elegida) p.sobreLleno else p.texto, maxLines = 1)
    }
}

/** Todas las clases de flecha, de a dos por renglón, y «Crear una clase». */
@Composable
private fun ClasesDeFlecha(pr: Proyecto, elegida: String, modifier: Modifier = Modifier, plegadas: Boolean = false, alElegir: (String) -> Unit) {
    val a = app()
    val p = nord
    var crear by remember { mutableStateOf(false) }
    var todas by remember { mutableStateOf(!plegadas) }
    val primeras = remember { (listOf(elegida) + A_LA_MANO.filter { it != elegida }).filter { it in pr.tiposDeVinculo() }.take(6).let { l -> pr.tiposDeVinculo().filter { it in l } } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        (if (todas) pr.tiposDeVinculo() else if (elegida in primeras) primeras else primeras.dropLast(1) + elegida).chunked(2).forEach { par ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                par.forEach { tp -> ClaseDeFlecha(tp, tp == elegida, Modifier.weight(1f)) { alElegir(tp) } }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (!todas) TextButton(onClick = { todas = true }) { Text("Ver todas las clases", style = Tipo.diminuto, color = p.texto); Spacer(Modifier.width(8.dp)); Icon(Iconos.abajo, null, tint = p.texto, modifier = Modifier.size(14.dp)) }
        else TextButton(onClick = { crear = true }) { Icon(Iconos.mas, null, tint = nord.texto, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp)); Text("Crear otra clase", style = Tipo.diminuto, color = nord.texto) }
    }
    if (crear) DialogoTexto(t("Nuevo tipo de vínculo"), "", { crear = false }, marcador = t("Maestro de, Guardián de…")) { n -> a.repo.nuevoTipoVinculo(n); crear = false; alElegir(n) }
}

/** Píldora que abre una lista para escoger. */
@Composable
private fun <T> Escoger(rotulo: String, valor: String, opciones: List<T>, nombre: (T) -> String, modifier: Modifier = Modifier, adorno: (@Composable (T) -> Unit)? = null, alElegir: (T) -> Unit) {
    val p = nord
    var abierto by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(rotulo, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        Box {
            Row(Modifier.toque { abierto = true }.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(16.dp)).background(p.control).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextoPropio(valor, style = Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
                Icon(Iconos.abajo, null, tint = p.tenue, modifier = Modifier.size(14.dp))
            }
            DropdownMenu(abierto, { abierto = false }) {
                opciones.forEach { o -> DropdownMenuItem(text = { TextoPropio(nombre(o), style = Tipo.cuerpo, color = p.texto, maxLines = 1) }, leadingIcon = adorno?.let { { it(o) } }, onClick = { abierto = false; alElegir(o) }) }
            }
        }
    }
}

/** Quién con quién, qué clase de flecha, en qué capítulo y qué pasó. */
@Composable
private fun CamposDeVinculo(pr: Proyecto, r: Relacion, conCapitulo: Boolean, alCambiar: (Relacion) -> Unit) {
    val p = nord
    val gente = pr.personajes().filter { !it.propuesta || it.id == r.a || it.id == r.b }
    val opciones = (gente + listOfNotNull(pr.entidad(r.a), pr.entidad(r.b))).distinctBy { it.id }
    fun nombre(id: String) = pr.entidad(id)?.nombre ?: t("Escoge")
    if (r.cita.isNotBlank()) TextoPropio("«${r.cita}»", style = Tipo.pequeno, color = p.texto2, maxLines = 4, modifier = Modifier.padding(bottom = 12.dp))
    if (gente.size < 2) Text("Hacen falta dos personajes: créalos en Mundo.", style = Tipo.pequeno, color = p.tenue)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Escoger al que está del otro lado los cambia de puesto: nadie queda unido consigo mismo.
        Escoger(t("De"), nombre(r.a), opciones, { it.nombre }, Modifier.weight(1f), { MiniaturaFicha(pr, it, 26.dp) }) { e -> alCambiar(if (e.id == r.b) r.copy(a = r.b, b = r.a) else r.copy(a = e.id)) }
        Pista(t("Dar la vuelta")) { Box(Modifier.toque { alCambiar(r.copy(a = r.b, b = r.a)) }.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) { Icon(Iconos.sincronizar, t("Dar la vuelta"), tint = p.texto, modifier = Modifier.size(18.dp)) } }
        Escoger(t("Hacia"), nombre(r.b), opciones, { it.nombre }, Modifier.weight(1f), { MiniaturaFicha(pr, it, 26.dp) }) { e -> alCambiar(if (e.id == r.a) r.copy(a = r.b, b = r.a) else r.copy(b = e.id)) }
    }
    Text("Clase de flecha", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp))
    ClasesDeFlecha(pr, r.tipo, plegadas = true) { alCambiar(r.copy(tipo = it)) }
    if (conCapitulo) {
        Spacer(Modifier.height(12.dp))
        val hojas = listOf("") + pr.escenasOrdenadas().map { it.third.id }
        // El fragmento es de su capítulo: con otro capítulo ya no aplica.
        Escoger(t("Capítulo que lo provocó"), if (pr.escena(r.escena) == null) t("Ninguno") else nombreEscena(pr, r.escena), hojas, { if (it.isBlank()) t("Ninguno") else nombreEscena(pr, it) }) { id -> alCambiar(r.copy(escena = id, cita = if (id == r.escena) r.cita else "")) }
    }
    Text("Qué pasó", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 4.dp))
    Campo(r.nota, { alCambiar(r.copy(nota = it)) }, t("Cuéntalo en una línea…"), Modifier.fillMaxWidth().heightIn(min = 84.dp), unaLinea = false)
}

/** El vínculo, en un panel que flota a la derecha del mapa. */
@Composable
private fun PanelVinculo(nav: Navegador, pr: Proyecto, r: Relacion, nueva: Boolean, alCambiar: (Relacion) -> Unit, alCerrar: () -> Unit, alBorrar: (() -> Unit)?, alGuardar: (Relacion) -> Unit) {
    val a = app()
    val p = nord
    Capa(alCerrar)
    Column(
        Modifier.width(396.dp).fillMaxHeight().shadow(20.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(p.solido).border(1.dp, p.linea, RoundedCornerShape(28.dp))
            .pointerInput(Unit) { detectTapGestures {} }.padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (nueva) "Nuevo vínculo" else "Vínculo", style = Tipo.subtitulo, color = p.texto, modifier = Modifier.weight(1f))
            Pista(t("Cerrar"), "Esc") { Box(Modifier.toque(alPulsar = alCerrar).size(36.dp).clip(CircleShape), contentAlignment = Alignment.Center) { Icon(Iconos.cerrar, t("Cerrar"), tint = p.texto, modifier = Modifier.size(18.dp)) } }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Retrato(pr.entidad(r.a), 56.dp)
                TrazoDeFlecha(r.tipo, colorVinculo(r.tipo, p), 110.dp)
                Retrato(pr.entidad(r.b), 56.dp)
            }
            CamposDeVinculo(pr, r, conCapitulo = true, alCambiar)
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Boton("Guardar", principal = true, habilitado = r.a.isNotBlank() && r.b.isNotBlank() && r.a != r.b) { alGuardar(r) }
            if (pr.escena(r.escena) != null) TextButton(onClick = { alCerrar(); abrirFragmento(a.repo, nav, r.escena, r.cita) }) { Text("Abrir en el capítulo", style = Tipo.diminuto, color = p.texto) }
            Spacer(Modifier.weight(1f))
            if (alBorrar != null) Pista(t("Borrar vínculo")) { Box(Modifier.toque(alPulsar = alBorrar).size(40.dp).clip(CircleShape), contentAlignment = Alignment.Center) { Icon(Iconos.basura, t("Borrar vínculo"), tint = p.rojo, modifier = Modifier.size(20.dp)) } }
        }
    }
}

/** Un personaje en redondo, con su color vivo o su foto. */
@Composable
internal fun Retrato(e: Entidad?, tamano: Dp) {
    val a = app()
    if (e != null && e.imagen.isNotBlank()) ImagenArchivo(a.repo.archivo(e.imagen), Modifier.size(tamano).clip(CircleShape), lado = 200)
    else Box(Modifier.size(tamano).clip(CircleShape).background(if (e == null) nord.control else colorVivo(e)), contentAlignment = Alignment.Center) {
        TextoPropio(e?.nombre?.take(1)?.uppercase() ?: "?", style = if (tamano >= 48.dp) Tipo.titulo else Tipo.pestana, color = if (e == null) nord.tenue else TINTA_RETRATO)
    }
}

/** El vínculo desde un fragmento del capítulo, sin salir de la hoja. [r] es el que se cambia; null = uno nuevo. */
@Composable
fun DialogoVinculo(pr: Proyecto, r: Relacion?, cita: String, alCerrar: () -> Unit, alGuardar: (Relacion) -> Unit) {
    val p = nord
    var de by remember { mutableStateOf(r ?: relacionNueva(pr, "", pr.tiposDeVinculo().first()).copy(cita = cita)) }
    val gente = pr.personajes().filter { !it.propuesta }
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.solido,
        title = { Text("Vínculo", style = Tipo.subtitulo, color = p.texto) },
        text = {
            Column(Modifier.width(420.dp).then(if (ES_PC) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                if (ES_PC) CamposDeVinculo(pr, de, conCapitulo = false) { de = it }
                else {
                    if (cita.isNotBlank()) TextoPropio("«$cita»", style = Tipo.pequeno, color = p.texto2, maxLines = 4, modifier = Modifier.padding(bottom = 10.dp))
                    if (gente.size < 2) Text("Hacen falta dos personajes: créalos en Mundo.", style = Tipo.pequeno, color = p.tenue)
                    Etiqueta("De", Modifier.padding(bottom = 4.dp))
                    FilaDeChips(espacio = 6.dp) { gente.forEach { c -> Chip(c.nombre, elegido(c.id == de.a), traducir = false) { de = de.copy(a = c.id) } } }
                    Etiqueta("Hacia", Modifier.padding(top = 10.dp, bottom = 4.dp))
                    FilaDeChips(espacio = 6.dp) { gente.forEach { c -> Chip(c.nombre, elegido(c.id == de.b), traducir = false) { de = de.copy(b = c.id) } } }
                    Etiqueta("Clase de flecha", Modifier.padding(top = 10.dp, bottom = 4.dp))
                    FilaDeChips(espacio = 6.dp) { pr.tiposDeVinculo().forEach { tp -> Chip(tp, elegido(tp == de.tipo)) { de = de.copy(tipo = tp) } } }
                }
            }
        },
        confirmButton = { Boton("Guardar", principal = true, habilitado = de.a.isNotBlank() && de.b.isNotBlank() && de.a != de.b) { alGuardar(de) } },
        dismissButton = { Boton("Cancelar", alPulsar = alCerrar) },
    )
}
