package com.saerling.codice.ui

/* Las piezas de la hoja de escribir en el PC: la barrita junto a lo marcado, la tarjeta de un nombre, la isla, la barra
   de desplazamiento, la ficha al lado y la letra. Nada de esto se usa en el celular. */

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.estilo.Menciones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// ---------------- Del texto a la pantalla ----------------

/**
 * Compose solo mete sangría en el primer renglón del campo entero, y partirlo en párrafos añade renglones vacíos. Por eso
 * en el PC cada párrafo lleva delante un espacio invisible que se mide pero no está en el texto; [puestas] dice dónde.
 */
internal class Sangrias(private val puestas: IntArray) {
    /** Del sitio en el texto al sitio en lo que se ve. */
    fun aVista(o: Int): Int {
        var a = 0; var b = puestas.size
        while (a < b) { val m = (a + b) / 2; if (puestas[m] - m <= o) a = m + 1 else b = m }
        return o + a
    }
    fun aTexto(v: Int): Int {
        var a = 0; var b = puestas.size
        while (a < b) { val m = (a + b) / 2; if (puestas[m] < v) a = m + 1 else b = m }
        return v - a
    }
    companion object { const val MARCA = "sangria" }
}

/** El texto ya medido: aquí todos los sitios son los del texto de verdad. */
internal class Trazo(val tr: TextLayoutResult) {
    private val sangrias = tr.layoutInput.text.let { t -> Sangrias(t.getStringAnnotations(Sangrias.MARCA, 0, t.length).map { it.start }.toIntArray()) }
    private val total = tr.layoutInput.text.length
    fun vista(pos: Int) = sangrias.aVista(pos.coerceAtLeast(0)).coerceIn(0, total)
    fun texto(v: Int) = sangrias.aTexto(v)
    fun linea(pos: Int) = tr.getLineForOffset(vista(pos))
    fun arriba(pos: Int) = tr.getLineTop(linea(pos))
    fun abajo(pos: Int) = tr.getLineBottom(linea(pos))
    fun inicioDeLinea(l: Int) = texto(tr.getLineStart(l))

    /** La letra que hay en ese punto; a la derecha del renglón, su final (no el comienzo del siguiente). */
    fun en(o: Offset): Int {
        if (o.y < 0) return 0
        val l = tr.getLineForVerticalPosition(o.y)
        if (o.y > tr.getLineBottom(tr.lineCount - 1)) return texto(total)
        return if (o.x >= tr.getLineRight(l)) texto(tr.getLineEnd(l, true)) else texto(tr.getOffsetForPosition(o))
    }

    /** Las cajas de un tramo, una por renglón. */
    fun cajas(r: IntRange): List<Rect> {
        if (r.isEmpty()) return emptyList()
        val a = vista(r.first); val b = vista(r.last)
        if (a >= total) return emptyList()
        val la = tr.getLineForOffset(a); val lb = tr.getLineForOffset(b)
        return (la..lb).map { l ->
            val x1 = if (l == la) tr.getHorizontalPosition(a, true) else tr.getLineLeft(l)
            val x2 = if (l == lb) tr.getBoundingBox(b).right else tr.getLineRight(l)
            Rect(minOf(x1, x2), tr.getLineTop(l), maxOf(x1, x2), tr.getLineBottom(l))
        }
    }
    fun caja(r: IntRange): Rect? = cajas(r).reduceOrNull { x, y -> Rect(minOf(x.left, y.left), minOf(x.top, y.top), maxOf(x.right, y.right), maxOf(x.bottom, y.bottom)) }
}

/** La rayita suave bajo los nombres de tu mundo. No es estilo del texto: así ni se vuelve a medir ni cambia el color de la letra. */
@Composable
internal fun Modifier.subrayarNombres(trazo: () -> Trazo?, menciones: () -> List<Pair<IntRange, String>>, color: Color): Modifier {
    val memoria = remember { arrayOfNulls<Any>(3) }
    return drawBehind {
        val t = trazo() ?: return@drawBehind
        val m = menciones()
        @Suppress("UNCHECKED_CAST")
        val cajas = if (memoria[0] === t && memoria[1] === m) memoria[2] as List<Rect> else {
            val n = t.tr.layoutInput.text.length
            m.filter { t.vista(it.first.last) < n }.flatMap { t.cajas(it.first) }.map { it.copy(bottom = t.tr.getLineBaseline(t.tr.getLineForVerticalPosition(it.center.y))) }.also { memoria[0] = t; memoria[1] = m; memoria[2] = it }
        }
        val g = 2.dp.toPx()
        cajas.forEach { c -> drawRoundRect(color, Offset(c.left, c.bottom + 3.dp.toPx()), Size(c.width, g), CornerRadius(g)) }
    }
}

