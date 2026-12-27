package com.saerling.codice.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import com.saerling.codice.datos.Posiciones
import com.saerling.codice.estilo.Menciones
import com.saerling.codice.util.Busqueda
import com.saerling.codice.util.Cambio
import com.saerling.codice.util.Historial
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.Aviso
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.NotaMargen
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.estilo.AnalizadorEstilo
import com.saerling.codice.estilo.Analisis
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.estilo.FuenteHablante
import com.saerling.codice.estilo.LineaDialogo
import com.saerling.codice.estilo.Marca
import com.saerling.codice.estilo.TipoMarca
import com.saerling.codice.estilo.ErrorRaya
import com.saerling.codice.estilo.Rayas
import com.saerling.codice.estilo.VozAlta
import com.saerling.codice.formato.Marcado
import com.saerling.codice.util.Corrector
import com.saerling.codice.util.Error
import com.saerling.codice.util.Texto
import com.saerling.codice.util.Voz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PantallaEditor(nav: Navegador, escenaId: String, buscar: String = "") {
    // Cada escena, su propio editor: si se reutilizara, al pasar de una a otra se guardaría el texto de la nueva en la anterior.
    key(escenaId) { EditorEscena(nav, escenaId, buscar) }
}

/** El editor abierto, para guardar lo último que se tecleó antes de salir, sincronizar o perder la ventana. */
object EditorAbierto {
    @Volatile var guardar: (() -> Unit)? = null
    /** Pausa la lectura en voz alta al salir de la app. */
    @Volatile var callar: (() -> Unit)? = null
    /** Otras pantallas con texto a medio guardar (las fichas). */
    val pendientes = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun guardarTodo() { guardar?.invoke(); pendientes.forEach { it() } }
    /** Con el modo foco, en pantallas anchas también se esconden los paneles de los lados. */
    var enFoco by mutableStateOf(false)
    /** En el PC, la ficha abierta en el panel de la derecha (vacío, ninguna) y si ese panel está a la vista. */
    var ficha by mutableStateOf("")
    var hayPanel by mutableStateOf(false)
    /** Los atajos de la hoja cuando el teclado lo tiene otra cosa o nadie. */
    var tecla: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null
    /** Ir a un punto de una escena con su búsqueda puesta, aunque ya esté abierta al lado (pantallas anchas). */
    class Pedido(val escenaId: String, val consulta: String, val ini: Int, val fin: Int)
    var pedido by mutableStateOf<Pedido?>(null)
}

/** El historial de deshacer de las últimas escenas, mientras la app siga viva: salir y volver no lo pierde. */
private object Deshacer {
    private val abiertos = LinkedHashMap<String, Historial>()
    fun de(clave: String, texto: String): Historial {
        val h = abiertos.remove(clave) ?: Historial(texto)
        abiertos[clave] = h
        // Cambió por fuera (una versión restaurada, un reemplazo en todo el libro): eso también se puede deshacer.
        if (h.texto != texto) Cambio.entre(h.texto, texto).pos.let { h.registrar(texto, it..it, it..it, suelto = true) }
        while (abiertos.size > 12) abiertos.remove(abiertos.keys.first())
        return h
    }
}

/** La nota que se está escribiendo no se pierde al girar el teléfono. */
private val NOTA_GUARDADA = androidx.compose.runtime.saveable.listSaver<NotaMargen?, Any>(
    save = { n -> if (n == null) emptyList() else listOf(n.id, n.texto, n.cita, n.pos) },
    restore = { l -> if (l.isEmpty()) null else NotaMargen(l[0] as String, l[1] as String, l[2] as String, l[3] as Int) },
)

