package com.saerling.codice.ui

/* La forma de escritorio (versión A de la muestra): menú lateral, columnas y libro a dos páginas.
   Solo se usa en el PC (ES_PC) con la ventana ancha; en el celular y la tablet no cambia nada. */

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.ContentScale
import com.saerling.codice.estilo.Menciones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.formato.Bloque
import com.saerling.codice.formato.Marcado
import com.saerling.codice.util.Texto

val ANCHO_MENU = 289.dp

/** Si la lista de capítulos se ve junto a la hoja; null cuando en esta ventana no cabe. */
val LocalIndice = androidx.compose.runtime.compositionLocalOf<Boolean?> { null }

object Pc {
    /** La ventana da para el menú lateral y las columnas. */
    var ancho by mutableStateOf(false)
    /** «Buscar o saltar a…» (Ctrl + K). */
    var saltar by mutableStateOf(false)
    /** La lista de capítulos al lado de la hoja: null sigue al ancho de la ventana; su botón la fija. */
    var indice by mutableStateOf<Boolean?>(null)
    /** El margen de la derecha está a la vista: la hoja no repite ahí los avisos de la Musa. */
    var margen by mutableStateOf(false)
    /** Sube al cerrar «Buscar…» sin ir a ningún lado: la hoja o el libro vuelven a tomar el teclado. */
    var devolverFoco by mutableStateOf(0)
    /** Cuántos menús o ventanitas hay encima de la pantalla (ver Capa). */
    var capas by mutableStateOf(0)
    /** El formulario de «Crear» que está abierto: novela, editar, historia o vinculo. */
    var crear by mutableStateOf("")
    fun cerrarSalto() { saltar = false; devolverFoco++ }
}

/** Pantalla principal de un PC ancho (no un panel lateral, que va sin título plegable). */
@Composable
fun enPc(): Boolean = Pc.ancho && LocalTitulo.current != null