// ---------------- Negrita, cursiva y comillas ----------------

/**
 * Pone o quita la marca ([marca]: «**» o «*») a lo seleccionado y lo deja seleccionado. Con varios párrafos, a cada uno la
 * suya; si todo la tenía, la quita. Sin nada seleccionado deja la pareja lista con el cursor en medio.
 */
internal fun alternarMarca(v: TextFieldValue, marca: String): TextFieldValue {
    val s = v.text
    val x = v.selection.min; val y = v.selection.max
    if (x == y) {
        // Otra vez sobre la pareja vacía: se quita.
        val n = marca.length
        if (x >= n && s.startsWith(marca, x - n) && s.startsWith(marca, x) && corrida(s, x, -1) == n && corrida(s, x, 1) == n) return TextFieldValue(s.removeRange(x - n, x + n), TextRange(x - n))
        return TextFieldValue(s.substring(0, x) + marca + marca + s.substring(x), TextRange(x + n))
    }
    // Un tramo por párrafo, sin los espacios de los bordes ni las marcas que ya traiga.
    class Tramo(val ini: Int, val fin: Int, val n: Int)
    val tramos = ArrayList<Tramo>()
    var pos = x
    while (pos < y) {
        val salto = s.indexOf('\n', pos).let { if (it < 0 || it > y) y else it }
        var a = pos; var b = salto
        while (a < b && s[a].isWhitespace()) a++
        while (b > a && s[b - 1].isWhitespace()) b--
        if (a < b && !com.saerling.codice.formato.Marcado.esCorte(s.substring(a, b))) {
            while (a < b && s[a] == '*') a++
            while (b > a && s[b - 1] == '*') b--
            if (a < b) tramos.add(Tramo(a, b, minOf(corrida(s, a, -1), corrida(s, b, 1), 3)))
        }
        pos = salto + 1
    }
    if (tramos.isEmpty()) return v
    val negrita = marca == "**"
    fun tiene(n: Int) = if (negrita) n >= 2 else n % 2 == 1
    /** El trozo marcado que rodea por fuera a [t]: marcar otra vez dentro lo rompería. */
    fun rodea(t: Tramo): IntRange? {
        if (t.n > 0) return null
        val li = s.lastIndexOf('\n', t.ini - 1) + 1
        val lf = s.indexOf('\n', t.fin).let { if (it < 0) s.length else it }
        val re = if (negrita) Regex("\\*\\*([^*\\n]+?)\\*\\*") else Regex("(?<!\\*)\\*(?!\\*)([^*\\n]+?)(?<!\\*)\\*(?!\\*)")
        return re.findAll(s.substring(li, lf)).map { li + it.groups[1]!!.range.first..li + it.groups[1]!!.range.last }.firstOrNull { it.first <= t.ini && t.fin <= it.last + 1 }
    }
    val quitar = tramos.all { tiene(it.n) || rodea(it) != null }
    val sb = StringBuilder(s)
    var primero = 0; var ultimo = 0
    // De atrás hacia delante, para que los sitios de los que faltan sigan valiendo.
    for ((i, t) in tramos.withIndex().reversed()) {
        val dentro = rodea(t)
        val antes = sb.length
        val nuevoIni: Int; val nuevoFin: Int
        if (dentro != null) {
            if (!quitar) { nuevoIni = t.ini; nuevoFin = t.fin } else {
                // «**una palabra más**» y se quita a «palabra»: las de los lados siguen marcadas.
                val izq = s.substring(dentro.first, t.ini); val der = s.substring(t.fin, dentro.last + 1)
                fun con(z: String): String { val q = z.trim(); return if (q.isEmpty()) z else z.takeWhile { it.isWhitespace() } + marca + q + marca + z.takeLastWhile { it.isWhitespace() } }
                val ci = con(izq); val cuerpo = s.substring(t.ini, t.fin)
                sb.replace(dentro.first - marca.length, dentro.last + 1 + marca.length, ci + cuerpo + con(der))
                nuevoIni = dentro.first - marca.length + ci.length; nuevoFin = nuevoIni + cuerpo.length
            }
        } else {
            val n = if (tiene(t.n) == !quitar) t.n else if (quitar) t.n - marca.length else t.n + marca.length
            // Las de la misma clase que quedaran dentro sobran.
            val cuerpo = s.substring(t.ini, t.fin).let { c -> if (negrita && !quitar) c.replace("**", "") else c }
            val m = "*".repeat(n)
            sb.replace(t.ini - t.n, t.fin + t.n, m + cuerpo + m)
            nuevoIni = t.ini - t.n + n; nuevoFin = nuevoIni + cuerpo.length
        }
        val corrido = sb.length - antes
        if (i == tramos.lastIndex) ultimo = nuevoFin else ultimo += corrido
        primero = nuevoIni
    }
    return TextFieldValue(sb.toString(), TextRange(primero, ultimo))
}