@Composable
private fun EditorEscena(nav: Navegador, escenaId: String, buscar: String) {
    val a = app()
    // El proyecto con el que se abrió: si se cambia de proyecto, lo pendiente se guarda en el suyo.
    val repo = remember { a.repo }
    val p = nord
    val ctx = LocalContext.current
    val pr by a.repo.proyecto.collectAsState()
    val prefs by a.preferencias.prefs.collectAsState()
    val tarea by a.musa.tarea.collectAsState()
    val sprint by a.sprint.collectAsState()
    val escena = pr.escena(escenaId)
    if (escena == null) { Vacio("Esta escena ya no existe."); return }
    val ia = !pr.ajustes.iaApagada

    // Se vuelve al punto exacto: el cursor y lo que estaba a la vista.
    val clave = remember { "${repo.base.name}/$escenaId" }
    val lugar = remember { a.posiciones.de(clave) }
    var valor by remember(escenaId) { mutableStateOf(repo.texto(escenaId).let { TextFieldValue(it, TextRange((lugar?.ini ?: 0).coerceIn(0, it.length), (lugar?.fin ?: 0).coerceIn(0, it.length))) }) }
    val historial = remember { Deshacer.de(clave, valor.text) }
    var pasos by remember { mutableIntStateOf(0) }
    var palabras by remember { mutableIntStateOf(Texto.contarPalabras(valor.text)) }
    val alcance = rememberCoroutineScope()
    val desplaza = remember { ScrollState(0) }
    val trazado = remember { arrayOfNulls<Trazo>(1) }
    /** Dónde empieza el texto dentro de la hoja (x, y), sin contar lo desplazado. */
    val sitioCampo = remember { floatArrayOf(0f, 0f) }
    var anchoCampo by remember { mutableIntStateOf(0) }
    var guardado by remember { mutableStateOf(true) }
    /** El botón del ratón está apretado sobre la hoja: ni se mueve la página ni sale la barrita hasta soltarlo. */
    var apretado by remember { mutableStateOf(false) }
    val soltado = remember { longArrayOf(0) }
    /** Dónde se apretó y dónde va el ratón en la hoja a la vista, para que corra al marcar más allá del borde. */
    val desde = remember { arrayOf(Offset.Zero) }
    val dedo = remember { arrayOf(Offset.Zero) }
    val altoHoja = remember { floatArrayOf(0f) }
    val enBarra = remember { booleanArrayOf(false) }
    /** Sube cuando el teclado escribe o mueve el cursor: la página lo sigue. */
    var seguir by remember { mutableIntStateOf(0) }
    var trazo by remember { mutableStateOf(false) }
    var enSuSitio by remember { mutableStateOf(lugar == null || lugar.arriba == 0) }
    val analizador = remember(pr.ajustes.muletillas) { AnalizadorEstilo(pr.ajustes.muletillas) }
    var analisis by remember { mutableStateOf(Analisis.VACIO) }
    var foco by rememberSaveable { mutableStateOf(false) }
    var citaElegida by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(foco) { EditorAbierto.enFoco = foco }
    val devolver = Pc.devolverFoco
    val devueltoAntes = remember { devolver }
    DisposableEffect(Unit) { onDispose { EditorAbierto.enFoco = false } }
    var verAvisos by remember { mutableStateOf(!ES_PC) }
    var isla by remember { mutableStateOf(false) }
    var menciones by remember { mutableStateOf<List<Pair<IntRange, String>>>(emptyList()) }
    /** El nombre bajo el ratón y si ya lleva ahí lo bastante para enseñar su tarjeta. */
    var bajoRaton by remember { mutableStateOf<Pair<IntRange, String>?>(null) }
    var tarjeta by remember { mutableStateOf<Pair<IntRange, String>?>(null) }
    var menuMusa by remember { mutableStateOf(false) }
    var mano by remember { mutableStateOf(false) }
    var ultimaMano by remember { mutableStateOf<IntRange?>(null) }
    var dialogos by remember { mutableStateOf<List<LineaDialogo>>(emptyList()) }
    var verDialogos by remember { mutableStateOf(false) }
    var elegirHablante by remember { mutableStateOf<LineaDialogo?>(null) }
    var elegirPov by remember { mutableStateOf(false) }
    var errores by remember { mutableStateOf<List<Error>>(emptyList()) }
    var conFoco by rememberSaveable { mutableStateOf(false) }
    val teniaFoco = remember { conFoco }
    var ficha by rememberSaveable { mutableStateOf("") }
    var buscando by rememberSaveable { mutableStateOf(buscar.isNotEmpty()) }
    var consulta by rememberSaveable { mutableStateOf(buscar) }
    var nuevo by rememberSaveable { mutableStateOf("") }
    var opciones by remember { mutableStateOf(Busqueda.Opciones()) }
    // Lo último que se leyó o guardó en disco: así se nota si la sincronización trajo otro texto con el editor abierto.
    val enDisco = remember(escenaId) { arrayOf(valor.text) }
    val corrector = remember { Corrector(ctx) }
    // Notas al margen: dónde está ahora cada una. Corren con el texto y se anotan al guardar.
    var sitios by remember { mutableStateOf(escena.notas.filter { !it.borrada }.mapNotNull { n -> n.sitio(valor.text)?.let { n.id to it } }.toMap()) }
    var notaAbierta by rememberSaveable { mutableStateOf("") }
    /** La que se está escribiendo; con id vacío, una nueva. */
    var editarNota by rememberSaveable(stateSaver = NOTA_GUARDADA) { mutableStateOf<NotaMargen?>(null) }
    var rayas by remember { mutableStateOf<List<ErrorRaya>>(emptyList()) }
    /** El cursor se puso con un toque y no tecleando: solo entonces se ofrecen sinónimos. */
    var tocado by remember { mutableStateOf(false) }
    var verSinonimos by remember { mutableStateOf<IntRange?>(null) }
    var frases by remember { mutableStateOf<List<VozAlta.Frase>>(emptyList()) }
    var suena by remember { mutableIntStateOf(-1) }
    var sonando by remember { mutableStateOf(false) }
    val voz = remember {
        Voz(ctx, { i -> suena = i; sonando = true }, { frases = emptyList(); suena = -1; sonando = false }, { m -> frases = emptyList(); suena = -1; sonando = false; a.avisarYa(m) }, { sonando = false })
    }
    val personajes = pr.personajes()
    val ignorar = remember(pr.entidades, prefs.diccionario) {
        (pr.entidades.flatMap { it.nombres }.flatMap { n -> Texto.palabra.findAll(n).map { it.value }.toList() } + prefs.diccionario).map { Texto.normalizar(it) }.toSet()
    }
    val fuente = fuenteDe(prefs.fuente)
    val estiloProsa = Tipo.prosa.copy(
        fontFamily = fuente.familia, fontSize = prefs.tamano.sp, lineHeight = (prefs.tamano * prefs.interlineado).sp, color = p.tinta,
        // En el PC la sangría la pone Resaltado, párrafo por párrafo: esta solo alcanza al primero.
        textIndent = if (prefs.sangria && !ES_PC) TextIndent(firstLine = (prefs.tamano * 1.15f).sp) else TextIndent.None,
        // Con el renglón centrado, lo resaltado abraza la letra en vez de subirse al de arriba.
        lineHeightStyle = if (ES_PC) androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None) else Tipo.prosa.lineHeightStyle,
    )

    val leerLuego = remember { booleanArrayOf(false) }
    /** Lo marcado se corre con el texto mientras llega el análisis nuevo: así ni parpadea ni apunta a otra palabra. */
    fun correr(c: Cambio, nuevo: String) {
        errores = errores.mapNotNull { e -> c.mover(e.inicio, e.fin)?.let { (i, f) -> e.copy(inicio = i, fin = f) } }
        analisis = analisis.copy(marcas = analisis.marcas.mapNotNull { m -> c.mover(m.inicio, m.fin)?.let { (i, f) -> m.copy(inicio = i, fin = f) } })
        val d = c.puesto.length - c.quitado.length
        dialogos = dialogos.mapNotNull { l ->
            if (c.pos in l.inicio..l.fin && c.pos + c.quitado.length <= l.fin && '\n' !in c.puesto) l.copy(fin = l.fin + d)
            else c.mover(l.inicio, l.fin)?.let { (i, f) -> l.copy(inicio = i, fin = f) }
        }
        val suyas = repo.actual.escena(escenaId)?.notas.orEmpty().associateBy { it.id }
        sitios = sitios.mapNotNull { (id, r) -> NotaMargen.seguir(suyas[id], r, c, nuevo)?.let { id to it } }.toMap()
        rayas = rayas.mapNotNull { e -> c.mover(e.ini, e.fin)?.let { (i, f) -> e.copy(ini = i, fin = f) } }
        verSinonimos = null
        // Al cambiar algo mientras se lee, la voz espera; al seguir, retoma desde el cursor.
        if (frases.isNotEmpty()) { voz.parar(); sonando = false; frases = emptyList(); leerLuego[0] = true }
        menciones = menciones.mapNotNull { (m, id) -> c.mover(m.first, m.last + 1)?.let { (i, f) -> (i until f) to id } }
        ultimaMano = ultimaMano?.let { m -> c.mover(m.first, m.last + 1)?.let { (i, f) -> i until f } }
        pasos++
    }
    /** Todo cambio del texto pasa por aquí. [suelto]: se deshace solo, sin juntarse con lo tecleado. */
    fun poner(n: TextFieldValue, suelto: Boolean = false) {
        tocado = n.text == valor.text && (n.selection != valor.selection || tocado)
        if (n.text != valor.text) { guardado = false; tarjeta = null }
        if (n.text != valor.text || n.selection != valor.selection && !apretado && System.currentTimeMillis() - soltado[0] > 200) seguir++
        if (n.text != valor.text) correr(historial.registrar(n.text, valor.selection.start..valor.selection.end, n.selection.start..n.selection.end, suelto = suelto), n.text)
        valor = n
    }
    /** Lleva a la vista un punto del texto. */
    fun mostrar(pos: Int, siempre: Boolean = false) {
        alcance.launch {
            withFrameNanos { }
            val tr = trazado[0] ?: return@launch
            val y = sitioCampo[1] + tr.arriba(pos)
            val aLaVista = y >= desplaza.value && sitioCampo[1] + tr.abajo(pos) <= desplaza.value + desplaza.viewportSize
            if (siempre || !aLaVista) desplaza.animateScrollTo((y - desplaza.viewportSize / 3).toInt().coerceAtLeast(0))
        }
    }
    fun volverA(e: Historial.Estado?) {
        if (e == null) return
        repo.trasladarDialogos(escenaId, valor.text, e.texto) // quién habla, asignado a mano, vuelve con su línea
        guardado = false
        correr(Cambio.entre(valor.text, e.texto), e.texto)
        valor = TextFieldValue(e.texto, TextRange(e.ini, e.fin))
        mostrar(e.ini)
    }
    val insertarImagen = rememberElegirImagen { bytes -> poner(insertar(valor, "\n![](${a.repo.guardarImagen(bytes)})\n"), suelto = true) }

    LaunchedEffect(escenaId) { a.repo.abrirEscena(escenaId) }
    val cursor0 = remember { FocusRequester() }
    LaunchedEffect(devolver) { if (devolver != devueltoAntes && !buscando) runCatching { cursor0.requestFocus() } }
    // Al cerrar la búsqueda, una nota o una ficha se sigue escribiendo donde estabas.
    if (ES_PC) {
        val encima = buscando || notaAbierta.isNotEmpty() || ficha.isNotEmpty() || EditorAbierto.ficha.isNotEmpty()
        var hubo by remember { mutableStateOf(false) }
        LaunchedEffect(encima) { if (encima) hubo = true else if (hubo) runCatching { cursor0.requestFocus() } }
    }
    LaunchedEffect(Unit) {
        if (lugar != null && !enSuSitio) {
            snapshotFlow { trazo && desplaza.maxValue != Int.MAX_VALUE }.first { it }
            trazado[0]?.let { tr -> desplaza.scrollTo((sitioCampo[1] + tr.arriba(lugar.arriba)).toInt()) }
            enSuSitio = true
        }
        // Si estabas escribiendo al girar, sigues escribiendo. En el PC, siempre.
        if (ES_PC && !buscando) delay(250)
        if (ES_PC && !buscando || teniaFoco) runCatching { cursor0.requestFocus() }
    }
    LaunchedEffect(valor.text) { delay(200); palabras = withContext(Dispatchers.Default) { Texto.contarPalabras(valor.text) } }
    LaunchedEffect(valor.text, analizador) {
        delay(250)
        analisis = withContext(Dispatchers.Default) { analizador.analizar(valor.text) }
    }
    LaunchedEffect(valor.text, personajes, escena.dialogos) {
        delay(300)
        dialogos = withContext(Dispatchers.Default) { Dialogos.analizar(valor.text, personajes, escena.dialogos) }
    }
    LaunchedEffect(valor.text, prefs.corrector, ignorar) {
        if (!prefs.corrector) { errores = emptyList(); return@LaunchedEffect }
        delay(1200)
        errores = runCatching { corrector.revisar(valor.text, ignorar) }.getOrDefault(emptyList())
    }
    LaunchedEffect(valor.text, prefs.rayas) {
        if (!prefs.rayas) { rayas = emptyList(); return@LaunchedEffect }
        // Mientras se teclea un diálogo la raya parece mal puesta: se espera a que pares.
        delay(1400)
        rayas = withContext(Dispatchers.Default) { Rayas.revisar(valor.text) }
    }
    // Una nota que perdió su trozo lo recupera si vuelve (al deshacer), y las que llegan de otro equipo se colocan.
    LaunchedEffect(valor.text, escena.notas) {
        delay(300)
        val vivas = escena.notas.filter { !it.borrada }
        sitios = vivas.mapNotNull { n -> (sitios[n.id] ?: n.sitio(valor.text))?.let { n.id to it } }.toMap()
    }
    // Los nombres de tu mundo que se subrayan: se corren con el texto y se buscan otra vez cuando paras un momento.
    if (ES_PC) LaunchedEffect(valor.text, pr.entidades) {
        delay(250)
        menciones = withContext(Dispatchers.Default) { Menciones.todas(valor.text, pr.entidades) }
    }
    fun anotarSitios(texto: String) {
        // Un trozo que se va borrando letra a letra conserva su cita entera: así vuelve a encontrarse al deshacer.
        fun puesta(n: NotaMargen): NotaMargen {
            val r = sitios[n.id]?.takeIf { it.last < texto.length } ?: return n
            val cita = texto.substring(r.first, r.last + 1)
            return if (cita.length * 2 < n.cita.length) n else n.copy(pos = r.first, cita = cita)
        }
        val e = repo.actual.escena(escenaId) ?: return
        if (e.notas.any { puesta(it) != it }) repo.editarEscena(escenaId) { x -> x.copy(notas = x.notas.map { puesta(it) }) }
    }
    LaunchedEffect(valor.text) {
        delay(900)
        repo.guardarTexto(escenaId, valor.text)
        enDisco[0] = valor.text
        guardado = true
        anotarSitios(valor.text)
    }
    LaunchedEffect(pr.modificado, escena.modificada) {
        val disco = repo.texto(escenaId)
        if (disco == enDisco[0]) return@LaunchedEffect
        if (disco != valor.text) {
            if (valor.text == enDisco[0]) poner(TextFieldValue(disco, TextRange(valor.selection.start.coerceAtMost(disco.length))), suelto = true)
            else repo.guardarVersion(escenaId, "conflicto de sincronizacion", disco)
        }
        enDisco[0] = disco
    }
    DisposableEffect(escenaId) {
        val guardar = {
            // Primero el texto; el sitio es lo de menos.
            val ahora = valor.text
            if (ahora != enDisco[0]) { repo.guardarTexto(escenaId, ahora); enDisco[0] = ahora; runCatching { anotarSitios(ahora) } }
            if (enSuSitio) runCatching {
                val s = desplaza.value - sitioCampo[1]
                val arriba = trazado[0]?.takeIf { s > 0 }?.let { it.inicioDeLinea(it.tr.getLineForVerticalPosition(s + 1)) } ?: 0
                a.posiciones.poner(clave, Posiciones.Lugar(valor.selection.start, valor.selection.end, arriba))
            }
            Unit
        }
        EditorAbierto.guardar = guardar
        val callar = { if (sonando) { voz.parar(); sonando = false } }
        EditorAbierto.callar = callar
        onDispose { guardar(); if (EditorAbierto.guardar === guardar) EditorAbierto.guardar = null; if (EditorAbierto.callar === callar) EditorAbierto.callar = null; corrector.cerrar(); voz.cerrar() }
    }

    val avisos = if (ia) pr.avisosAbiertos.filter { it.escenaId == escenaId } else emptyList()
    val rangosAviso = remember(avisos, valor.text) { rangosDeAvisos(avisos, pr.hechos.filter { it.escenaId == escenaId }.map { it.texto to it.cita }, valor.text) }
    val colores = remember(dialogos, pr.entidades, prefs.colorDialogos, p) {
        if (!prefs.colorDialogos) emptyList() else dialogos.mapNotNull { l -> l.hablanteId?.let { id -> (l.inicio until l.fin) to lerp(p.tinta, colorDe(pr.entidad(id), p), 0.55f) } }
    }
    val hallados = remember(valor.text, consulta, opciones, buscando) { if (buscando) Busqueda.buscar(valor.text, consulta, opciones) else emptyList() }
    val cual = hallados.indexOfFirst { it.first == valor.selection.min && it.last + 1 == valor.selection.max }
    val densidad = LocalDensity.current
    val medidor = rememberTextMeasurer(cacheSize = 0)
    // Cuánto mide un renglón centrado (un corte de escena): se mide una vez cada uno.
    val medidos = remember(estiloProsa, densidad) { HashMap<String, Float>() }
    val sangrias = if (!ES_PC) null else remember(estiloProsa, densidad, anchoCampo, prefs.sangria) {
        PonerSangrias(if (prefs.sangria) prefs.tamano * 1.15f else 0f, anchoCampo, densidad) { s, st -> medidos.getOrPut(s) { medidor.measure(AnnotatedString(s), estiloProsa.merge(st), softWrap = false).size.width.toFloat() } }
    }
    val transformacion = remember(analisis, rangosAviso, colores, errores, hallados, cual, sitios, escena.notas, frases, suena, rayas, sangrias, p) {
        val notadas = escena.notas.filter { !it.borrada && !it.hecha }.mapNotNull { sitios[it.id] }
        Resaltado(analisis.marcas, rangosAviso, colores, errores, hallados, cual, notadas, frases.getOrNull(suena)?.let { it.ini until it.fin }, rayas.map { it.ini until maxOf(it.fin, it.ini + 1) }, sangrias, p)
    }
    val cursor = valor.selection.start
    val errorEnCursor = errores.firstOrNull { cursor in it.inicio..it.fin }
    val dialogoEnCursor = dialogos.firstOrNull { cursor in it.inicio..it.fin }
    val fichaEnCursor = remember(valor.text, cursor, pr.entidades, conFoco) { if (conFoco) Menciones.enCursor(valor.text, cursor, pr.entidades) else null }
    val pov = povDe(pr, escena)
    val notaEnCursor = escena.notas.firstOrNull { n -> !n.borrada && !n.hecha && sitios[n.id]?.let { cursor in it.first..it.last + 1 } == true }
    val rayaEnCursor = rayas.firstOrNull { cursor in it.ini..maxOf(it.fin, it.ini + 1) }
    val palabraTocada = if (tocado && conFoco) (if (valor.selection.collapsed) palabraEn(valor.text, cursor) else trozoPara(valor.text, valor.selection.min, valor.selection.max)?.takeIf { r -> r.last - r.first < 40 && (r.first..r.last).none { valor.text[it].isWhitespace() } }) else null
    val palabraDicha = palabraTocada?.let { valor.text.substring(it.first, it.last + 1) }.orEmpty()
    val sinonimos by produceState<Pair<String, List<List<String>>>>("" to emptyList(), palabraDicha) {
        val w = palabraDicha
        value = w to emptyList()
        if (w.length > 2) { delay(120); value = w to corrector.sinonimos(w) }
    }

    LaunchedEffect(palabraTocada) { if (verSinonimos != palabraTocada) verSinonimos = null }

    fun leer(desde: Int) {
        val lista = VozAlta.frases(valor.text)
        if (lista.isEmpty()) { a.avisarYa("No hay nada que leer."); return }
        leerLuego[0] = false
        frases = lista
        suena = desde.coerceIn(0, lista.lastIndex); sonando = true
        voz.leer(lista.map { it.dicha }, suena, prefs.velocidadVoz)
    }
    LaunchedEffect(suena) { frases.getOrNull(suena)?.let { mostrar(it.ini) } }
    fun guardarNota(n: NotaMargen, texto: String) {
        val ahora = System.currentTimeMillis()
        if (n.id.isEmpty()) {
            val nueva = n.copy(id = Texto.nuevoId(), texto = texto, creada = ahora, cambiada = ahora)
            nueva.sitio(valor.text)?.let { sitios = sitios + (nueva.id to it) }
            repo.editarEscena(escenaId) { it.copy(notas = it.notas + nueva) }
            if (ES_PC) valor = valor.copy(selection = TextRange(valor.selection.max)) // si sigues escribiendo, no se borra lo marcado
        } else repo.editarEscena(escenaId) { e -> e.copy(notas = e.notas.map { if (it.id == n.id) it.copy(texto = texto, cambiada = ahora) else it }) }
    }
    fun cambiarNota(id: String, f: (NotaMargen) -> NotaMargen) = repo.editarEscena(escenaId) { e -> e.copy(notas = e.notas.map { if (it.id == id) f(it).copy(cambiada = System.currentTimeMillis()) else it }) }
    fun nuevaNota() {
        val r = trozoPara(valor.text, valor.selection.min, valor.selection.max)
        editarNota = NotaMargen("", "", r?.let { valor.text.substring(it.first, it.last + 1) }.orEmpty(), r?.first ?: 0)
    }
    // La página sigue al cursor cuando escribes o te mueves con el teclado, con dos renglones de aire; la rueda no la mueve.
    LaunchedEffect(seguir) {
        if (!ES_PC || seguir == 0 || prefs.maquina || !conFoco) return@LaunchedEffect
        withFrameNanos { }
        val tr = trazado[0] ?: return@LaunchedEffect
        val pos = valor.selection.end
        val arriba = sitioCampo[1] + tr.arriba(pos); val abajo = sitioCampo[1] + tr.abajo(pos)
        val aire = (abajo - arriba) * 2
        val y = when {
            abajo + aire > desplaza.value + desplaza.viewportSize -> abajo + aire - desplaza.viewportSize
            arriba - aire / 2 < desplaza.value -> if (pos == 0) 0f else arriba - aire / 2
            else -> return@LaunchedEffect
        }.toInt().coerceIn(0, desplaza.maxValue)
        // Un renglón, suave; un salto grande (pegar, Ctrl+Fin), de una vez casi.
        desplaza.animateScrollTo(y, if (kotlin.math.abs(y - desplaza.value) < desplaza.viewportSize) spring(1f, 700f) else tween(120))
    }
    // Máquina de escribir: la línea del cursor se queda a media altura, y el papel sube.
    LaunchedEffect(valor.selection, prefs.maquina, conFoco) {
        if (!prefs.maquina || !conFoco || !enSuSitio || !valor.selection.collapsed) return@LaunchedEffect
        withFrameNanos { }
        val tr = trazado[0] ?: return@LaunchedEffect
        val y = sitioCampo[1] + tr.arriba(valor.selection.end)
        desplaza.animateScrollTo((y - desplaza.viewportSize * 0.42f).toInt().coerceAtLeast(0), tween(140))
    }

    fun irA(r: IntRange) { valor = valor.copy(selection = TextRange(r.first, r.last + 1)); mostrar(r.first, siempre = true) }
    fun siguiente() { (hallados.firstOrNull { it.first > valor.selection.min || cual < 0 && it.first == valor.selection.min } ?: hallados.firstOrNull())?.let { irA(it) } }
    fun anterior() { (hallados.lastOrNull { it.first < valor.selection.min } ?: hallados.lastOrNull())?.let { irA(it) } }
    fun abrirBusqueda() {
        val elegidoAhora = valor.text.substring(valor.selection.min, valor.selection.max)
        if (elegidoAhora.isNotBlank() && elegidoAhora.length < 60 && '\n' !in elegidoAhora) consulta = elegidoAhora
        buscando = true
    }
    BackHandler(enabled = ES_PC && foco) { foco = false }
    BackHandler(enabled = buscando) { buscando = false }
    if (ES_PC) {
        LaunchedEffect(bajoRaton) { tarjeta = null; if (bajoRaton != null) { delay(450); tarjeta = bajoRaton } }
        LaunchedEffect(Unit) { snapshotFlow { desplaza.value }.collect { bajoRaton = null } }
    }
    /** La ficha de un nombre de la hoja: al lado si hay panel; si no, encima. */
    fun abrirFicha(id: String) { tarjeta = null; bajoRaton = null; if (EditorAbierto.hayPanel && !foco) EditorAbierto.ficha = id else ficha = id }
    fun relacionar() { citaElegida = valor.text.substring(valor.selection.min, valor.selection.max).trim().take(200) }
    fun marcar(marca: String) = poner(if (ES_PC) alternarMarca(valor, marca) else envolver(valor, marca, marca), suelto = true)
    fun leerDesdeAqui() = leer(VozAlta.desde(VozAlta.frases(valor.text), valor.selection.min))
    fun cambiarVelocidad(v: Float) { a.preferencias.cambiar { it.copy(velocidadVoz = v) }; if (sonando) voz.leer(frases.map { it.dicha }, suena, v) }
    fun alAtajo(e: androidx.compose.ui.input.key.KeyEvent) = atajoEditor(
        e, { x, y -> if (x == y) marcar(x) else poner(envolver(valor, x, y), suelto = true) }, { foco = !foco }, { volverA(historial.deshacer()) }, { volverA(historial.rehacer()) }, { abrirBusqueda() },
        { fin, sel -> val x = if (fin) valor.text.length else 0; valor = valor.copy(selection = TextRange(if (sel) valor.selection.start else x, x)); mostrar(x, siempre = true) },
    ) { a.repo.guardarTexto(escenaId, valor.text); enDisco[0] = valor.text; guardado = true; a.repo.guardarAhora(); a.avisarYa("Guardado.") }
    if (ES_PC) {
        val atajo by androidx.compose.runtime.rememberUpdatedState<(androidx.compose.ui.input.key.KeyEvent) -> Boolean> { e -> alAtajo(e).also { if (it && !buscando) runCatching { cursor0.requestFocus() } } }
        DisposableEffect(Unit) {
            val f = { e: androidx.compose.ui.input.key.KeyEvent -> atajo(e) }
            EditorAbierto.tecla = f
            onDispose { if (EditorAbierto.tecla === f) EditorAbierto.tecla = null }
        }
    }
    val pedido = EditorAbierto.pedido
    LaunchedEffect(pedido) {
        if (pedido == null || pedido.escenaId != escenaId) return@LaunchedEffect
        EditorAbierto.pedido = null
        if (pedido.fin > valor.text.length) return@LaunchedEffect
        consulta = pedido.consulta; buscando = true
        valor = valor.copy(selection = TextRange(pedido.ini, pedido.fin))
        snapshotFlow { enSuSitio && trazo }.first { it }
        mostrar(pedido.ini, siempre = true)
    }
    citaElegida?.let { cita ->
        DialogoVinculo(pr, null, cita, { citaElegida = null }) { r ->
            repo.guardarTexto(escenaId, valor.text)
            repo.guardarRelacion(r.copy(escena = escenaId, cita = cita))
            if (ES_PC) valor = valor.copy(selection = TextRange(valor.selection.max))
            citaElegida = null
            a.avisarYa("Vínculo guardado con ese fragmento.")
        }
    }
    var ultimoTodo by remember { mutableLongStateOf(0L) }
    /** Lo del botón de los tres puntos. */
    fun opcionesDeHoja(): List<Opcion> = listOf(
        Opcion(t("Buscar y reemplazar"), Iconos.buscar, "Ctrl F") { abrirBusqueda() },
        Opcion(t("Leer en voz alta"), Iconos.reproducir) { leer(VozAlta.desde(VozAlta.frases(valor.text), valor.selection.min)) },
        Opcion("${t("Notas al margen")}${escena.notasAbiertas.size.let { if (it > 0) " · $it" else "" }}", Iconos.nota) { notaAbierta = TODAS_LAS_NOTAS },
        Opcion(t("Leer esta escena"), Iconos.libro) { nav.ir(Ruta.Lectura(pr.historiaDe(escenaId)?.id.orEmpty(), escenaId)) },
        Opcion(t("Guardar versión"), Iconos.version) { a.repo.guardarTexto(escenaId, valor.text); a.repo.guardarVersion(escenaId, "a mano"); a.avisarYa("Versión guardada.") },
        Opcion(t("Versiones"), Iconos.reloj) { a.repo.guardarTexto(escenaId, valor.text); nav.ir(Ruta.Versiones(escenaId)) },
        Opcion(t("Diálogos de la escena"), Iconos.dialogo) { verDialogos = true },
        Opcion(t("Copiar para AO3"), Iconos.copiar) { a.repo.guardarTexto(escenaId, valor.text); Acciones.copiarEscenaParaAo3(a, escenaId) },
        Opcion(if (prefs.corrector) t("Apagar corrector") else t("Encender corrector"), Iconos.corrector) { a.preferencias.cambiar { it.copy(corrector = !it.corrector) } },
        Opcion(if (prefs.maquina) t("Dejar de fijar la línea") else t("Modo máquina de escribir"), Iconos.pluma) { a.preferencias.cambiar { it.copy(maquina = !it.maquina) } },
        *(if (rayas.isNotEmpty()) arrayOf(Opcion("${t("Arreglar las rayas de diálogo")} · ${rayas.size}", Iconos.dialogo) {
            val bien = Rayas.arreglar(valor.text)
            repo.trasladarDialogos(escenaId, valor.text, bien)
            poner(TextFieldValue(bien, TextRange(valor.selection.min.coerceAtMost(bien.length))), suelto = true)
            rayas = emptyList()
            a.avisarYa("Rayas arregladas. Con deshacer vuelve todo.")
        }) else emptyArray()),
        Opcion(t("Apariencia del texto"), Iconos.paleta) { nav.ir(Ruta.Apariencia) },
    )
    val islaEn = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val raiz = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val contenido = remember { arrayOfNulls<LayoutCoordinates>(1) }
    /** El nombre que hay justo bajo ese punto del texto. */
    fun nombreEn(o: Offset): Pair<IntRange, String>? {
        val tr = trazado[0] ?: return null
        val pos = tr.en(o)
        return menciones.firstOrNull { pos in it.first.first..it.first.last + 1 }?.takeIf { m -> tr.cajas(m.first).any { it.contains(o) } }
    }
    // Mira el ratón sin quitarle nada al campo: el nombre que toca, y el clic que abre su ficha.
    val raton = if (!ES_PC) Modifier else Modifier.pointerInput(Unit) {
        var bajo = Offset.Unspecified
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val o = ev.changes.first().position
                when (ev.type) {
                    PointerEventType.Move, PointerEventType.Enter -> if (ev.changes.none { it.pressed }) nombreEn(o).let { if (it != bajoRaton) bajoRaton = it }
                    PointerEventType.Exit -> bajoRaton = null
                    PointerEventType.Press -> { bajoRaton = null; bajo = if (ev.changes.first().pressed && !ev.changes.first().previousPressed) o else Offset.Unspecified }
                    PointerEventType.Release -> if (bajo != Offset.Unspecified && (o - bajo).getDistance() < 5f && valor.selection.collapsed) nombreEn(o)?.let { abrirFicha(it.second) }
                }
            }
        }
    }
    fun alEscribir(n: TextFieldValue) {
        val antes = valor
        val puesto = pegadoConFormato(ctx, antes, n)
        poner(puesto)
        Pegado.anotar(ctx, repo, escenaId, a.alcance, antes, puesto.text)
    }
    val entrada = remember {
        fun papeles() = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        EntradaFiel(valor, { valor }, { alEscribir(it) }, { papeles()?.setPrimaryClip(android.content.ClipData.newPlainText("Códice", it)) }, { papeles()?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() },
            { o -> trazado[0]?.let { tr -> tr.linea(o).let { l -> tr.inicioDeLinea(l) to finDeRenglon(tr, l) } } },
            { o, hacia, x -> trazado[0]?.let { tr -> renglonVecino(tr, o, hacia, x) } })
    }
    val campoDeTexto: @Composable () -> Unit = {
        val pintado = valor
        if (ES_PC) androidx.compose.runtime.SideEffect { entrada.alPintar(pintado) }
        BasicTextField(
            value = pintado,
            onValueChange = { n -> alEscribir(if (ES_PC) entrada.delCampo(n) else n) },
            onTextLayout = { Pc.alMedir?.invoke(it); trazado[0] = Trazo(it); if (!trazo) trazo = true },
            textStyle = estiloProsa,
            cursorBrush = SolidColor(p.acento),
            visualTransformation = transformacion,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.onPlaced { c -> contenido[0]?.takeIf { it.isAttached }?.localPositionOf(c, Offset.Zero)?.let { sitioCampo[0] = it.x; sitioCampo[1] = it.y } }.fillMaxWidth().padding(bottom = if (prefs.maquina) 320.dp else if (ES_PC) 96.dp else 40.dp).focusRequester(cursor0).onFocusChanged { conFoco = it.isFocused }.onPreviewKeyEvent { e ->
                alAtajo(e) || ES_PC && entrada.tecla(e)
            },
            decorationBox = { campo ->
                // El ancho entero: medido a lo justo, la sangría mandaba la última palabra al renglón de abajo.
                Box(if (ES_PC) Modifier.onSizeChanged { anchoCampo = it.width }.then(raton).subrayarNombres({ trazado[0] }, { menciones }, p.acento.copy(alpha = 0.36f)) else Modifier, propagateMinConstraints = true) {
                    val tr = trazado[0]
                    if (trazo && tr != null && !foco) escena.notas.filter { !it.borrada && !it.hecha }.forEach { n ->
                        val r = sitios[n.id] ?: return@forEach
                        if (r.first <= valor.text.length) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) { PuntoNota(tr.arriba(r.first).toInt()) { notaAbierta = n.id } }
                    }
                    if (valor.text.isEmpty()) Text("Empieza a escribir…", style = estiloProsa.copy(color = p.tenue, textIndent = if (prefs.sangria) TextIndent((prefs.tamano * 1.15f).sp) else TextIndent.None), modifier = Modifier.fillMaxWidth())
                    campo()
                }
            },
        )
    }
    val avisosDeHoja: @Composable () -> Unit = {
        if (tarea != null && ia) Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Orbe(14.dp, pensando = true); Spacer(Modifier.width(8.dp)); Text("$tarea…", style = Tipo.pequeno, color = p.tenue)
        }
        if (avisos.isNotEmpty() && !foco && !(ES_PC && EditorAbierto.hayPanel) && !Pc.margen) {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { verAvisos = !verAvisos }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("${avisos.size} ${if (avisos.size == 1) t("aviso") else t("avisos")} ${t("de la Musa")}", style = Tipo.pequeno, color = p.acento, traducir = false)
                Icon(if (verAvisos) Iconos.arriba else Iconos.abajo, null, tint = p.acento, modifier = Modifier.size(14.dp))
            }
            if (verAvisos) {
                avisos.forEach { av -> TarjetaAviso(av, irA = { nav.ir(Ruta.Editor(it)) }) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
    fun ponerSinonimo(q: String) {
        val z = verSinonimos ?: return
        if (z.last < valor.text.length && valor.text.substring(z.first, z.last + 1) == sinonimos.first) {
            val antes = valor.text
            val n = reemplazar(valor, z.first, z.last + 1, q)
            repo.trasladarDialogos(escenaId, antes, n.text)
            poner(n, suelto = true)
        }
        verSinonimos = null
    }
    /** La caja de un tramo del texto en la hoja a la vista. */
    fun cajaDe(ini: Int, fin: Int): Rect? {
        val tr = trazado[0] ?: return null
        val y = sitioCampo[1] - desplaza.value; val x = sitioCampo[0]
        val u = (fin - 1).coerceAtLeast(ini)
        return if (tr.linea(ini) == tr.linea(u)) tr.caja(ini..u)?.translate(x, y) else Rect(x, y + tr.arriba(ini), x + anchoCampo, y + tr.abajo(u))
    }
    // Marcando con el ratón, al pasar del borde la hoja corre y lo marcado crece con ella; más lejos, más rápido.
    if (ES_PC) LaunchedEffect(apretado) {
        val borde = with(densidad) { 20.dp.toPx() }
        while (apretado) {
            withFrameNanos { }
            val o = dedo[0]
            val fuera = if (o.y < borde) o.y - borde else if (o.y > altoHoja[0] - borde) o.y - altoHoja[0] + borde else 0f
            if (fuera == 0f || enBarra[0] || valor.selection.collapsed || (o - desde[0]).getDistance() < 8f) continue
            if (desplaza.scrollBy((fuera * 0.6f).coerceIn(-60f, 60f)) == 0f) continue
            val hasta = trazado[0]?.en(Offset(o.x - sitioCampo[0], o.y + desplaza.value - sitioCampo[1])) ?: continue
            valor = valor.copy(selection = TextRange(valor.selection.start, hasta.coerceIn(0, valor.text.length)))
        }
    }
    // La barrita espera a que sueltes el ratón o dejes de marcar con el teclado.
    var marcado by remember { mutableStateOf(false) }
    if (ES_PC) LaunchedEffect(valor.selection, apretado, conFoco) {
        if (valor.selection.collapsed || apretado || !conFoco) marcado = false else if (!marcado) { delay(140); marcado = true }
    }

    // Un clic fuera de la isla la cierra, sin perderse.
    val cierraIsla = if (!ES_PC) Modifier else Modifier.onGloballyPositioned { raiz[0] = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (ev.type != PointerEventType.Press || !isla) continue
                val yo = raiz[0]; val ella = islaEn[0]
                if (yo?.isAttached == true && ella?.isAttached == true && !yo.localBoundingBoxOf(ella).contains(ev.changes.first().position)) isla = false
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(cierraIsla)) {
        val ancha = maxWidth >= 520.dp
        val hojaAncha = maxWidth >= 720.dp
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            if (ES_PC) Row(Modifier.fillMaxWidth().zIndex(1f).sinFoco().padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pista("Volver", "Esc") { TeclaPc(icono = Iconos.atras, descripcion = "Volver") { nav.atras() } }
                Column(Modifier.weight(1f)) {
                    TextoPropio(tituloHoja(pr, escenaId), style = Tipo.fuerte, color = p.texto, maxLines = 1)
                    if (!foco && ancha) Text("${cuantos(palabras, "palabra", "palabras")} · ${miles(pr.palabrasHoy())} ${t("hoy")}", style = Tipo.diminuto, color = p.tenue, traducir = false, maxLines = 1)
                }
                sprint?.let { q -> Chip("%d:%02d".format(q.restante / 60, q.restante % 60), TonoChip.ACENTO, Iconos.reloj) { a.terminarSprint() } }
                if (!foco && ancha) Isla(
                    isla, { isla = it }, pr.palabrasHoy(), pr.ajustes.metaDiaria, guardado, sonando, prefs.velocidadVoz, datosDelTexto(analisis, palabras),
                    alLeer = { if (sonando) { voz.parar(); sonando = false } else leerDesdeAqui() }, alVelocidad = { cambiarVelocidad(it) }, alMedir = { islaEn[0] = it },
                )
                val lista = LocalIndice.current
                if (lista != null && !foco) Pista("Lista de capítulos") { TeclaPc(icono = Iconos.libro, descripcion = "Lista de capítulos", activa = lista) { Pc.indice = !lista } }
                if (!foco) Pista("Punto de vista") {
                    Row(Modifier.toque { elegirPov = true }.height(36.dp).clip(CircleShape).background(p.control).padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (pov != null) MiniaturaFicha(pr, pov, 24.dp) else Icon(Iconos.ojo, t("Punto de vista"), tint = p.texto2, modifier = Modifier.padding(start = 4.dp).size(18.dp))
                        if (hojaAncha) TextoPropio(pov?.nombre?.take(14) ?: t("Sin POV"), style = Tipo.diminuto, color = p.texto, maxLines = 1)
                        Icon(Iconos.abajo, null, tint = p.tenue, modifier = Modifier.size(12.dp))
                    }
                }
                Pista(if (foco) "Volver a ver los paneles" else "Dejar solo la hoja", if (foco) "Esc" else "Ctrl Mayús F") {
                    if (foco) Boton("Salir del foco", principal = true, pequeno = true, icono = Iconos.foco) { foco = false }
                    else if (ancha) Boton("Foco", pequeno = true, icono = Iconos.foco) { foco = true }
                    else TeclaPc(icono = Iconos.foco, descripcion = "Modo foco") { foco = true }
                }
                if (!foco) Box {
                    var mas by remember { mutableStateOf(false) }
                    Pista("Más opciones") { TeclaPc(icono = Iconos.puntos, descripcion = "Opciones") { mas = true } }
                    DropdownMenu(mas, { mas = false }) { FilasDeMenu(opcionesDeHoja()) { mas = false } }
                }
                if (ia) Pista("Pedirle algo a la Musa") { Box(Modifier.toque { menuMusa = true }.semantics { contentDescription = t("Musa") }.size(36.dp), contentAlignment = Alignment.Center) { Orbe(20.dp, pensando = tarea != null) } }
            } else Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.atras, t("Volver"), tint = p.texto, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { nav.atras() }.padding(9.dp))
                Column(Modifier.weight(1f)) {
                    TextoPropio(tituloHoja(pr, escenaId), style = Tipo.fuerte, color = p.texto, maxLines = 1)
                    if (!foco && ancha) Text("${pr.codigo(escenaId)} · ${miles(palabras)} ${t("palabras")} · +${pr.palabrasHoy()} ${t("hoy")}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                }
                sprint?.let { s ->
                    Chip("%d:%02d".format(s.restante / 60, s.restante % 60), TonoChip.ACENTO, Iconos.reloj) { a.terminarSprint() }
                    Spacer(Modifier.width(4.dp))
                }
                if (!foco) Chip(pov?.nombre ?: t("POV"), elegido(pov != null), Iconos.ojo) { elegirPov = true }
                Icon(Iconos.foco, t("Modo foco"), tint = if (foco) p.acento else p.tenue, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).clickable { foco = !foco }.padding(9.dp))
                if (!foco) MenuPuntos(opcionesDeHoja().map { it.texto to it.accion })
                if (ia) Box(Modifier.toque { menuMusa = true }.semantics { contentDescription = t("Musa") }.size(40.dp), contentAlignment = Alignment.Center) { Orbe(20.dp, pensando = tarea != null) }
            }
            // En el teléfono los datos no caben al lado de los botones: van en su propia línea.
            if (!foco && !ancha) Text("${pr.codigo(escenaId)} · ${miles(palabras)} ${t("palabras")} · +${pr.palabrasHoy()} ${t("hoy")}", style = Tipo.diminuto, color = p.tenue, traducir = false, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp))
            if (!ES_PC) Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(3.dp).clip(RoundedCornerShape(3.dp)).background(p.control)) {
                Box(Modifier.fillMaxWidth((pr.palabrasHoy().toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1)).coerceIn(0f, 1f)).height(3.dp).background(p.acento))
            }

            if (buscando) BarraBuscar(
                consulta, { consulta = it }, nuevo, { nuevo = it }, opciones, { opciones = it }, cual, hallados.size, { anterior() }, { siguiente() },
                alCambiar = {
                    // Se busca otra vez aquí: con dos toques seguidos, lo pintado puede ir un paso atrás del texto.
                    val x = Busqueda.buscar(valor.text, consulta, opciones).firstOrNull { it.first == valor.selection.min && it.last + 1 == valor.selection.max }
                    if (x == null) siguiente() else {
                        val puesto = Busqueda.reemplazo(valor.text.substring(x.first, x.last + 1), nuevo, consulta, opciones)
                        val texto = valor.text.replaceRange(x.first, x.last + 1, puesto)
                        repo.trasladarDialogos(escenaId, valor.text, texto)
                        val sigue = Busqueda.buscar(texto, consulta, opciones).let { l -> l.firstOrNull { it.first >= x.first + puesto.length } ?: l.firstOrNull() }
                        poner(TextFieldValue(texto, sigue?.let { TextRange(it.first, it.last + 1) } ?: TextRange(x.first + puesto.length)), suelto = true)
                        mostrar(valor.selection.min)
                    }
                },
                alCambiarTodo = {
                    val (texto, veces) = Busqueda.cambiarTodo(valor.text, consulta, nuevo, opciones)
                    val seguido = System.currentTimeMillis() - ultimoTodo < 700
                    if (veces > 0 && !seguido) {
                        ultimoTodo = System.currentTimeMillis()
                        repo.guardarTexto(escenaId, valor.text); enDisco[0] = valor.text
                        repo.guardarVersion(escenaId, "antes de cambiar")
                        repo.trasladarDialogos(escenaId, valor.text, texto)
                        poner(TextFieldValue(texto, TextRange(valor.selection.min.coerceAtMost(texto.length))), suelto = true)
                        a.avisarYa(t("Cambié {}. Con deshacer vuelve todo.").replace("{}", "$veces"))
                    }
                },
                alLibro = { nav.ir(Ruta.Buscar(consulta)) }, alCerrar = { buscando = false },
            )

            if (ES_PC) Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), contentAlignment = Alignment.TopCenter) {
                val margen = if (hojaAncha || foco || ancha) 64.dp else 32.dp
                val forma = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                Box(
                    Modifier.widthIn(max = prefs.anchoTexto.dp + margen * 2).fillMaxSize().shadow(14.dp, forma, ambientColor = Color(0x33000000), spotColor = Color(0x40000000)).clip(forma).background(p.solido)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val o = ev.changes.first().position
                                    when (ev.type) {
                                        PointerEventType.Press -> { apretado = true; desde[0] = o; dedo[0] = o; altoHoja[0] = size.height.toFloat(); enBarra[0] = o.x > size.width - 16.dp.toPx() }
                                        PointerEventType.Move -> dedo[0] = o
                                        PointerEventType.Release -> { apretado = false; soltado[0] = System.currentTimeMillis() }
                                    }
                                }
                            }
                        },
                ) {
                    // Un clic junto a un renglón pone el cursor en ese renglón, y desde el margen se puede arrastrar para marcar.
                    val margenes = Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val d = awaitFirstDown()
                            fun en(o: Offset) = Offset(o.x - sitioCampo[0], o.y + desplaza.value - sitioCampo[1])
                            val o = en(d.position)
                            val tr = trazado[0] ?: return@awaitEachGesture
                            if (o.x in 0f..anchoCampo.toFloat() && o.y in 0f..tr.tr.size.height.toFloat()) return@awaitEachGesture
                            val ancla = tr.en(o).coerceIn(0, valor.text.length)
                            valor = valor.copy(selection = TextRange(if (currentEvent.keyboardModifiers.isShiftPressed) valor.selection.start else ancla, ancla))
                            runCatching { cursor0.requestFocus() }
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                                if (!c.pressed) break
                                if ((c.position - d.position).getDistance() > 4f) valor = valor.copy(selection = TextRange(ancla, (trazado[0] ?: tr).en(en(c.position)).coerceIn(0, valor.text.length)))
                            }
                        }
                    }
                    Column(Modifier.fillMaxSize().then(margenes).verticalScroll(desplaza).onPlaced { contenido[0] = it }.padding(horizontal = margen).padding(top = 40.dp)) {
                        avisosDeHoja()
                        TituloDeHoja(pr, escenaId)
                        campoDeTexto()
                    }
                    BarraDeslizar(desplaza, Modifier.align(Alignment.CenterEnd).padding(top = 8.dp, bottom = 22.dp))
                    JuntoAlTexto(marcado, encima = true, { cajaDe(valor.selection.min, valor.selection.max) }) {
                        BarraSeleccion(
                            if (palabraTocada != null) sinonimos.second else emptyList(), verSinonimos != null, { verSinonimos = if (verSinonimos == null) palabraTocada else null }, { ponerSinonimo(it) },
                            { marcar("**") }, { marcar("*") }, { poner(alternarComillas(valor), suelto = true) }, { relacionar() }, { nuevaNota() },
                        )
                    }
                    JuntoAlTexto(verSinonimos != null && valor.selection.collapsed && sinonimos.second.isNotEmpty(), encima = false, { verSinonimos?.let { cajaDe(it.first, it.last + 1) } }) {
                        Box(Modifier.sinFoco().vidrioQueFlota(20.dp).padding(6.dp)) { ListaSinonimos(sinonimos.second) { ponerSinonimo(it) } }
                    }
                    var ultimaTarjeta by remember { mutableStateOf<Pair<IntRange, String>?>(null) }
                    if (tarjeta != null && ultimaTarjeta != tarjeta) ultimaTarjeta = tarjeta
                    JuntoAlTexto(tarjeta != null, encima = false, { tarjeta?.let { cajaDe(it.first.first, it.first.last + 1) } }) { ultimaTarjeta?.let { pr.entidad(it.second) }?.let { TarjetaNombre(pr, it) } }
                }
            }
            else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(desplaza).onPlaced { contenido[0] = it }.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = prefs.anchoTexto.dp).fillMaxWidth()) {
                    avisosDeHoja()
                    campoDeTexto()
                }
            }

            val aSustituir = verSinonimos
            if (ES_PC) FranjaPc {
                // De alto fijo: lo que sale según dónde esté el cursor no mueve la hoja.
                if (rayaEnCursor != null) {
                    Icon(Iconos.dialogo, null, tint = p.naranja, modifier = Modifier.size(16.dp))
                    Text(rayaEnCursor.porque, style = Tipo.pequeno, color = p.texto2, maxLines = 2, modifier = Modifier.weight(1f))
                    Chip(t("Arreglar"), TonoChip.ACENTO) {
                        val n = reemplazar(valor, rayaEnCursor.ini, rayaEnCursor.fin, rayaEnCursor.puesto)
                        repo.trasladarDialogos(escenaId, valor.text, n.text)
                        rayas = rayas - rayaEnCursor
                        poner(n, suelto = true)
                    }
                } else if (errorEnCursor != null) {
                    val sugerencias by produceState(errorEnCursor.sugerencias, errorEnCursor.palabra) { value = errorEnCursor.sugerencias; value = corrector.sugerencias(errorEnCursor) }
                    Icon(Iconos.corrector, null, tint = p.rojo, modifier = Modifier.size(16.dp))
                    UnRenglon(Modifier.weight(1f)) { sugerencias.forEach { q -> Chip(q, TonoChip.ACENTO, traducir = false) { poner(reemplazar(valor, errorEnCursor.inicio, errorEnCursor.fin, q), suelto = true) } } }
                    Chip(t("Añadir al diccionario")) { a.preferencias.cambiar { it.copy(diccionario = (it.diccionario + errorEnCursor.palabra).distinct()) } }
                } else {
                    Box(Modifier.weight(1f)) { if (!foco) Leyenda(analisis, errores.size, dialogos) }
                    if (!foco) {
                        if (dialogoEnCursor != null) {
                            val h = dialogoEnCursor.hablanteId?.let { pr.entidad(it) }
                            Pista(when (dialogoEnCursor.fuente) { FuenteHablante.ALTERNANCIA -> "Habla por turnos. Clic para cambiarlo"; FuenteHablante.MANUAL -> "Lo elegiste tú. Clic para cambiarlo"; else -> "Quién habla. Clic para cambiarlo" }) {
                                Chip(if (h != null) "${t("Habla")}: ${h.nombre.take(16)}" else t("¿Quién habla?"), TonoChip.ACENTO, Iconos.dialogo, traducir = false) { elegirHablante = dialogoEnCursor }
                            }
                        }
                        if (valor.selection.collapsed && sinonimos.second.isNotEmpty() && palabraTocada != null && fichaEnCursor == null) Chip(t("Sinónimos"), elegido(verSinonimos != null), Iconos.mover) { verSinonimos = if (verSinonimos == null) palabraTocada else null }
                        notaEnCursor?.let { n -> Chip(n.texto.take(18) + if (n.texto.length > 18) "…" else "", TonoChip.ACENTO, Iconos.nota, traducir = false) { notaAbierta = n.id } }
                        fichaEnCursor?.let { e -> Chip(e.nombre.take(20), elegido(ficha == e.id || EditorAbierto.ficha == e.id), iconoDe(e.tipo), traducir = false) { if (EditorAbierto.ficha == e.id) EditorAbierto.ficha = "" else if (ficha == e.id) ficha = "" else abrirFicha(e.id) } }
                    }
                }
            } else if (aSustituir != null && sinonimos.second.isNotEmpty()) FilaSinonimos(sinonimos.second, { verSinonimos = null }) { s ->
                if (aSustituir.last < valor.text.length && valor.text.substring(aSustituir.first, aSustituir.last + 1) == sinonimos.first) {
                    val antes = valor.text
                    val n = reemplazar(valor, aSustituir.first, aSustituir.last + 1, s)
                    repo.trasladarDialogos(escenaId, antes, n.text)
                    poner(n, suelto = true)
                }
                verSinonimos = null
            } else if (rayaEnCursor != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.dialogo, null, tint = p.naranja, modifier = Modifier.size(16.dp))
                    Text(rayaEnCursor.porque, style = Tipo.pequeno, color = p.texto2, maxLines = 2, modifier = Modifier.weight(1f))
                    Chip(t("Arreglar"), TonoChip.ACENTO) {
                        val n = reemplazar(valor, rayaEnCursor.ini, rayaEnCursor.fin, rayaEnCursor.puesto)
                        repo.trasladarDialogos(escenaId, valor.text, n.text)
                        rayas = rayas - rayaEnCursor
                        poner(n, suelto = true)
                    }
                }
            } else if (errorEnCursor != null) {
                val sugerencias by produceState(errorEnCursor.sugerencias, errorEnCursor.palabra) { value = errorEnCursor.sugerencias; value = corrector.sugerencias(errorEnCursor) }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.corrector, null, tint = p.rojo, modifier = Modifier.size(16.dp))
                    sugerencias.forEach { s -> Chip(s, TonoChip.ACENTO) { poner(reemplazar(valor, errorEnCursor.inicio, errorEnCursor.fin, s), suelto = true) } }
                    Chip(t("Añadir al diccionario")) { a.preferencias.cambiar { it.copy(diccionario = (it.diccionario + errorEnCursor.palabra).distinct()) } }
                }
            } else if (!foco && (dialogoEnCursor != null || fichaEnCursor != null || notaEnCursor != null || sinonimos.second.isNotEmpty())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dialogoEnCursor != null) {
                        val h = dialogoEnCursor.hablanteId?.let { pr.entidad(it) }
                        Icon(Iconos.dialogo, null, tint = colorDe(h, p), modifier = Modifier.size(16.dp))
                        Text(
                            if (h != null) "${t("Habla")}: ${h.nombre}" + when (dialogoEnCursor.fuente) { FuenteHablante.ALTERNANCIA -> " (${t("por turnos")})"; FuenteHablante.MANUAL -> " (${t("a mano")})"; else -> "" } else t("¿Quién habla?"),
                            style = Tipo.pequeno, color = p.texto2, traducir = false, maxLines = 1, modifier = Modifier.weight(1f),
                        )
                        Chip(t("Cambiar"), TonoChip.ACENTO) { elegirHablante = dialogoEnCursor }
                    } else Spacer(Modifier.weight(1f))
                    // El cursor está en un nombre de tu mundo: su ficha, sin salir de la escena.
                    if (sinonimos.second.isNotEmpty() && palabraTocada != null && fichaEnCursor == null) Chip(t("Sinónimos"), icono = Iconos.mover) { verSinonimos = palabraTocada }
                    notaEnCursor?.let { n -> Chip(n.texto.take(18) + if (n.texto.length > 18) "…" else "", TonoChip.ACENTO, Iconos.nota) { notaAbierta = n.id } }
                    fichaEnCursor?.let { e -> Chip(e.nombre.take(20), if (ficha == e.id) TonoChip.ELEGIDO else TonoChip.NEUTRO, iconoDe(e.tipo)) { ficha = if (ficha == e.id) "" else e.id } }
                }
            }
            if (!foco && !ES_PC) Leyenda(analisis, errores.size, dialogos)
            if (mano) PanelEscrituraMano(
                alInsertar = { texto ->
                    if (texto.startsWith("\u0008")) {
                        ultimaMano?.let { r -> val nuevo = texto.drop(1); poner(reemplazar(valor, r.first, r.last + 1, nuevo), suelto = true); ultimaMano = r.first until r.first + nuevo.length }
                    } else {
                        val ini = valor.selection.start
                        val sep = if (ini > 0 && valor.text.getOrNull(ini - 1)?.isWhitespace() == false && texto != " ") " " else ""
                        poner(insertar(valor, sep + texto), suelto = true)
                        ultimaMano = (ini + sep.length) until (ini + sep.length + texto.length)
                    }
                },
                alCerrar = { mano = false },
            )
            if (frases.isNotEmpty()) BarraLectura(
                suena.coerceAtLeast(0), frases.size, sonando, prefs.velocidadVoz,
                alAnterior = { leer(suena - 1) },
                alPausa = { if (sonando) { voz.parar(); sonando = false } else leer(suena) },
                alSiguiente = { leer(suena + 1) },
                alVelocidad = {
                    val v = listOf(0.8f, 1f, 1.2f, 1.5f).let { l -> l[(l.indexOfFirst { it >= prefs.velocidadVoz - 0.01f } + 1) % l.size] }
                    cambiarVelocidad(v)
                },
                alCerrar = { voz.parar(); frases = emptyList(); suena = -1; sonando = false },
            ) else if (ES_PC) BarraPc(
                alDeshacer = if (pasos >= 0 && historial.puedeDeshacer) ({ volverA(historial.deshacer()) }) else null,
                alRehacer = if (historial.puedeRehacer) ({ volverA(historial.rehacer()) }) else null,
                alNegrita = { marcar("**") }, alCursiva = { marcar("*") }, alRaya = { poner(envolver(valor, "—", ""), suelto = true) },
                insertar = listOf(
                    Opcion("Comillas «»", Iconos.cita) { poner(alternarComillas(valor), suelto = true) },
                    Opcion("Corte de escena ⁂", Iconos.lineas) { poner(ponerCorte(valor), suelto = true) },
                    Opcion("Párrafo nuevo", Iconos.pagina, "Intro") { poner(envolver(valor, "\n", ""), suelto = true) },
                    Opcion("Imagen", Iconos.imagen) { insertarImagen() },
                    Opcion("Nota al margen", Iconos.nota) { nuevaNota() },
                    Opcion(if (mano) "Cerrar la escritura a mano" else "Escribir a mano", Iconos.mano) { mano = !mano },
                ),
                buscando = buscando, alBuscar = { if (buscando) buscando = false else abrirBusqueda() },
                conFicha = ficha.isNotEmpty(), alFicha = { ficha = if (ficha.isEmpty()) LISTA_FICHAS else "" },
                seguir = leerLuego[0], alLeer = { leerDesdeAqui() }, alApariencia = { nav.ir(Ruta.Apariencia) },
            ) else BarraTeclado(
                alInsertar = { antes, despues -> poner(envolver(valor, antes, despues), suelto = true) }, alImagen = insertarImagen, alMano = { mano = !mano }, mano = mano,
                alDeshacer = if (pasos >= 0 && historial.puedeDeshacer) ({ volverA(historial.deshacer()) }) else null,
                alRehacer = if (historial.puedeRehacer) ({ volverA(historial.rehacer()) }) else null,
                alBuscar = { if (buscando) buscando = false else abrirBusqueda() }, buscando = buscando,
                alFicha = { ficha = if (ficha.isEmpty()) LISTA_FICHAS else "" }, conFicha = ficha.isNotEmpty(), alNota = { nuevaNota() },
                alSeguir = if (leerLuego[0]) ({ leer(VozAlta.desde(VozAlta.frases(valor.text), valor.selection.min)) }) else null,
            )
        }
        PanelFicha(pr, valor.text, ficha, arriba = if (foco) 62 else if (ancha) 74 else 92, { ficha = it }) { nav.ir(Ruta.Ficha(it)) }
        PanelNotas(
            escena.notas, sitios, notaAbierta, arriba = if (foco) 62 else if (ancha) 74 else 92, { notaAbierta = "" },
            alIr = { r -> notaAbierta = ""; irA(r) }, alHecha = { n -> cambiarNota(n.id) { it.copy(hecha = !it.hecha) } }, alEditar = { editarNota = it },
            alBorrar = { n -> cambiarNota(n.id) { it.copy(borrada = true, texto = "", cita = "") } }, alNueva = { nuevaNota() },
        )
        if (ia) HojaMusa(menuMusa, alCerrar = { menuMusa = false }) { accion ->
            menuMusa = false
            a.repo.guardarTexto(escenaId, valor.text)
            a.conMusa {
                when (accion) {
                    0 -> a.musa.revisarEscena(escenaId).let { r -> if (r.avisos + r.nuevas + r.hechos == 0) "Revisada: todo en orden." else "Revisada: ${r.avisos} avisos, ${r.nuevas} cosas nuevas, ${r.hechos} hechos." }
                    1 -> "Lector beta: ${a.musa.lectorBeta(escenaId)} observaciones."
                    2 -> a.musa.realismo(escenaId).let { n -> if (n == 0) "Lógica y ciencia: nada raro." else "Lógica y ciencia: $n observaciones." }
                    else -> "Diálogos: ${a.musa.atribuirDialogos(escenaId)} asignados."
                }
            }
        }
    }

    editarNota?.let { n ->
        DialogoTexto(if (n.id.isEmpty()) t("Nota nueva") else t("Cambiar la nota"), n.texto, { editarNota = null }, marcador = t("Qué quieres recordar de este trozo"), varias = true) { guardarNota(n, it); editarNota = null }
    }
    if (elegirPov) {
        DialogoElegir(t("¿Desde los ojos de quién?"), listOf<Entidad?>(null) + personajes, { it?.nombre ?: t("Sin punto de vista") }, { elegirPov = false }) { e ->
            a.repo.editarEscena(escenaId) { it.copy(pov = e?.id.orEmpty()) }
            elegirPov = false
        }
    }
    elegirHablante?.let { l ->
        val opciones: List<Pair<String, String>> = listOf(t("Automático") to "auto", t("Nadie (narración)") to "") + personajes.map { it.nombre to it.id }
        DialogoElegir(t("¿Quién dice esto?"), opciones, { it.first }, { elegirHablante = null }, extra = {
            TextoPropio("«${l.dicho.take(120)}»", style = Tipo.pequeno.copy(fontStyle = FontStyle.Italic), color = p.tenue, modifier = Modifier.padding(bottom = 8.dp))
        }) { (_, id) ->
            a.repo.asignarDialogo(escenaId, l.huella, if (id == "auto") null else id)
            elegirHablante = null
        }
    }
    if (verDialogos) {
        DialogoElegir(t("Diálogos de la escena"), dialogos, { l -> "${l.hablanteId?.let { pr.entidad(it)?.nombre } ?: "¿?"} — ${l.dicho.take(70)}" }, { verDialogos = false }, extra = {
            Text("Toca uno para cambiar quién lo dice.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 6.dp))
        }) { l -> verDialogos = false; elegirHablante = l }
    }
}