@Composable
private fun FilaMenu(texto: String, icono: ImageVector?, activo: Boolean, atajo: String = "", propio: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    // La sección abierta es una hoja clara con sombra; el negro queda solo para «Crear».
    val forma = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().then(if (activo) Modifier.shadow(3.dp, forma, ambientColor = Color(0x40000000), spotColor = Color(0x40000000)) else Modifier).clip(forma).background(if (activo) p.solido else Color.Transparent)
            .clickable(onClick = alPulsar).height(40.dp).padding(start = 11.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) {
            Icon(icono, null, tint = p.texto, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(11.dp))
        }
        val estilo = if (activo) Tipo.fuerte else Tipo.cuerpo
        if (propio) TextoPropio(texto, style = estilo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
        else Text(texto, style = estilo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
        if (atajo.startsWith("Ctrl")) Tecla(atajo, color = p.texto2)
        else if (atajo.isNotEmpty()) Text(atajo, style = Tipo.diminuto, color = p.texto2, traducir = false)
    }
}

private fun seguirEscribiendo(a: com.saerling.codice.CodiceApp, nav: Navegador, pr: Proyecto) {
    val id = pr.ultimaEscenaId.takeIf { pr.escena(it) != null } ?: pr.capitulosDe(pr.historia?.id.orEmpty()).firstOrNull()?.let { a.repo.hojaDeCapitulo(it.id) }
    if (id == null) { crearCapitulo(a, nav); return }
    if ((nav.actual as? Ruta.Editor)?.escenaId != id) nav.ir(Ruta.Editor(id))
}

@Composable
fun MenuLateral(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val r = nav.actual
    val ia = !pr.ajustes.iaApagada
    val manuscrito = r == Ruta.Manuscrito || r is Ruta.Editor || r is Ruta.Buscar || r is Ruta.Versiones || r is Ruta.Exportar || r == Ruta.Papelera
    val mundo = r == Ruta.Mundo || r is Ruta.ListaMundo || r is Ruta.Ficha || r == Ruta.LineaTiempo || r == Ruta.Estaturas || r == Ruta.Reparto || r == Ruta.Plantillas
    var novelas by remember { mutableStateOf(false) }
    var crear by remember { mutableStateOf(false) }
    Row(Modifier.width(ANCHO_MENU).fillMaxHeight()) {
        Column(
            Modifier.width(72.dp).fillMaxHeight().background(p.tarjeta).verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) { Estante(nav) }
        Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        Column(Modifier.weight(1f).fillMaxHeight().background(p.tarjeta).padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { novelas = true }.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TextoPropio(pr.titulo, style = Tipo.subtitulo, color = p.texto, maxLines = 1)
                        Text((if (pr.genero.isNotBlank()) pr.genero + " · " else "") + cuantos(pr.palabrasTotales, "palabra", "palabras"), style = Tipo.pequeno, color = p.texto2, traducir = false, maxLines = 1)
                    }
                    Icon(Iconos.abajo, t("Tus novelas"), tint = p.texto, modifier = Modifier.size(16.dp))
                }
                MenuNovela(novelas, nav) { novelas = false }
            }
            Spacer(Modifier.height(8.dp))
            Box {
                Boton("Crear", Modifier.fillMaxWidth(), principal = true, icono = Iconos.mas) { crear = true }
                MenuCrear(crear, nav) { crear = false }
            }
            Spacer(Modifier.height(8.dp))
            FilaMenu("Inicio", Iconos.inicio, r == Ruta.Escritorio, "Ctrl 1") { nav.portada = false; nav.raiz(Ruta.Escritorio) }
            FilaMenu("Manuscrito", Iconos.libro, manuscrito, "Ctrl 2") { nav.raiz(Ruta.Manuscrito) }
            FilaMenu("Mundo", Iconos.mundo, mundo, "Ctrl 3") { nav.raiz(Ruta.Mundo) }
            FilaMenu("Relaciones", Iconos.red, r is Ruta.Relaciones, "Ctrl 4") { nav.raiz(Ruta.Mundo); nav.ir(Ruta.Relaciones()) }
            if (ia) FilaMenu("La Musa", Iconos.chispa, r == Ruta.Musa || r == Ruta.Modelo, "Ctrl 5") { nav.raiz(Ruta.Musa) }
            FilaMenu("Leer", Iconos.tarjetas, r is Ruta.Lectura, "Ctrl 6") { nav.raiz(Ruta.Manuscrito); nav.ir(Ruta.Lectura(pr.historia?.id.orEmpty())) }
            Spacer(Modifier.height(8.dp))
            FilaMenu("Buscar…", Iconos.buscar, false, "Ctrl K") { Pc.saltar = true }
            Spacer(Modifier.weight(1f))
            FilaMenu("Ajustes", Iconos.ajustes, r == Ruta.Ajustes || r == Ruta.Apariencia || r == Ruta.Respaldos) { if (r != Ruta.Ajustes) nav.ir(Ruta.Ajustes) }
            Spacer(Modifier.height(6.dp))
            Boton("Seguir escribiendo", Modifier.fillMaxWidth(), pequeno = true, icono = Iconos.pluma) { seguirEscribiendo(a, nav, pr) }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
    }
}