/** Cuántos asteriscos seguidos hay desde [i] hacia ese lado. */
private fun corrida(s: String, i: Int, lado: Int): Int { var n = 0; if (lado > 0) while (i + n < s.length && s[i + n] == '*') n++ else while (i - n > 0 && s[i - n - 1] == '*') n++; return n }

/** Comillas alrededor de lo marcado, que sigue marcado; si ya las tenía, se quitan. */
internal fun alternarComillas(v: TextFieldValue): TextFieldValue {
    val s = v.text; val a = v.selection.min; val b = v.selection.max
    if (a > 0 && s[a - 1] == '«' && b < s.length && s[b] == '»') return TextFieldValue(s.removeRange(b, b + 1).removeRange(a - 1, a), TextRange(a - 1, b - 1))
    return TextFieldValue(s.substring(0, a) + "«" + s.substring(a, b) + "»" + s.substring(b), TextRange(a + 1, b + 1))
}

// ---------------- Lo que flota sobre la hoja ----------------

/**
 * Algo pequeño junto a un trozo del texto ([caja], en la hoja a la vista). Va encima o debajo según quepa, sin taparlo, y
 * nace desde él. No es una ventana aparte: ni quita el teclado ni se sale de la hoja.
 */
@Composable
internal fun JuntoAlTexto(visible: Boolean, encima: Boolean, caja: () -> Rect?, contenido: @Composable () -> Unit) {
    var arriba by remember { mutableStateOf(encima) }
    var px by remember { mutableStateOf(0.5f) }
    val ultima = remember { arrayOfNulls<Rect>(1) }
    Box(
        Modifier.fillMaxSize().layout { m, c ->
            val borde = 10.dp.roundToPx()
            val x = m.measure(Constraints(maxWidth = (c.maxWidth - 2 * borde).coerceAtLeast(0), maxHeight = c.maxHeight))
            layout(c.maxWidth, c.maxHeight) {
                val r = (if (visible) caja() else null) ?: ultima[0] ?: return@layout
                ultima[0] = r
                // Lo marcado se fue de la vista: esto también.
                if (r.bottom < 0 || r.top > c.maxHeight) return@layout
                val aire = 8.dp.roundToPx()
                val cabeArriba = r.top - x.height - aire >= borde
                val cabeAbajo = r.bottom + x.height + aire <= c.maxHeight - borde
                val sube = if (encima) cabeArriba || !cabeAbajo else !cabeAbajo && cabeArriba
                val en = (r.center.x - x.width / 2).roundToInt().coerceIn(borde, (c.maxWidth - x.width - borde).coerceAtLeast(borde))
                arriba = sube
                if (x.width > 0) px = ((r.center.x - en) / x.width).coerceIn(0f, 1f)
                x.place(en, (if (sube) r.top - x.height - aire else r.bottom + aire).roundToInt().coerceIn(borde, (c.maxHeight - x.height - borde).coerceAtLeast(borde)))
            }
        },
    ) {
        val origen = TransformOrigin(px, if (arriba) 1f else 0f)
        AnimatedVisibility(visible, enter = scaleIn(spring(0.74f, 520f), 0.86f, origen) + fadeIn(tween(110)), exit = scaleOut(tween(120), 0.94f, origen) + fadeOut(tween(110))) { contenido() }
    }
}