/** Lleva la cuenta de lo que entra pegado, para el certificado de autoría. */
private object Pegado {
    /** Lo último que se quitó: si vuelve, se movió de sitio, no vino de fuera. */
    private val quitado = java.util.concurrent.ConcurrentLinkedDeque<String>()
    private fun letras(s: String) = Texto.normalizar(s).filter { it.isLetterOrDigit() }

    fun anotar(ctx: Context, repo: com.saerling.codice.datos.Repositorio, escenaId: String, alcance: kotlinx.coroutines.CoroutineScope, antes: TextFieldValue, despues: String) {
        val sel = antes.selection
        val largo = despues.length - antes.text.length + sel.length
        if (largo < 20 && sel.length < 20 && antes.text.length - despues.length < 20) return
        val c = Cambio.enSeleccion(antes.text, sel.min, sel.max, despues)
        if (c.quitado.length >= 20) { quitado.addFirst(letras(c.quitado)); while (quitado.size > 12) quitado.pollLast() }
        if (c.puesto.length < 20) return
        // Dictar o deslizar también mete frases enteras: solo cuenta si es lo que hay en el portapapeles.
        val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return
        alcance.launch(Dispatchers.Default) {
            val puesto = letras(Marcado.textoPlano(c.puesto))
            val copiado = listOfNotNull(clip.text?.toString(), clip.htmlText?.let { runCatching { Marcado.desdeHtml(it) }.getOrNull() }).map { letras(Marcado.textoPlano(it)) }
            if (puesto.length < 15 || copiado.none { it.length >= 15 && (puesto in it || it in puesto) }) return@launch
            val propio = puesto in letras(antes.text) || quitado.any { puesto in it } || repo.actual.escenasOrdenadas().any { it.third.id != escenaId && puesto in letras(Marcado.textoPlano(repo.texto(it.third.id))) }
            if (!propio) repo.sumarPegadas(Texto.contarPalabras(Marcado.textoPlano(c.puesto)))
        }
    }
}