/** Mundo en columnas: los tipos de ficha a la izquierda y, con una ficha abierta, las de su tipo al lado. */
@Composable
fun ColumnasMundo(nav: Navegador, r: Ruta, contenido: @Composable () -> Unit) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val ficha = (r as? Ruta.Ficha)?.let { pr.entidad(it.entidadId) }
    val lista = r as? Ruta.ListaMundo
    val tipo = ficha?.tipo?.name ?: lista?.tipo.orEmpty()
    val propio = ficha?.tipoPropio ?: lista?.tipoPropio.orEmpty()
    val visibles = pr.entidades.filter { !it.propuesta }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(180.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FilaMenu("Mundo", Iconos.atras, false) { nav.raiz(Ruta.Mundo) }
            TipoEntidad.entries.filter { it != TipoEntidad.PROPIO }.forEach { tp ->
                FilaMenu(tp.plural, iconoDe(tp), tipo == tp.name, "${visibles.count { it.tipo == tp }}") { nav.reemplazar(Ruta.ListaMundo(tp.name)) }
            }
            pr.tiposPropios.forEach { tp ->
                FilaMenu(tp.plural, Iconos.plantilla, propio == tp.id, "${visibles.count { it.tipoPropio == tp.id }}", propio = true) { nav.reemplazar(Ruta.ListaMundo(TipoEntidad.PROPIO.name, tp.id)) }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        if (ficha != null) {
            Column(Modifier.width(220.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                visibles.filter { it.tipo == ficha.tipo && it.tipoPropio == ficha.tipoPropio }.forEach { e ->
                    val activo = e.id == ficha.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (activo) p.control else Color.Transparent)
                            .clickable { if (!activo) nav.reemplazar(Ruta.Ficha(e.id)) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiniaturaFicha(pr, e, 32.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            TextoPropio(e.nombre, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                            TextoPropio(listOf(e.rol, e.categoria).filter { it.isNotBlank() }.joinToString(" · "), style = Tipo.diminuto, color = p.tenue, maxLines = 1)
                        }
                    }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
        }
        Box(Modifier.weight(1f).fillMaxHeight()) { key(r) { contenido() } }
    }
}

/** Reparte los hijos en columnas, cada uno por turnos, para que ninguno cambie de lado mientras se usa. */
@Composable
fun Columnas(n: Int, modifier: Modifier = Modifier, espacio: Dp = 12.dp, contenido: @Composable () -> Unit) {
    Layout(contenido, modifier) { hijos, c ->
        val h = espacio.roundToPx()
        val ancho = (c.maxWidth - h * (n - 1)) / n
        val altos = IntArray(n)
        var puesto = 0
        val puestos = hijos.map { it.measure(Constraints(minWidth = ancho, maxWidth = ancho)) }.map { m ->
            val i = puesto++ % n
            val sitio = Triple(m, i * (ancho + h), altos[i])
            altos[i] += m.height + h
            sitio
        }
        layout(c.maxWidth, (altos.maxOrNull() ?: 0).coerceAtLeast(0)) { puestos.forEach { (m, x, y) -> m.place(x, y) } }
    }
}

/** El panel «Margen» del editor: los avisos de la Musa sobre la escena y quién sale en ella. */
@Composable
fun PanelMargen(nav: Navegador, escenaId: String) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    DisposableEffect(Unit) { Pc.margen = true; onDispose { Pc.margen = false } }
    val avisos = if (pr.ajustes.iaApagada) emptyList() else pr.avisosAbiertos.filter { it.escenaId == escenaId }
    val salen = remember(escenaId, pr.modificado) { Menciones.en(a.repo.texto(escenaId), pr.personajes()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp)) {
        if (avisos.isEmpty()) Text("Sin avisos en esta escena.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(6.dp))
        avisos.forEach { av -> TarjetaAviso(av, irA = { cod -> pr.escenaPorCodigo(cod)?.let { nav.reemplazar(Ruta.Editor(it.id)) } }) }
        if (salen.isNotEmpty()) {
            Etiqueta("En esta escena", Modifier.padding(top = 14.dp, bottom = 4.dp))
            salen.forEach { e ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.ir(Ruta.Ficha(e.id)) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniaturaFicha(pr, e, 30.dp)
                    Spacer(Modifier.width(9.dp))
                    TextoPropio(e.nombre, style = Tipo.fuerte, color = p.texto)
                }
            }
        }
    }
}

/** El panel de una ficha junto al mapa de relaciones. */
@Composable
fun PanelRelacion(nav: Navegador, e: Entidad, pr: Proyecto) {
    val p = nord
    val a = app()
    Column(Modifier.width(260.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(p.tarjeta).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniaturaFicha(pr, e)
            Spacer(Modifier.width(10.dp))
            TextoPropio(e.nombre, style = Tipo.subtitulo, color = p.texto)
        }
        if (e.descripcion.isNotBlank()) TextoPropio(e.descripcion, style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(vertical = 8.dp))
        pr.relaciones.filter { it.a == e.id || it.b == e.id }.forEach { v ->
            val otro = pr.entidad(if (v.a == e.id) v.b else v.a) ?: return@forEach
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(if (v.a == e.id) "${t(v.tipo)} →" else "← ${t(v.tipo)}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                TextoPropio(otro.nombre, style = Tipo.fuerte, color = p.texto)
                if (v.cita.isNotBlank()) TextoPropio("«${v.cita}»", style = Tipo.pequeno, color = p.texto2, maxLines = 3)
                if (pr.escena(v.escena) != null) Text("Abrir en el capítulo", style = Tipo.pequeno, color = p.acento, modifier = Modifier.clickable { abrirFragmento(a.repo, nav, v.escena, v.cita) }.padding(vertical = 4.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Boton("Abrir ficha", Modifier.fillMaxWidth()) { nav.ir(Ruta.Ficha(e.id)) }
    }
}

/** Abre el capítulo con el fragmento del vínculo señalado (si todavía está tal cual). */
fun abrirFragmento(repo: com.saerling.codice.datos.Repositorio, nav: Navegador, escenaId: String, cita: String) {
    val i = if (cita.isBlank()) -1 else repo.texto(escenaId).indexOf(cita)
    if (i >= 0) EditorAbierto.pedido = EditorAbierto.Pedido(escenaId, cita.lineSequence().first().take(60), i, i + cita.length)
    nav.ir(Ruta.Editor(escenaId))
}

/** En el PC el capítulo es la hoja: se titula como el capítulo mientras no tenga varias partes. */
fun tituloHoja(pr: Proyecto, escenaId: String): String {
    val c = pr.capituloDe(escenaId)
    return if (ES_PC && c != null && c.escenas.size == 1) c.titulo else pr.escena(escenaId)?.titulo.orEmpty()
}

/** Una fila de «Buscar o saltar»: [tipo] dice qué es (Capítulo, Lugar…); [otros], por qué más se encuentra. */
private class Salto(val grupo: String, val nombre: String, val icono: ImageVector, val tipo: String = "", val atajo: String = "", val otros: List<String> = emptyList(), val accion: () -> Unit)

private fun saltos(a: com.saerling.codice.CodiceApp, nav: Navegador, pr: Proyecto): List<Salto> = buildList {
    pr.historias.sortedByDescending { it.id == pr.historia?.id }.forEach { h ->
        pr.capitulosDe(h.id).forEach { c ->
            add(Salto("Capítulos", c.titulo, Iconos.libro, if (h.au) "AU · ${h.titulo}" else t("Capítulo")) { nav.ir(Ruta.Editor(a.repo.hojaDeCapitulo(c.id))) })
            if (c.escenas.size > 1) c.escenas.forEach { e -> add(Salto("Capítulos", e.titulo, Iconos.pagina, t("Parte de «{}»").replace("{}", c.titulo)) { nav.ir(Ruta.Editor(e.id)) }) }
        }
    }
    pr.entidades.filter { !it.propuesta }.sortedBy { it.tipo != TipoEntidad.PERSONAJE }.forEach { e ->
        add(Salto("Tu mundo", e.nombre, iconoDe(e.tipo), pr.tiposPropios.firstOrNull { it.id == e.tipoPropio }?.nombre ?: t(e.tipo.etiqueta), otros = e.alias) { nav.ir(Ruta.Ficha(e.id)) })
    }
    val hid = pr.historia?.id.orEmpty()
    fun hacer(nombre: String, icono: ImageVector, atajo: String = "", accion: () -> Unit) { add(Salto("Acciones", t(nombre), icono, atajo = atajo, accion = accion)) }
    hacer("Nuevo capítulo", Iconos.mas) { crearCapitulo(a, nav) }
    hacer("Nuevo personaje", Iconos.persona) { crearFicha(a, nav, TipoEntidad.PERSONAJE) }
    hacer("Nuevo vínculo", Iconos.red) { Pc.crear = "vinculo" }
    hacer("Nueva novela", Iconos.libro) { Pc.crear = "novela" }
    hacer("Subir archivos", Iconos.importar) { Subida.abrir(a) }
    hacer("Exportar", Iconos.exportar, "Ctrl Mayús E") { nav.ir(Ruta.Exportar(hid)) }
    fun lugar(nombre: String, icono: ImageVector, r: Ruta, atajo: String = "") { add(Salto("Ir a", t(nombre), icono, atajo = atajo) { if (nav.actual != r) nav.ir(r) }) }
    lugar("Inicio", Iconos.inicio, Ruta.Escritorio, "Ctrl 1"); lugar("Manuscrito", Iconos.libro, Ruta.Manuscrito, "Ctrl 2"); lugar("Mundo", Iconos.mundo, Ruta.Mundo, "Ctrl 3")
    lugar("Mapa de relaciones", Iconos.red, Ruta.Relaciones(), "Ctrl 4")
    if (!pr.ajustes.iaApagada) lugar("La Musa", Iconos.chispa, Ruta.Musa, "Ctrl 5")
    lugar("Leer", Iconos.tarjetas, Ruta.Lectura(hid), "Ctrl 6"); lugar("Genealogía", Iconos.arbol, Ruta.Relaciones(1)); lugar("Cronología", Iconos.tiempo, Ruta.LineaTiempo)
    lugar("Estaturas", Iconos.regla, Ruta.Estaturas); lugar("Reparto", Iconos.persona, Ruta.Reparto); lugar("Progreso", Iconos.llama, Ruta.Progreso); lugar("Papelera", Iconos.basura, Ruta.Papelera)
    lugar("Mis novelas", Iconos.carpeta, Ruta.Biblioteca); lugar("Apariencia", Iconos.paleta, Ruta.Apariencia); lugar("Ajustes", Iconos.ajustes, Ruta.Ajustes, "Ctrl ,"); lugar("Respaldos y sincronización", Iconos.sincronizar, Ruta.Respaldos)
}

/** Ctrl + K: escribe y ve a un capítulo, una ficha o una pantalla, o haz algo. Flechas y Enter, o el ratón. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SaltoRapido(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var q by remember { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val todos = remember(pr) { saltos(a, nav, pr) }
    val n = Texto.normalizar(q).trim()
    val hallados = remember(todos, n) {
        val grupos = listOf("Capítulos", "Tu mundo", "Acciones", "Ir a")
        if (n.isEmpty()) {
            // Sin escribir nada: dónde ibas, lo primero.
            val ibas = pr.capituloDe(pr.ultimaEscenaId)?.titulo
            grupos.flatMap { g -> todos.filter { it.grupo == g && it.icono != Iconos.pagina }.sortedByDescending { g == "Capítulos" && it.nombre == ibas && it.icono == Iconos.libro }.take(if (g == "Capítulos" || g == "Tu mundo") 4 else 20) }
        } else {
            fun nota(x: Salto): Int = (listOf(x.nombre) + x.otros).map { Texto.normalizar(it) }.minOf { if (it == n) 0 else if (it.startsWith(n)) 1 else if (" $n" in it) 2 else if (n in it) 3 else 9 }
            val con = todos.map { it to nota(it) }.filter { it.second < 9 }.sortedBy { it.second }
            // El grupo de lo más parecido va arriba.
            con.map { it.first.grupo }.distinct().flatMap { g -> con.filter { it.first.grupo == g }.take(7).map { it.first } }
        }
    } + if (q.isBlank()) emptyList() else listOf(Salto("", t("Buscar «{}» dentro del texto").replace("{}", q.trim()), Iconos.buscar) { nav.ir(Ruta.Buscar(q.trim())) })
    var sel by remember(n) { mutableIntStateOf(0) }
    fun hacer(s: Salto) { Pc.cerrarSalto(); s.accion() }
    var dentro by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dentro = true }
    val sale by androidx.compose.animation.core.animateFloatAsState(if (dentro) 1f else 0f, androidx.compose.animation.core.spring(0.8f, 520f), label = "salto")
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f * sale.coerceIn(0f, 1f))).clickable(remember { MutableInteractionSource() }, null) { Pc.cerrarSalto() }, contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.padding(top = 90.dp, bottom = 40.dp, start = 24.dp, end = 24.dp).graphicsLayer { alpha = sale.coerceIn(0f, 1f); scaleX = 0.96f + 0.04f * sale; scaleY = scaleX; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f) }
                .widthIn(max = 600.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(p.solido).clickable(enabled = false) {}.padding(14.dp),
        ) {
            Campo(q, { q = it }, t("Capítulo, personaje, pantalla o acción…"), Modifier.fillMaxWidth().onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Enter, Key.NumPadEnter -> { hallados.getOrNull(sel)?.let { hacer(it) }; true }
                    Key.DirectionDown -> { if (hallados.isNotEmpty()) sel = (sel + 1) % hallados.size; true }
                    Key.DirectionUp -> { if (hallados.isNotEmpty()) sel = (sel - 1 + hallados.size) % hallados.size; true }
                    Key.Escape -> { Pc.cerrarSalto(); true }
                    else -> false
                }
            }, icono = Iconos.buscar, foco = foco)
            Spacer(Modifier.height(6.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                hallados.forEachIndexed { i, s ->
                    if (s.grupo.isNotEmpty() && (i == 0 || hallados[i - 1].grupo != s.grupo)) Text(s.grupo, style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp))
                    val a1 = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                    if (i == sel) LaunchedEffect(sel, n) { runCatching { a1.bringIntoView() } }
                    Row(
                        Modifier.fillMaxWidth().bringIntoViewRequester(a1).clip(RoundedCornerShape(14.dp)).background(if (i == sel) p.control else Color.Transparent)
                            // El ratón mueve la misma marca que las flechas (solo si se mueve de verdad, no al correrse la lista).
                            .pointerInput(i, n) { awaitPointerEventScope { while (true) if (awaitPointerEvent().type == PointerEventType.Move) sel = i } }
                            .clickable(remember { MutableInteractionSource() }, null) { hacer(s) }.height(42.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(s.icono, null, tint = p.texto, modifier = Modifier.size(18.dp))
                        TextoPropio(s.nombre, style = if (i == sel) Tipo.fuerte else Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
                        if (s.tipo.isNotEmpty()) TextoPropio(s.tipo, style = Tipo.pequeno, color = p.texto2, maxLines = 1, modifier = Modifier.widthIn(max = 220.dp))
                        if (i == sel) Tecla("Enter", color = p.texto2) else if (s.atajo.isNotEmpty()) Tecla(s.atajo, color = p.texto2)
                    }
                }
            }
        }
    }
}

/** Una hoja del libro abierto: el título si empieza capítulo y el tramo de texto que cabe, o una imagen. */
private class Hoja(val titulo: String?, val texto: AnnotatedString, val escena: String, val inicio: Int, val imagen: String = "")

private suspend fun maquetar(pr: Proyecto, hid: String, textos: Map<String, String>, medidor: TextMeasurer, estilo: TextStyle, sangria: TextIndent, anchoPx: Int, altoPx: Int, tituloPx: Int): List<Hoja> = buildList {
    pr.escenasDe(hid).groupBy { it.second.id }.values.forEach { escenas ->
        var titulo: String? = escenas.first().second.titulo
        escenas.forEach { (_, _, e) ->
            var desplazado = 0
            var trozo = AnnotatedString.Builder()
            suspend fun volcar() {
                val texto = trozo.toAnnotatedString()
                trozo = AnnotatedString.Builder()
                if (texto.isEmpty()) return
                // Se mide en el hilo de la ventana (Skia no es seguro fuera), cediendo el paso entre tramos.
                yield()
                val t = medidor.measure(texto, estilo, constraints = Constraints(maxWidth = anchoPx))
                val inicios = texto.paragraphStyles.map { it.start }.toSet()
                var linea = 0
                while (linea < t.lineCount) {
                    val tope = t.getLineTop(linea) + altoPx - (if (titulo != null) tituloPx else 0)
                    var fin = linea
                    while (fin + 1 < t.lineCount && t.getLineBottom(fin + 1) <= tope) fin++
                    val desde = t.getLineStart(linea)
                    var parte = texto.subSequence(desde, t.getLineEnd(fin))
                    // El trozo que sigue de la hoja anterior no lleva sangría: si no, ocuparía una línea más.
                    if (desde !in inicios) parte = AnnotatedString(parte.text, parte.spanStyles, parte.paragraphStyles.mapIndexed { i, r -> if (i == 0) AnnotatedString.Range(r.item.copy(textIndent = TextIndent.None), r.start, r.end) else r })
                    add(Hoja(titulo, parte, e.id, desplazado + desde))
                    titulo = null
                    linea = fin + 1
                }
                desplazado += texto.length
            }
            Marcado.bloques(textos[e.id].orEmpty()).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> trozo.withStyle(ParagraphStyle(textIndent = sangria)) { append(tramosAnotados(b.tramos)) }
                    is Bloque.Titulo -> trozo.withStyle(ParagraphStyle(textAlign = TextAlign.Center)) { append(b.texto) }
                    Bloque.Corte -> trozo.withStyle(ParagraphStyle(textAlign = TextAlign.Center)) { append("*   *   *") }
                    Bloque.Vacio -> trozo.withStyle(ParagraphStyle()) { append(" ") }
                    is Bloque.Imagen -> { volcar(); add(Hoja(titulo, AnnotatedString(""), e.id, desplazado, b.ruta)); titulo = null }
                }
            }
            volcar()
        }
    }
}

/** El libro a dos páginas. Se pasa con las flechas del teclado o los botones; [desde] es la escena a la que saltar. */
@Composable
fun LibroAbierto(pr: Proyecto, hid: String, desde: String, salto: Int) {
    val a = app()
    val p = nord
    val prefs by a.preferencias.prefs.collectAsState()
    val fuente = fuenteDe(prefs.fuente).familia
    val estilo = Tipo.prosa.copy(fontFamily = fuente, fontSize = prefs.tamano.sp, lineHeight = (prefs.tamano * prefs.interlineado).sp, color = p.tinta, textAlign = TextAlign.Justify)
    val sangria = if (prefs.sangria) TextIndent((prefs.tamano * 1.2f).sp) else TextIndent.None
    val medidor = rememberTextMeasurer(cacheSize = 0)
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(p.tarjeta).padding(horizontal = 40.dp, vertical = 24.dp)) {
        val densidad = LocalDensity.current
        val anchoHoja = (maxWidth - 48.dp) / 2
        val anchoPx = with(densidad) { anchoHoja.roundToPx() }
        val altoPx = with(densidad) { (maxHeight - 40.dp - (prefs.tamano * prefs.interlineado).dp).roundToPx() }
        val tituloPx = with(densidad) { 96.dp.roundToPx() }
        // Fuera del hilo de la ventana y con un respiro: una novela larga no la congela al cambiar de tamaño.
        val listas by produceState<List<Hoja>?>(null, pr.modificado, hid, anchoPx, altoPx, estilo, sangria) {
            delay(200)
            val textos = withContext(Dispatchers.IO) { pr.escenasDe(hid).associate { it.third.id to a.repo.texto(it.third.id) } }
            value = maquetar(pr, hid, textos, medidor, estilo, sangria, anchoPx, altoPx, tituloPx)
        }
        val hojas = listas.orEmpty()
        var par by remember { mutableIntStateOf(0) }
        // Dónde se está leyendo (escena y letra), para seguir ahí aunque cambie el tamaño.
        var marca by remember { mutableStateOf(desde to 0) }
        var saltado by remember { mutableIntStateOf(-1) }
        LaunchedEffect(salto, hojas) {
            if (hojas.isEmpty()) return@LaunchedEffect
            val orden = pr.escenasDe(hid).map { it.third.id }
            val i = if (saltado != salto) {
                saltado = salto
                val k = orden.indexOf(desde).coerceAtLeast(0)
                hojas.indexOfFirst { orden.indexOf(it.escena) >= k }.let { if (it < 0) hojas.lastIndex else it }
            } else hojas.indexOfLast { it.escena == marca.first && it.inicio <= marca.second }.coerceAtLeast(0)
            par = i / 2
            hojas.getOrNull(i)?.let { marca = it.escena to it.inicio }
        }
        val ultimo = ((hojas.size - 1) / 2).coerceAtLeast(0)
        val actual = par.coerceIn(0, ultimo)
        fun pasar(d: Int) {
            if (hojas.isEmpty()) return
            par = (actual + d).coerceIn(0, ultimo)
            hojas.getOrNull(par * 2)?.let { marca = it.escena to it.inicio }
        }
        // Las flechas van por fuera de los botones: al hacer clic en uno, las teclas siguen llegando.
        key(salto, Pc.devolverFoco) { Column(Modifier.fillMaxSize().flechas({ pasar(-1) }, { pasar(1) })) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                if (hojas.isEmpty()) Text(if (listas == null) "Maquetando…" else "Esta historia todavía no tiene texto.", style = Tipo.pequeno, color = p.tenue)
                else for (k in 0..1) {
                    Column(Modifier.width(anchoHoja).fillMaxHeight()) {
                        val h = hojas.getOrNull(actual * 2 + k)
                        if (h != null) {
                            h.titulo?.let { TextoPropio(it, style = Tipo.titulo.copy(fontFamily = fuente), color = p.texto, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().height(96.dp)) }
                            if (h.imagen.isNotEmpty()) ImagenArchivo(a.repo.archivo(h.imagen), Modifier.fillMaxWidth().weight(1f), lado = 1200, escala = ContentScale.Fit)
                            else Text(h.texto, style = estilo, overflow = TextOverflow.Clip)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Iconos.atras, t("Atrás"), tint = p.texto, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable { pasar(-1) }.padding(7.dp))
                Text("${actual * 2 + 1} / ${hojas.size.coerceAtLeast(1)}", style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = Modifier.padding(horizontal = 14.dp))
                Icon(Iconos.derecha, t("Siguiente"), tint = p.texto, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable { pasar(1) }.padding(7.dp))
            }
        } }
    }
}