/** Vidrio mate para lo que flota. */
@Composable
internal fun Modifier.vidrioQueFlota(radio: Dp): Modifier {
    val p = nord
    val forma = RoundedCornerShape(radio)
    // Va sobre una hoja casi del mismo color: el borde y la sombra la despegan.
    return padding(8.dp).shadow(18.dp, forma, ambientColor = Color(0x59000000), spotColor = Color(0x80000000)).clip(forma).background(p.solido).background(p.control.copy(alpha = p.control.alpha * 0.5f)).border(1.dp, p.texto.copy(alpha = 0.22f), forma)
}

/** La barrita junto a lo marcado: Negrita, Cursiva, comillas, Relación, Sinónimos y Nota. Los sinónimos salen ahí mismo. */
@Composable
internal fun BarraSeleccion(
    sinonimos: List<List<String>>, verSinonimos: Boolean, alVerSinonimos: () -> Unit, alSinonimo: (String) -> Unit,
    alNegrita: () -> Unit, alCursiva: () -> Unit, alComillas: () -> Unit, alRelacion: () -> Unit, alNota: () -> Unit,
) {
    val p = nord
    Column(Modifier.sinFoco().vidrioQueFlota(24.dp).animateContentSize(spring(0.8f, 480f)).padding(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Pista("Negrita", "Ctrl B") { TeclaPc("N", negrita = true, alPulsar = alNegrita) }
            Pista("Cursiva", "Ctrl I") { TeclaPc("C", cursiva = true, alPulsar = alCursiva) }
            Pista("Comillas") { TeclaPc("«»", alPulsar = alComillas) }
            Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 20.dp).background(p.linea))
            Pista("Ligar este fragmento a un vínculo entre personajes") { TeclaPc("Relación", icono = Iconos.red, alPulsar = alRelacion) }
            if (sinonimos.isNotEmpty()) TeclaPc("Sinónimos", icono = Iconos.mover, activa = verSinonimos, alPulsar = alVerSinonimos)
            TeclaPc("Nota", icono = Iconos.nota, alPulsar = alNota)
        }
        if (verSinonimos && sinonimos.isNotEmpty()) ListaSinonimos(sinonimos, alSinonimo)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListaSinonimos(grupos: List<List<String>>, alElegir: (String) -> Unit) {
    val p = nord
    Column(Modifier.widthIn(max = 420.dp).heightIn(max = 190.dp).verticalScroll(rememberScrollState()).padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        grupos.forEachIndexed { i, g ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(p.linea))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { g.forEach { s -> Chip(s, traducir = false) { alElegir(s) } } }
        }
    }
}