/** Si lo pegado trae formato (Word, Docs, AO3…), se conservan negritas, cursivas y cortes. */
private fun pegadoConFormato(ctx: Context, viejo: TextFieldValue, nuevo: TextFieldValue): TextFieldValue {
    if (nuevo.text.length - viejo.text.length < 12) return nuevo
    val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip ?: return nuevo
    if (clip.itemCount == 0) return nuevo
    val item = clip.getItemAt(0)
    val html = item.htmlText ?: return nuevo
    val plano = item.text?.toString()?.replace("\r\n", "\n") ?: return nuevo
    val ini = viejo.selection.min
    if (ini + plano.length > nuevo.text.length || nuevo.text.substring(ini, ini + plano.length) != plano) return nuevo
    val md = runCatching { Marcado.desdeHtml(html) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return nuevo
    return TextFieldValue(nuevo.text.substring(0, ini) + md + nuevo.text.substring(ini + plano.length), TextRange(ini + md.length))
}

/** Qué puede hacer la Musa con esta escena: un panel que crece desde su botón, arriba a la derecha, y vuelve a él. */
@Composable
private fun BoxScope.HojaMusa(abierta: Boolean, alCerrar: () -> Unit, alElegir: (Int) -> Unit) {
    val p = nord
    BackHandler(enabled = abierta, onBack = alCerrar)
    AnimatedVisibility(abierta, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize().background(Color(0x59000000)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = alCerrar)) }
    val origen = TransformOrigin(0.94f, 0f)
    AnimatedVisibility(
        abierta, modifier = Modifier.align(Alignment.TopEnd).navigationBarsPadding().imePadding().padding(top = 52.dp, start = 12.dp, end = 12.dp, bottom = 12.dp),
        enter = scaleIn(spring(0.72f, 420f), 0.2f, origen) + fadeIn(), exit = scaleOut(tween(170), 0.2f, origen) + fadeOut(tween(150)),
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(p.solido)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Orbe(26.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("¿Qué hago con esta escena?", style = Tipo.subtitulo, color = p.texto)
                    Text("La Musa corre en tu teléfono y nunca escribe por ti", style = Tipo.diminuto, color = p.tenue)
                }
            }
            Spacer(Modifier.height(8.dp))
            OpcionHoja(Iconos.alerta, p.rojo, "Revisar continuidad", "Hechos, entidades nuevas y reglas de magia") { alElegir(0) }
            OpcionHoja(Iconos.ojo, p.acento, "Lector beta", "Dónde se cae la atención, qué falta") { alElegir(1) }
            OpcionHoja(Iconos.ciencia, p.naranja, "Lógica y ciencia", "Viajes, física y cuentas, con herramientas") { alElegir(2) }
            OpcionHoja(Iconos.dialogo, p.morado, "¿Quién habla?", "Asigna los diálogos que las reglas no supieron") { alElegir(3) }
        }
    }
}

@Composable
private fun OpcionHoja(icono: ImageVector, color: Color, titulo: String, detalle: String, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(vertical = 11.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(icono, color, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = Tipo.fuerte, color = p.texto)
            Text(detalle, style = Tipo.pequeno, color = p.tenue)
        }
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

@Composable
internal fun TarjetaAviso(av: Aviso, irA: (String) -> Unit) {
    val a = app()
    val p = nord
    val color = when (av.tipo) {
        TipoAviso.CONTRADICCION, TipoAviso.DUDA -> p.rojo
        TipoAviso.HUECO -> p.amarillo
        TipoAviso.REALISMO -> p.naranja
        TipoAviso.LECTOR -> p.acento
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (av.tipo == TipoAviso.LECTOR) Iconos.ojo else if (av.tipo == TipoAviso.REALISMO) Iconos.ciencia else Iconos.alerta, null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(av.tipo.etiqueta, style = Tipo.diminuto.copy(fontWeight = Tipo.fuerte.fontWeight), color = color)
        }
        TextoPropio(av.mensaje, style = Tipo.cuerpo, color = p.texto2, modifier = Modifier.padding(top = 4.dp))
        if (av.pregunta.isNotBlank()) TextoPropio(av.pregunta, style = Tipo.cuerpo.copy(fontStyle = FontStyle.Italic), color = p.texto2)
        val pr by a.repo.proyecto.collectAsState()
        val citada = pr.escenaCitada(av)
        // En el PC no hay escenas: se nombra el capítulo.
        val verCita = citada?.let { e -> "${t("Ver")} ${if (ES_PC) tituloHoja(pr, e.id).let { if (it.length > 24) it.take(23) + "…" else it } else pr.codigo(e.id)}" }.orEmpty()
        FilaBotones {
            when (av.tipo) {
                TipoAviso.DUDA -> {
                    Boton("Sí, es intencional", principal = true, pequeno = true) { a.repo.avisoIntencional(av.id) }
                    if (citada != null) Boton(verCita, pequeno = true) { irA(citada.id) }
                    Boton("Ignorar", pequeno = true) { a.repo.resolverAviso(av.id) }
                }
                TipoAviso.CONTRADICCION -> {
                    if (citada != null) Boton(verCita, pequeno = true) { irA(citada.id) }
                    Boton("Ya lo corregí", principal = true, pequeno = true) { a.repo.resolverAviso(av.id) }
                    Boton("Es intencional", pequeno = true) { a.repo.avisoIntencional(av.id) }
                }
                else -> Boton("Entendido", pequeno = true) { a.repo.resolverAviso(av.id) }
            }
        }
    }
}