/** Una tecla de las barras del PC: letra, icono o las dos cosas, de 36 de alto. */
@Composable
internal fun TeclaPc(texto: String = "", icono: ImageVector? = null, negrita: Boolean = false, cursiva: Boolean = false, activa: Boolean = false, disponible: Boolean = true, descripcion: String? = null, alPulsar: () -> Unit) {
    val p = nord
    val color = if (activa) p.sobreLleno else if (disponible) p.texto else p.texto.copy(alpha = 0.32f)
    Row(
        Modifier.toque(habilitado = disponible, alPulsar = alPulsar).height(36.dp).widthIn(min = 36.dp).clip(CircleShape).background(if (activa) p.lleno else Color.Transparent).padding(horizontal = if (texto.length > 2) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        if (icono != null) Icon(icono, descripcion?.let { t(it) }, tint = color, modifier = Modifier.size(18.dp))
        if (texto.isNotEmpty()) Text(texto, style = if (texto.length > 2) Tipo.diminuto else Tipo.fuerte.copy(fontWeight = if (negrita) FontWeight.Bold else FontWeight.Medium, fontStyle = if (cursiva) FontStyle.Italic else FontStyle.Normal, fontFamily = if (cursiva) Literata else Tipo.fuerte.fontFamily), color = color, maxLines = 1)
    }
}

/** La tarjeta de un nombre al dejar el ratón encima. No recibe clics: el clic va al nombre. */
@Composable
internal fun TarjetaNombre(pr: Proyecto, e: Entidad) {
    val p = nord
    Column(Modifier.vidrioQueFlota(20.dp).width(260.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniaturaFicha(pr, e, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                TextoPropio(e.nombre, style = Tipo.subtitulo, color = p.texto, maxLines = 1)
                TextoPropio(t(e.rol.ifBlank { e.tipo.etiqueta }), style = Tipo.pequeno, color = p.tenue, maxLines = 1)
            }
        }
        if (e.descripcion.isNotBlank()) TextoPropio(e.descripcion, style = Tipo.pequeno, color = p.texto2, maxLines = 3)
        val n = pr.relacionesDe(e.id).size
        Text((if (n == 0) "" else "$n ${if (n == 1) t("vínculo") else t("vínculos")} · ") + t("Clic para ver su ficha"), style = Tipo.diminuto, color = p.tenue, traducir = false)
    }
}

/** Dónde vas en un texto largo: sale al moverte o al acercar el ratón al borde, y se puede arrastrar. */
@Composable
internal fun BarraDeslizar(estado: ScrollState, modifier: Modifier = Modifier) {
    val p = nord
    val origen = remember { MutableInteractionSource() }
    val encima by origen.collectIsHoveredAsState()
    var moviendo by remember { mutableStateOf(false) }
    var arrastra by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    LaunchedEffect(estado) {
        var primera = true
        snapshotFlow { estado.value }.collectLatest { if (primera) primera = false else { moviendo = true; delay(900); moviendo = false } }
    }
    val larga by remember(estado) { derivedStateOf { estado.maxValue in 1 until Int.MAX_VALUE } }
    if (!larga) return
    val ve by animateFloatAsState(if (arrastra) 0.6f else if (encima) 0.45f else if (moviendo) 0.32f else 0f, tween(180), label = "barra")
    fun tira(alto: Int): Pair<Float, Float> {
        val total = (estado.maxValue + estado.viewportSize).toFloat().coerceAtLeast(1f)
        val largo = (alto * estado.viewportSize / total).coerceIn(minOf(44f, alto.toFloat()), alto.toFloat())
        return largo to (alto - largo) * estado.value / estado.maxValue.coerceAtLeast(1)
    }
    Box(
        modifier.width(14.dp).fillMaxHeight().hoverable(origen).pointerInput(estado) {
            var desfase = 0f
            fun ir(y: Float) { val (l, _) = tira(size.height); alcance.launch { estado.scrollTo(((y - desfase) / (size.height - l).coerceAtLeast(1f) * estado.maxValue).roundToInt().coerceIn(0, estado.maxValue)) } }
            detectVerticalDragGestures(
                onDragStart = { o -> arrastra = true; val (l, y) = tira(size.height); desfase = if (o.y in y..y + l) o.y - y else l / 2 },
                onDragEnd = { arrastra = false }, onDragCancel = { arrastra = false },
            ) { c, _ -> c.consume(); ir(c.position.y) }
        }.drawBehind {
            if (ve <= 0f) return@drawBehind
            val (l, y) = tira(size.height.toInt())
            val g = (if (encima || arrastra) 8.dp else 5.dp).toPx()
            drawRoundRect(p.texto, Offset((size.width - g) / 2, y), Size(g, l), CornerRadius(g / 2), alpha = ve)
        },
    )
}

// ---------------- La isla ----------------

/** Cómo va el día, en una pastilla que crece desde su sitio: guardado, meta, voz alta y datos del texto. */
@Composable
internal fun Isla(
    abierta: Boolean, alAbrir: (Boolean) -> Unit, hoy: Int, meta: Int, guardado: Boolean, sonando: Boolean, velocidad: Float, datos: String,
    alLeer: () -> Unit, alVelocidad: (Float) -> Unit, alMedir: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
) {
    val p = nord
    BackHandler(enabled = abierta) { alAbrir(false) }
    val quieta = remember { intArrayOf(0, 0) }
    // Crece por encima de lo demás: en la fila sigue ocupando lo de siempre.
    Box(
        Modifier.layout { m, c ->
            val x = m.measure(Constraints(maxWidth = 380.dp.roundToPx()))
            if (!abierta && (quieta[0] == 0 || x.height <= 38.dp.roundToPx())) { quieta[0] = x.width; quieta[1] = x.height }
            val an = quieta[0].coerceAtMost(c.maxWidth)
            layout(an, quieta[1]) { x.place((an - x.width) / 2, 0) }
        },
    ) {
        Column(
            Modifier.sinFoco().shadow(if (abierta) 16.dp else 0.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(if (abierta) 26.dp else 18.dp)).background(NOCHE_LUZ)
                .onGloballyPositioned(alMedir).animateContentSize(spring(0.76f, 420f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val giro by animateFloatAsState(if (abierta) 180f else 0f, spring(0.72f, 420f), label = "isla")
            Row(Modifier.clickable(remember { MutableInteractionSource() }, null) { alAbrir(!abierta) }.height(36.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (sonando) Color(0xFFFFAB4D) else Color(0xFF7FBF7A)))
                Text("${miles(hoy)}/${miles(meta)}", style = Tipo.diminuto, color = CREMA, traducir = false, maxLines = 1)
                Icon(Iconos.abajo, null, tint = CREMA, modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = giro })
            }
            if (abierta) Column(Modifier.width(348.dp).padding(start = 18.dp, end = 18.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val claro = Color(0xFFD9BD93)
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(CircleShape).background(Color(0x24FFFFFF))) {
                    Box(Modifier.fillMaxWidth((hoy.toFloat() / meta.coerceAtLeast(1)).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Color(0xFFFFAB4D)))
                }
                Text("${if (guardado) t("Guardado") else t("Guardando…")} · ${if (hoy >= meta) t("meta de hoy cumplida") else t("te faltan {} para la meta").replace("{}", miles(meta - hoy))}", style = Tipo.pequeno, color = claro, traducir = false, maxLines = 1)
                if (datos.isNotEmpty()) Text(datos, style = Tipo.pequeno, color = claro, traducir = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.toque { alLeer() }.height(36.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (sonando) Iconos.pausa else Iconos.reproducir, null, tint = CREMA, modifier = Modifier.size(15.dp))
                        Text(if (sonando) "Pausar" else "Leer en voz alta", style = Tipo.diminuto, color = CREMA)
                    }
                    Spacer(Modifier.width(8.dp))
                    @Composable fun paso(s: String, nombre: String, d: Float) = Pista(nombre) { Box(Modifier.toque { alVelocidad((((velocidad + d) * 10).roundToInt() / 10f).coerceIn(0.6f, 2f)) }.size(36.dp).clip(CircleShape), contentAlignment = Alignment.Center) { Text(s, style = Tipo.fuerte, color = CREMA, traducir = false) } }
                    paso("−", "Más despacio", -0.1f)
                    Text("%.1f×".format(velocidad).replace('.', ','), style = Tipo.diminuto, color = CREMA, traducir = false)
                    paso("+", "Más rápido", 0.1f)
                }
            }
        }
    }
}