@Composable
private fun Leyenda(an: Analisis, errores: Int, dialogos: List<LineaDialogo>) {
    val r = an.resumen
    val chips: @Composable () -> Unit = {
        if (errores > 0) Chip("${t("Ortografía")} $errores", TonoChip.ROJO)
        if (r.muletillas > 0) Chip("${t("Muletillas")} ${r.muletillas}", TonoChip.NARANJA)
        if (r.adverbios > 0) Chip("-mente ${r.adverbios}", TonoChip.MORADO)
        if (r.repeticiones > 0) Chip("${t("Repeticiones")} ${r.repeticiones}", TonoChip.AMARILLO)
        if (r.frasesLargas > 0) Chip("${t("Frases largas")} ${r.frasesLargas}", TonoChip.NEUTRO)
        if (r.frases > 0) Chip("${t("Frase")} ≈${r.mediaPalabrasFrase.toInt()} ${t("pal.")}")
        if (r.palabras > 0) Chip("${t("Diálogo")} ${r.porcentajeDialogo} %")
        val dudosos = dialogos.count { it.hablanteId == null }
        if (dudosos > 0) Chip("${t("Sin hablante")} $dudosos", TonoChip.MORADO)
    }
    if (ES_PC) UnRenglon(Modifier.fillMaxWidth()) { chips() }
    else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips()
    }
}

@Composable
private fun BarraTeclado(
    alInsertar: (String, String) -> Unit, alImagen: () -> Unit, alMano: () -> Unit, mano: Boolean,
    alDeshacer: (() -> Unit)?, alRehacer: (() -> Unit)?, alBuscar: () -> Unit, buscando: Boolean, alFicha: () -> Unit, conFicha: Boolean, alNota: () -> Unit, alSeguir: (() -> Unit)? = null,
) {
    val p = nord
    Row(
        Modifier.fillMaxWidth().columna(14.dp, 760.dp).padding(vertical = 8.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(p.vidrio).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Siempre a la mano; lo demás se corre.
        TeclaIcono(Iconos.deshacer, t("Deshacer"), alDeshacer ?: {}, disponible = alDeshacer != null)
        TeclaIcono(Iconos.rehacer, t("Rehacer"), alRehacer ?: {}, disponible = alRehacer != null)
        Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 22.dp).background(p.borde))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            if (alSeguir != null) TeclaIcono(Iconos.reproducir, t("Seguir leyendo"), alSeguir, activo = true)
            TeclaTexto("—") { alInsertar("—", "") }
            TeclaTexto("«»") { alInsertar("«", "»") }
            TeclaTexto("B", negrita = true) { alInsertar("**", "**") }
            TeclaTexto("I", cursiva = true) { alInsertar("*", "*") }
            TeclaIcono(Iconos.buscar, t("Buscar y reemplazar"), alBuscar, activo = buscando)
            TeclaIcono(Iconos.mundo, t("Ver una ficha"), alFicha, activo = conFicha)
            TeclaIcono(Iconos.nota, t("Nota al margen"), alNota)
            TeclaTexto("¶") { alInsertar("\n", "") }
            TeclaTexto("⁂") { alInsertar("\n* * *\n", "") }
            TeclaIcono(Iconos.imagen, t("Imagen"), alImagen)
            TeclaIcono(Iconos.mano, t("Escribir a mano"), alMano, activo = mano)
        }
    }
}

@Composable
private fun TeclaTexto(texto: String, cursiva: Boolean = false, negrita: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    Box(Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Text(texto, traducir = false, style = Tipo.fuerte.copy(fontSize = 15.sp, fontStyle = if (cursiva) FontStyle.Italic else FontStyle.Normal, fontWeight = if (negrita) FontWeight.Bold else Tipo.fuerte.fontWeight, fontFamily = if (cursiva) Literata else Tipo.fuerte.fontFamily), color = p.texto2)
    }
}

@Composable
private fun TeclaIcono(icono: ImageVector, descripcion: String, alPulsar: () -> Unit, activo: Boolean = false, disponible: Boolean = true) {
    val p = nord
    Box(Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (activo) p.acento.copy(alpha = 0.18f) else Color.Transparent).clickable(enabled = disponible, onClick = alPulsar).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Icon(icono, descripcion, tint = if (activo) p.acento else if (disponible) p.texto2 else p.texto2.copy(alpha = 0.3f), modifier = Modifier.size(19.dp))
    }
}

private fun envolver(v: TextFieldValue, antes: String, despues: String): TextFieldValue {
    val ini = v.selection.min
    val fin = v.selection.max
    val sel = v.text.substring(ini, fin)
    val nuevo = v.text.substring(0, ini) + antes + sel + despues + v.text.substring(fin)
    val cursor = if (sel.isEmpty()) ini + antes.length else ini + antes.length + sel.length + despues.length
    return TextFieldValue(nuevo, TextRange(cursor))
}

/** El corte en su propio renglón, sin dejar otro vacío a un solo lado. */
private fun ponerCorte(v: TextFieldValue): TextFieldValue {
    val x = v.selection.max; val s = v.text
    val puesto = (if (x == 0 || s[x - 1] == '\n') "" else "\n") + "* * *" + if (x < s.length && s[x] == '\n') "" else "\n"
    return TextFieldValue(s.substring(0, x) + puesto + s.substring(x), TextRange(x + puesto.length + if (puesto.endsWith("\n")) 0 else 1))
}