// ---------------- La letra ----------------

/** Tamaño, renglones y letra de la prosa sin salir de donde estás; lo demás, en Apariencia. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MenuLetra(abierto: Boolean, alCerrar: () -> Unit, alApariencia: () -> Unit) {
    val a = app()
    val p = nord
    val prefs by a.preferencias.prefs.collectAsState()
    DropdownMenu(abierto, alCerrar) {
        Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            @Composable fun paso(nombre: String, valor: String, menos: () -> Unit, mas: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nombre, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
                TeclaPc("−", alPulsar = menos)
                Text(valor, style = Tipo.diminuto, color = p.texto, traducir = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(48.dp))
                TeclaPc("+", alPulsar = mas)
            }
            paso("Tamaño", "${prefs.tamano.toInt()}", { a.preferencias.cambiar { it.copy(tamano = (it.tamano - 1).coerceAtLeast(12f)) } }, { a.preferencias.cambiar { it.copy(tamano = (it.tamano + 1).coerceAtMost(28f)) } })
            paso("Interlineado", "%.1f".format(prefs.interlineado).replace('.', ','), { a.preferencias.cambiar { it.copy(interlineado = (it.interlineado - 0.1f).coerceAtLeast(1.2f)) } }, { a.preferencias.cambiar { it.copy(interlineado = (it.interlineado + 0.1f).coerceAtMost(2.4f)) } })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("literata", "lora", "garamond", "crimson", "spectral", "atkinson", "courier") + prefs.fuente).distinct().map { fuenteDe(it) }.forEach { f -> Chip(f.nombre, elegido(prefs.fuente == f.clave), traducir = false) { a.preferencias.cambiar { it.copy(fuente = f.clave) } } }
            }
            Boton("Todo sobre la apariencia", Modifier.fillMaxWidth(), pequeno = true) { alCerrar(); alApariencia() }
        }
    }
}

// ---------------- La ficha al lado ----------------

/** Una ficha en el panel de la derecha, con el capítulo a la vista. */
@Composable
internal fun FichaAlLado(pr: Proyecto, e: Entidad, alOtra: (String) -> Unit, alEscena: (String) -> Unit, alCompleta: () -> Unit, alCerrar: () -> Unit) {
    val a = app()
    val p = nord
    var pestana by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(8.dp).shadow(10.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x33000000), spotColor = Color(0x40000000)).clip(RoundedCornerShape(20.dp)).background(p.solido).sinFoco().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniaturaFicha(pr, e, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                TextoPropio(e.nombre, style = Tipo.subtitulo, color = p.texto, maxLines = 1)
                TextoPropio(t(e.rol.ifBlank { e.tipo.etiqueta }), style = Tipo.pequeno, color = p.tenue, maxLines = 1)
            }
            Pista("Cerrar", "Esc") { TeclaPc(icono = Iconos.cerrar, descripcion = "Cerrar", alPulsar = alCerrar) }
        }
        Spacer(Modifier.height(16.dp))
        Segmentado(listOf(t("Datos"), t("Vínculos"), t("Sale en")), pestana) { pestana = it }
        Spacer(Modifier.height(12.dp))
        val salen by produceState<List<String>?>(null, e, pr.capitulos) { value = withContext(Dispatchers.IO) { pr.escenasOrdenadas().map { it.third.id }.filter { id -> Menciones.en(a.repo.texto(id), listOf(e)).isNotEmpty() } } }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(key(pestana, e.id) { rememberScrollState() }), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (pestana) {
                0 -> DatosDeFicha(pr, e)
                1 -> {
                    val v = pr.relacionesDe(e.id).mapNotNull { r -> pr.entidad(if (r.a == e.id) r.b else r.a)?.let { r to it } }
                    if (v.isEmpty()) Text("Todavía no tiene vínculos.", style = Tipo.pequeno, color = p.tenue)
                    v.forEach { (r, o) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { alOtra(o.id) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            MiniaturaFicha(pr, o, 32.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                TextoPropio(o.nombre, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                                Text(if (r.a == e.id) "${t(r.tipo)} →" else "← ${t(r.tipo)}", style = Tipo.pequeno, color = p.tenue, traducir = false, maxLines = 1)
                            }
                        }
                    }
                }
                else -> {
                    if (salen?.isEmpty() == true) Text("No sale en ningún capítulo.", style = Tipo.pequeno, color = p.tenue)
                    salen.orEmpty().forEach { id -> TextoPropio(tituloHoja(pr, id), style = Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { alEscena(id) }.padding(horizontal = 8.dp, vertical = 10.dp)) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Boton("Ficha completa", Modifier.fillMaxWidth(), icono = Iconos.derecha, pequeno = true, alPulsar = alCompleta)
    }
}

// ---------------- Abajo ----------------

/** La franja bajo la hoja: datos del texto y lo que toca según el cursor. De alto fijo. */
@Composable
internal fun FranjaPc(contenido: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().sinFoco().height(44.dp).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = contenido)
}

/** Etiquetas en un solo renglón: la que no cabe entera no sale. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnRenglon(modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), maxLines = 1) { contenido() }
}

/** La barra de escribir del PC: cada botón dice su nombre y su tecla, y ninguno le quita el teclado a la hoja. */
@Composable
internal fun BarraPc(
    alDeshacer: (() -> Unit)?, alRehacer: (() -> Unit)?, alNegrita: () -> Unit, alCursiva: () -> Unit, alRaya: () -> Unit, insertar: List<Opcion>,
    buscando: Boolean, alBuscar: () -> Unit, conFicha: Boolean, alFicha: () -> Unit, seguir: Boolean, alLeer: () -> Unit, alApariencia: () -> Unit,
) {
    val p = nord
    var menu by remember { mutableStateOf(false) }
    var letra by remember { mutableStateOf(false) }
    @Composable fun raya() = Box(Modifier.padding(horizontal = 5.dp).size(1.dp, 22.dp).background(p.linea))
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().sinFoco().padding(top = 2.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
        // Si no cabe entera se quitan letreros, nunca botones.
        val corta = maxWidth < 600.dp
        Row(
            Modifier.shadow(8.dp, CircleShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000)).clip(CircleShape).background(p.vidrio).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Pista("Deshacer", "Ctrl Z") { TeclaPc(icono = Iconos.deshacer, descripcion = "Deshacer", disponible = alDeshacer != null) { alDeshacer?.invoke() } }
            Pista("Rehacer", "Ctrl Mayús Z") { TeclaPc(icono = Iconos.rehacer, descripcion = "Rehacer", disponible = alRehacer != null) { alRehacer?.invoke() } }
            raya()
            Pista("Negrita", "Ctrl B") { TeclaPc("N", negrita = true, alPulsar = alNegrita) }
            Pista("Cursiva", "Ctrl I") { TeclaPc("C", cursiva = true, alPulsar = alCursiva) }
            Pista("Raya de diálogo", "Ctrl Mayús -") { TeclaPc(if (corta) "—" else "— Diálogo", alPulsar = alRaya) }
            raya()
            Box {
                TeclaPc(if (corta) "" else "Insertar", icono = Iconos.mas, activa = menu, descripcion = if (corta) "Insertar" else null) { menu = true }
                DropdownMenu(menu, { menu = false }) { FilasDeMenu(insertar) { menu = false } }
            }
            Pista("Buscar y reemplazar", "Ctrl F") { TeclaPc(icono = Iconos.buscar, descripcion = "Buscar y reemplazar", activa = buscando, alPulsar = alBuscar) }
            Pista("Ver una ficha") { TeclaPc(icono = Iconos.mundo, descripcion = "Ver una ficha", activa = conFicha, alPulsar = alFicha) }
            Pista(if (seguir) "Seguir leyendo" else "Leer en voz alta") { TeclaPc(icono = Iconos.reproducir, descripcion = "Leer en voz alta", activa = seguir, alPulsar = alLeer) }
            Box {
                Pista("Letra y tamaño") { TeclaPc("Aa", activa = letra) { letra = true } }
                MenuLetra(letra, { letra = false }, alApariencia)
            }
        }
    }
}

/** El título grande de la hoja. Un clic lo cambia ahí mismo, sin ir al Manuscrito. */
@Composable
internal fun TituloDeHoja(pr: Proyecto, escenaId: String) {
    val a = app()
    val p = nord
    var editar by remember(escenaId) { mutableStateOf(false) }
    val c = pr.capituloDe(escenaId)
    val titulo = tituloHoja(pr, escenaId)
    Box(Modifier.padding(bottom = 14.dp)) {
        Pista("Cambiar el título", sobre = true) {
            // El fondo al pasar el ratón sale por los lados, y la letra sigue alineada con el texto.
            TextoPropio(titulo, style = Tipo.titulo, color = p.texto, modifier = Modifier.offset(x = (-12).dp).sinFoco().clip(RoundedCornerShape(12.dp)).clickable { editar = true }.padding(horizontal = 12.dp, vertical = 3.dp))
        }
    }
    if (editar) DialogoTexto(t("Cambiar el título"), titulo, alCerrar = { editar = false }) { nuevo ->
        if (c != null && c.escenas.size == 1) a.repo.renombrarCapitulo(c.id, nuevo) else a.repo.editarEscena(escenaId) { it.copy(titulo = nuevo) }
        editar = false
    }
}