private fun insertar(v: TextFieldValue, texto: String) = envolver(v, texto, "")

private fun reemplazar(v: TextFieldValue, ini: Int, fin: Int, texto: String): TextFieldValue {
    if (ini < 0 || fin > v.text.length || ini > fin) return v
    return TextFieldValue(v.text.substring(0, ini) + texto + v.text.substring(fin), TextRange(ini + texto.length))
}

private fun rangosDeAvisos(avisos: List<Aviso>, hechos: List<Pair<String, String>>, texto: String): List<IntRange> {
    val res = ArrayList<IntRange>()
    for (av in avisos) {
        if (av.hecho.isBlank()) continue
        val cita = hechos.firstOrNull { Texto.normalizar(it.first) == Texto.normalizar(av.hecho) }?.second ?: continue
        if (cita.length < 4) continue
        val i = texto.indexOf(cita)
        if (i >= 0) res.add(i until i + cita.length)
    }
    return res
}

/**
 * Cómo se ve el texto sin cambiarlo: negrita y cursiva reales (las marcas quedan tenues), cortes de
 * escena centrados, diálogos con el color de quien habla, errores de ortografía y marcas de estilo.
 */
private class Resaltado(
    private val marcas: List<Marca>,
    private val avisos: List<IntRange>,
    private val dialogos: List<Pair<IntRange, Color>>,
    private val errores: List<Error>,
    private val hallados: List<IntRange>,
    private val cual: Int,
    private val notas: List<IntRange>,
    private val suena: IntRange?,
    private val rayas: List<IntRange>,
    private val sangrias: PonerSangrias?,
    private val p: Paleta,
) : VisualTransformation {
    private val negrita = Regex("\\*\\*([^*\\n]+?)\\*\\*")
    private val cursiva = Regex("(?<![*\\w])\\*(?![*\\s])([^*\\n]+?)(?<![\\s*])\\*(?![*\\w])")
    private val tenue = SpanStyle(color = p.tenue.copy(alpha = 0.45f), fontSize = 0.7.em)

    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        // En el PC, con los espacios invisibles ya puestos; los estilos se corren con ellos.
        val puesto = sangrias?.poner(s) { ini, fin -> conMarcas(s, ini, fin) }
        val b = puesto?.b ?: AnnotatedString.Builder(text)
        val v = puesto?.sitios
        fun estilo(e: SpanStyle, ini: Int, fin: Int) { if (fin > ini) { if (v == null) b.addStyle(e, ini, fin) else b.addStyle(e, v.aVista(ini), v.aVista(fin - 1) + 1) } }
        val n = s.length
        for ((r, c) in dialogos) if (r.last < n && r.first <= r.last) estilo(SpanStyle(color = c), r.first, r.last + 1)
        var pos = 0
        while (pos <= n) {
            val fin = s.indexOf('\n', pos).let { if (it < 0) n else it }
            // Casi ninguna línea lleva marcas: mirarlo antes evita pasar las expresiones por todo el capítulo con cada letra.
            if (!conMarcas(s, pos, fin)) { pos = fin + 1; continue }
            val linea = s.substring(pos, fin)
            when {
                linea.isNotEmpty() && Marcado.esCorte(linea) -> {
                    if (v == null) b.addStyle(ParagraphStyle(textAlign = TextAlign.Center, textIndent = TextIndent.None), pos, fin)
                    estilo(CORTE.copy(color = p.tenue), pos, fin)
                }
                Marcado.imagenDe(linea) != null -> {
                    if (v == null) b.addStyle(ParagraphStyle(textAlign = TextAlign.Center, textIndent = TextIndent.None), pos, fin)
                    estilo(PIE.copy(color = p.acento, background = p.acento.copy(alpha = 0.08f)), pos, fin)
                }
                else -> {
                    negrita.findAll(linea).forEach { m ->
                        val i = pos + m.range.first
                        val f = pos + m.range.last + 1
                        estilo(SpanStyle(fontWeight = FontWeight.Bold), i + 2, f - 2)
                        estilo(tenue, i, i + 2); estilo(tenue, f - 2, f)
                    }
                    cursiva.findAll(linea).forEach { m ->
                        val i = pos + m.range.first
                        val f = pos + m.range.last + 1
                        estilo(SpanStyle(fontStyle = FontStyle.Italic), i + 1, f - 1)
                        estilo(tenue, i, i + 1); estilo(tenue, f - 1, f)
                    }
                }
            }
            pos = fin + 1
        }
        for (m in marcas) {
            if (m.inicio >= n || m.fin > n || m.inicio >= m.fin) continue
            val estilo = when (m.tipo) {
                TipoMarca.MULETILLA -> SpanStyle(background = p.naranja.copy(alpha = 0.22f), textDecoration = TextDecoration.Underline)
                TipoMarca.ADVERBIO_MENTE -> SpanStyle(background = p.morado.copy(alpha = 0.22f))
                TipoMarca.REPETICION -> SpanStyle(background = p.amarillo.copy(alpha = 0.22f))
                TipoMarca.FRASE_LARGA -> SpanStyle(background = p.borde.copy(alpha = 0.18f))
            }
            estilo(estilo, m.inicio, m.fin)
        }
        for (e in errores) if (e.fin <= n && e.inicio < e.fin) estilo(SpanStyle(textDecoration = TextDecoration.Underline, background = p.rojo.copy(alpha = 0.16f)), e.inicio, e.fin)
        for (r in avisos) if (r.last < n) estilo(SpanStyle(background = p.rojo.copy(alpha = 0.25f)), r.first, r.last + 1)
        for (r in notas) if (r.last < n) estilo(SpanStyle(background = p.acento.copy(alpha = 0.16f)), r.first, r.last + 1)
        for (r in rayas) if (r.last < n) estilo(SpanStyle(background = p.naranja.copy(alpha = 0.4f)), r.first, r.last + 1)
        suena?.let { r -> if (r.last < n) estilo(SpanStyle(background = p.acento.copy(alpha = 0.24f)), r.first, r.last + 1) }
        // Con miles de coincidencias, pintar solo las cercanas: cada una es un estilo que hay que componer.
        val desde = (cual - 150).coerceAtLeast(0)
        for (i in desde until minOf(hallados.size, desde + 300)) hallados[i].let { r -> if (r.last < n) estilo(if (i == cual) SpanStyle(background = p.lleno, color = p.sobreLleno) else SpanStyle(background = p.amarillo.copy(alpha = 0.38f)), r.first, r.last + 1) }
        return TransformedText(b.toAnnotatedString(), if (v == null) OffsetMapping.Identity else object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = v.aVista(offset)
            override fun transformedToOriginal(offset: Int) = v.aTexto(offset).coerceIn(0, n)
        })
    }

    private fun conMarcas(s: String, ini: Int, fin: Int): Boolean {
        for (i in ini until fin) if (s[i] == '*') return true
        val c = (ini until fin).firstOrNull { !s[it].isWhitespace() } ?: return false
        return s[c] in "#⁂!~-"
    }
}

/** Cómo se ven un corte de escena y el renglón de una imagen, sin sus colores: con esto se miden para centrarlos. */
private val CORTE = SpanStyle(letterSpacing = 0.3.em)
private val PIE = SpanStyle(fontSize = 0.75.em, fontStyle = FontStyle.Italic)

/**
 * La sangría de cada párrafo y el centrado de los cortes, con un espacio delante tan ancho como haga falta. Con estilos de
 * párrafo, Compose añadiría un renglón vacío en cada uno.
 */
internal class PonerSangrias(private val sangria: Float, private val ancho: Int, private val densidad: androidx.compose.ui.unit.Density, private val medir: (String, SpanStyle) -> Float) {
    class Puesto(val b: AnnotatedString.Builder, val sitios: Sangrias)

    fun poner(s: String, conMarcas: (Int, Int) -> Boolean): Puesto {
        val b = AnnotatedString.Builder(s.length + 200)
        val puestas = ArrayList<Int>()
        val anchos = ArrayList<Float>()
        val espacio = medir("\u00A0", SpanStyle())
        val fijo = with(densidad) { sangria.sp.toPx() }
        var pos = 0
        while (pos <= s.length) {
            val fin = s.indexOf('\n', pos).let { if (it < 0) s.length else it }
            val renglon = if (conMarcas(pos, fin)) s.substring(pos, fin) else ""
            val x = when {
                renglon.isNotEmpty() && Marcado.esCorte(renglon) -> (ancho - medir(renglon, CORTE)) / 2
                renglon.isNotEmpty() && Marcado.imagenDe(renglon) != null -> (ancho - medir(renglon, PIE)) / 2
                else -> fijo
            }
            if (x > espacio) { puestas.add(b.length); anchos.add(x - espacio); b.append('\u00A0') }
            b.append(s, pos, minOf(fin + 1, s.length))
            pos = fin + 1
        }
        puestas.forEachIndexed { i, q ->
            b.addStyle(SpanStyle(letterSpacing = with(densidad) { anchos[i].toSp() }), q, q + 1)
            b.addStringAnnotation(Sangrias.MARCA, "", q, q + 1)
        }
        return Puesto(b, Sangrias(puestas.toIntArray()))
    }
}

/** Los datos del capítulo en palabras, para la isla. */
private fun datosDelTexto(an: Analisis, palabras: Int): String {
    val r = an.resumen
    return listOfNotNull(
        "${miles(palabras)} ${t("palabras")}", if (r.frases > 0) "≈${r.mediaPalabrasFrase.toInt()} ${t("por frase")}" else null, if (r.palabras > 0) "${r.porcentajeDialogo} % ${t("de diálogo")}" else null,
        if (r.muletillas > 0) "${r.muletillas} ${t("Muletillas").lowercase()}" else null, if (r.repeticiones > 0) "${r.repeticiones} ${t("Repeticiones").lowercase()}" else null, if (r.frasesLargas > 0) "${r.frasesLargas} ${t("Frases largas").lowercase()}" else null,
    ).joinToString(" · ")
}

/** En el PC los botones que no caben bajan de línea; en el celular se deslizan. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilaBotones(contenido: @Composable () -> Unit) {
    if (ES_PC) androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { contenido() }
    else Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { contenido() }
}

private fun renglonVecino(tr: Trazo, o: Int, hacia: Int, x: Float?): Pair<Int, Float> {
    val col = x ?: tr.tr.getHorizontalPosition(tr.vista(o), true)
    val l = tr.linea(o) + hacia
    if (l < 0) return 0 to col
    if (l >= tr.tr.lineCount) return tr.texto(tr.tr.layoutInput.text.length) to col
    // Partido tras una raya, sin espacio, el final del renglón ya es el comienzo del siguiente: ahí se queda una letra antes.
    val fin = finDeRenglon(tr, l).let { if (it > 0 && tr.linea(it) > l) it - 1 else it }
    val a = if (col >= tr.tr.getLineRight(l)) fin else tr.texto(tr.tr.getOffsetForPosition(Offset(col, (tr.tr.getLineTop(l) + tr.tr.getLineBottom(l)) / 2)))
    return a.coerceIn(tr.inicioDeLinea(l).coerceAtMost(fin), fin) to col
}

private fun finDeRenglon(tr: Trazo, l: Int): Int {
    val x = tr.tr.layoutInput.text.text
    val f = tr.tr.getLineEnd(l, false)
    return tr.texto(if (f > 0 && x[f - 1] == '\n' && l < tr.tr.lineCount - 1) f - 1 else if (f >= x.length || x[f] == '\n') f else tr.tr.getLineEnd(l, true))
}
