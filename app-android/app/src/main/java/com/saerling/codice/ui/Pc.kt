package com.saerling.codice.ui

/* La forma de escritorio (versión A de la muestra): menú lateral, columnas y libro a dos páginas.
   Solo se usa en el PC (ES_PC) con la ventana ancha; en el celular y la tablet no cambia nada. */

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.LineHeightStyle
import com.saerling.codice.estilo.VozAlta
import com.saerling.codice.util.Voz
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.ContentScale
import com.saerling.codice.estilo.Menciones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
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
    /** El menú cabe, pero con lo justo: las rejillas ponen una columna menos. */
    var angosto by mutableStateOf(false)
    /** «Buscar o saltar a…» (Ctrl + K). */
    var saltar by mutableStateOf(false)
    /** La lista de capítulos al lado de la hoja: null sigue al ancho de la ventana; su botón la fija. */
    var indice by mutableStateOf<Boolean?>(null)
    /** El margen de la derecha está a la vista: la hoja no repite ahí los avisos de la Musa. */
    var margen by mutableStateOf(false)
    /** Sube al cerrar «Buscar…» sin ir a ningún lado: la hoja o el libro vuelven a tomar el teclado. */
    var devolverFoco by mutableStateOf(0)
    /** Solo en el PC: arregla la hoja recién medida para que pintarla no la mida otra vez. */
    var alMedir: ((androidx.compose.ui.text.TextLayoutResult) -> Unit)? = null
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
        Modifier.fillMaxWidth().then(if (activo) Modifier.shadow(3.dp, forma, ambientColor = Color(0x40000000), spotColor = Color(0x40000000)) else Modifier).clip(forma).background(if (!activo) Color.Transparent else if (p.claro) p.solido else lerp(p.solido, p.texto, 0.13f))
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
        else if (atajo.isNotEmpty()) Text(atajo, modifier = Modifier.padding(start = 8.dp), maxLines = 1, style = Tipo.diminuto, color = p.texto2, traducir = false)
    }
}

private fun seguirEscribiendo(a: com.saerling.codice.CodiceApp, nav: Navegador, pr: Proyecto) {
    val id = pr.ultimaEscenaId.takeIf { pr.escena(it) != null } ?: pr.capitulosDe(pr.historia?.id.orEmpty()).firstOrNull()?.let { a.repo.hojaDeCapitulo(it.id) }
    if (id == null) { crearCapitulo(a, nav); return }
    if ((nav.actual as? Ruta.Editor)?.escenaId != id) nav.ir(Ruta.Editor(id))
}

@Composable
fun MenuLateral(nav: Navegador, estante: Boolean = true) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val r = nav.actual
    val ia = !pr.ajustes.iaApagada
    val manuscrito = r == Ruta.Manuscrito || r is Ruta.Editor || r is Ruta.Buscar || r is Ruta.Versiones || r is Ruta.Exportar || r == Ruta.Papelera
    val mundo = r == Ruta.Mundo || r is Ruta.ListaMundo || r is Ruta.Ficha || r == Ruta.LineaTiempo || r == Ruta.Estaturas || r == Ruta.Reparto || r == Ruta.Plantillas
    var novelas by remember { mutableStateOf(false) }
    var crear by remember { mutableStateOf(false) }
    Row(Modifier.width(if (estante) ANCHO_MENU else ANCHO_MENU - 73.dp).fillMaxHeight()) {
        if (estante) Column(
            Modifier.width(72.dp).fillMaxHeight().background(p.tarjeta).verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) { Estante(nav) }
        if (estante) Box(Modifier.width(1.dp).fillMaxHeight().background(p.linea))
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
        Column(Modifier.width(204.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                    ConMenu({ menuDeFicha(a, nav, e) }) { Row(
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
                    } }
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
    // Fuera del hilo de la ventana: se repite con cada guardado y no puede frenar lo que se teclea.
    val palabras = pr.escena(escenaId)?.modificada
    val salen by produceState<List<Entidad>>(emptyList(), escenaId, palabras, pr.entidades) { value = withContext(Dispatchers.IO) { Menciones.en(a.repo.texto(escenaId), pr.personajes()) } }
    Column(Modifier.fillMaxSize().sinFoco().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp)) {
        if (avisos.isEmpty()) Text("Sin avisos en este capítulo.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(6.dp))
        avisos.forEach { av -> key(av.id) { TarjetaAviso(av, irA = { nav.reemplazar(Ruta.Editor(it)) }) } }
        if (salen.isNotEmpty()) {
            Etiqueta("En este capítulo", Modifier.padding(top = 14.dp, bottom = 4.dp))
            salen.forEach { e ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { EditorAbierto.ficha = e.id }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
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
fun PanelRelacion(nav: Navegador, e: Entidad, pr: Proyecto, alCerrar: () -> Unit, alUnir: () -> Unit, alEditar: (com.saerling.codice.datos.Relacion) -> Unit) {
    val p = nord
    val a = app()
    val forma = RoundedCornerShape(28.dp)
    Column(Modifier.width(320.dp).shadow(20.dp, forma).clip(forma).background(p.solido).border(1.dp, p.linea, forma).pointerInput(Unit) { detectTapGestures {} }.padding(8.dp)) {
        Box(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(20.dp)).background(colorVivo(e))) {
            if (e.imagen.isNotBlank()) ImagenArchivo(a.repo.archivo(e.imagen), Modifier.fillMaxSize(), lado = 600)
            else TextoPropio(e.nombre.take(1).uppercase(), style = Tipo.portada, color = TINTA_RETRATO, modifier = Modifier.align(Alignment.Center))
            Pista(t("Cerrar"), "Esc", Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Box(Modifier.toque(alPulsar = alCerrar).size(32.dp).clip(CircleShape).background(p.solido), contentAlignment = Alignment.Center) { Icon(Iconos.cerrar, t("Cerrar"), tint = p.texto, modifier = Modifier.size(16.dp)) }
            }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 10.dp)) {
            TextoPropio(e.nombre, style = Tipo.subtitulo, color = p.texto)
            val quien = listOf(e.rol.takeIf { it.isNotBlank() }?.let { t(it) }, e.alias.firstOrNull()).filterNot { it.isNullOrBlank() }.joinToString(" · ")
            if (quien.isNotBlank()) TextoPropio(quien, style = Tipo.pequeno, color = p.tenue)
            if (e.descripcion.isNotBlank()) TextoPropio(e.descripcion, style = Tipo.pequeno, color = p.texto2, maxLines = 4, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            pr.relacionesDe(e.id).forEach { v ->
                val otro = pr.entidad(if (v.a == e.id) v.b else v.a) ?: return@forEach
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { alEditar(v) }.padding(8.dp), verticalAlignment = Alignment.Top) {
                    Retrato(otro, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        TextoPropio(otro.nombre, style = Tipo.fuerte, color = p.texto)
                        TextoPropio(dichoDesde(pr, v, e), style = Tipo.diminuto, color = colorVinculo(v.tipo, p))
                        if (v.nota.isNotBlank()) TextoPropio(v.nota, style = Tipo.pequeno, color = p.texto2, maxLines = 3)
                        if (v.cita.isNotBlank()) TextoPropio("«${v.cita}»", style = Tipo.pequeno, color = p.texto2, maxLines = 3)
                        if (pr.escena(v.escena) != null) Text("Abrir en el capítulo", style = Tipo.diminuto, color = p.acento, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { abrirFragmento(a.repo, nav, v.escena, v.cita) }.padding(vertical = 4.dp))
                    }
                }
            }
            if (pr.relacionesDe(e.id).isEmpty()) Text("Todavía no tiene vínculos.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(8.dp))
        }
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton("Vínculo", Modifier.weight(1f), pequeno = true, icono = Iconos.mas, alPulsar = alUnir)
            Boton("Abrir ficha", Modifier.weight(1f), pequeno = true) { nav.ir(Ruta.Ficha(e.id)) }
        }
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
    AjustesPc.lista.forEach { x -> add(Salto("Ajustes", t(x.first), Iconos.ajustes) { nav.ir(Ruta.Ajuste(x.first)) }) }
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
            val con = todos.map { it to nota(it) }.filter { it.second < 9 }.sortedWith(compareBy({ it.second }, { it.first.grupo == "Ajustes" })) // a igual parecido, primero el sitio y luego su ajuste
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
private class Hoja(val titulo: String?, val texto: AnnotatedString, val escena: String, val inicio: Int, val imagen: String = "", val sigue: Boolean = false)

private suspend fun maquetar(pr: Proyecto, hid: String, textos: Map<String, String>, medidor: TextMeasurer, estilo: TextStyle, sangria: TextIndent, espacio: Boolean, anchoPx: Int, altoPx: Int, tituloPx: Int): List<Hoja> = buildList {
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
                    // El espacio entre párrafos no abre una hoja.
                    if (espacio && linea > 0 && texto.subSequence(t.getLineStart(linea), t.getLineEnd(linea)).isBlank()) { linea++; continue }
                    val tope = t.getLineTop(linea) + altoPx - (if (titulo != null) tituloPx else 0)
                    var fin = linea
                    while (fin + 1 < t.lineCount && t.getLineBottom(fin + 1) <= tope) fin++
                    val desde = t.getLineStart(linea)
                    var parte = texto.subSequence(desde, t.getLineEnd(fin))
                    // El trozo que sigue de la hoja anterior no lleva sangría: si no, ocuparía una línea más.
                    if (desde !in inicios) parte = AnnotatedString(parte.text, parte.spanStyles, parte.paragraphStyles.mapIndexed { i, r -> if (i == 0) AnnotatedString.Range(r.item.copy(textIndent = TextIndent.None), r.start, r.end) else r })
                    add(Hoja(titulo, parte, e.id, desplazado + desde, sigue = desde !in inicios))
                    titulo = null
                    linea = fin + 1
                }
                desplazado += texto.length
            }
            Marcado.bloques(textos[e.id].orEmpty()).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> trozo.withStyle(ParagraphStyle(textIndent = sangria)) { append(tramosAnotados(b.tramos)) }.also { if (espacio) trozo.withStyle(ParagraphStyle(lineHeight = estilo.lineHeight * 0.8f)) { append(" ") } }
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

/** El texto de varias hojas seguido, para leerlo en voz alta sabiendo en qué hoja va cada frase. */
private class Lectura(hojas: List<Hoja>, desde: Int) {
    private class Trozo(val ini: Int, val fin: Int, val hoja: Int, val en: Int)
    private val trozos = ArrayList<Trozo>()
    val frases: List<VozAlta.Frase>
    init {
        val sb = StringBuilder()
        for (i in desde until hojas.size) {
            val h = hojas[i]
            h.titulo?.let { sb.append("\n\n"); trozos.add(Trozo(sb.length, sb.length + it.length, i, -1)); sb.append(it).append("\n") }
            h.texto.paragraphStyles.forEachIndexed { k, r ->
                if (k > 0 || !h.sigue) sb.append('\n')
                trozos.add(Trozo(sb.length, sb.length + r.end - r.start, i, r.start))
                sb.append(h.texto.text, r.start, r.end)
            }
        }
        frases = VozAlta.frases(sb.toString())
    }
    fun hojaDe(i: Int): Int? = frases.getOrNull(i)?.let { f -> trozos.lastOrNull { it.ini <= f.ini }?.hoja }
    /** Lo que suena, dentro del texto de esa hoja. */
    fun tramos(i: Int, hoja: Int): List<IntRange> = frases.getOrNull(i)?.let { f ->
        trozos.filter { it.hoja == hoja && it.en >= 0 && it.ini < f.fin && it.fin > f.ini }.map { t -> t.en + maxOf(0, f.ini - t.ini) until t.en + minOf(t.fin, f.fin) - t.ini }
    }.orEmpty()
}

/**
 * El libro a dos páginas. Se pasa con las flechas del teclado o de los lados, la rueda o un clic en la hoja; [desde] es la
 * escena a la que saltar y [alVer] avisa cuál está a la vista. Con [leyendo], lo lee en voz alta y pasa solo.
 */
@Composable
fun LibroAbierto(pr: Proyecto, hid: String, desde: String, salto: Int, alVer: (String) -> Unit = {}, leyendo: Boolean = false, alCallar: () -> Unit = {}) {
    val a = app()
    val p = nord
    val ctx = LocalContext.current
    val prefs by a.preferencias.prefs.collectAsState()
    val fuente = fuenteDe(prefs.fuente).familia
    // Cada párrafo con su interlineado entero: recortado, los renglones se juntaban donde cambia el párrafo.
    val estilo = Tipo.prosa.copy(
        fontFamily = fuente, fontSize = prefs.tamano.sp, lineHeight = (prefs.tamano * prefs.interlineado).sp, color = p.tinta, textAlign = TextAlign.Justify,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val sangria = if (prefs.sangria) TextIndent((prefs.tamano * 1.2f).sp) else TextIndent.None
    val medidor = rememberTextMeasurer(cacheSize = 0)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val densidad = LocalDensity.current
        val lado = if (maxWidth < 760.dp) 32.dp else 46.dp
        val anchoLibro = (maxWidth - 112.dp).coerceAtMost((prefs.anchoTexto * 1.7f).dp + lado * 4)
        val anchoHoja = anchoLibro / 2 - lado * 2
        val anchoPx = with(densidad) { anchoHoja.roundToPx() }
        val altoPx = with(densidad) { (maxHeight - 60.dp - 40.dp - 52.dp).roundToPx() }
        val tituloPx = with(densidad) { 96.dp.roundToPx() }
        // Fuera del hilo de la ventana y con un respiro: una novela larga no la congela al cambiar de tamaño.
        val listas by produceState<List<Hoja>?>(null, pr.modificado, hid, anchoPx, altoPx, estilo, sangria, prefs.espacioParrafos) {
            if (value != null) delay(200)
            val textos = withContext(Dispatchers.IO) { pr.escenasDe(hid).associate { it.third.id to a.repo.texto(it.third.id) } }
            value = maquetar(pr, hid, textos, medidor, estilo, sangria, prefs.espacioParrafos, anchoPx, altoPx, tituloPx)
        }
        val hojas = listas.orEmpty()
        var par by remember { mutableIntStateOf(0) }
        // Dónde se está leyendo (escena y letra), para seguir ahí aunque cambie el tamaño.
        var marca by remember { mutableStateOf(desde to 0) }
        var saltado by remember { mutableIntStateOf(-1) }
        val ver by rememberUpdatedState(alVer)
        LaunchedEffect(salto, hojas) {
            if (hojas.isEmpty()) return@LaunchedEffect
            val orden = pr.escenasDe(hid).map { it.third.id }
            val i = if (saltado != salto) {
                saltado = salto
                val k = orden.indexOf(desde).coerceAtLeast(0)
                hojas.indexOfFirst { orden.indexOf(it.escena) >= k }.let { if (it < 0) hojas.lastIndex else it }
            } else hojas.indexOfLast { it.escena == marca.first && it.inicio <= marca.second }.coerceAtLeast(0)
            par = i / 2
            hojas.getOrNull(i)?.let { marca = it.escena to it.inicio; ver(it.escena) }
        }
        val ultimo = ((hojas.size - 1) / 2).coerceAtLeast(0)
        val actual = par.coerceIn(0, ultimo)
        fun irA(x: Int) {
            if (hojas.isEmpty()) return
            par = x.coerceIn(0, ultimo)
            hojas.getOrNull(par * 2)?.let { marca = it.escena to it.inicio; ver(it.escena) }
        }
        fun pasar(d: Int) = irA(actual + d)

        // La voz: empieza en la hoja a la vista y pasa las páginas sola.
        var lectura by remember { mutableStateOf<Lectura?>(null) }
        var suena by remember { mutableIntStateOf(-1) }
        var sonando by remember { mutableStateOf(false) }
        val callar by rememberUpdatedState(alCallar)
        val alSonar by rememberUpdatedState<(Int) -> Unit> { i -> suena = i; sonando = true; lectura?.hojaDe(i)?.let { if (it / 2 != actual) irA(it / 2) } }
        val voz = remember { Voz(ctx, { alSonar(it) }, { sonando = false; callar() }, { m -> sonando = false; callar(); a.avisarYa(m) }, { sonando = false }) }
        DisposableEffect(Unit) { onDispose { voz.cerrar() } }
        fun leer(i: Int) { val l = lectura ?: return; if (l.frases.isEmpty()) return; suena = i.coerceIn(0, l.frases.lastIndex); sonando = true; voz.leer(l.frases.map { it.dicha }, suena, prefs.velocidadVoz) }
        LaunchedEffect(leyendo, hojas) {
            if (!leyendo) { voz.parar(); sonando = false; lectura = null; suena = -1; return@LaunchedEffect }
            if (hojas.isEmpty()) return@LaunchedEffect
            lectura = Lectura(hojas, actual * 2)
            if (lectura!!.frases.isEmpty()) { a.avisarYa("No hay nada que leer."); callar() } else leer(0)
        }

        // Las flechas van por fuera de los botones: al hacer clic en uno, las teclas siguen llegando.
        key(salto, Pc.devolverFoco) { Column(Modifier.fillMaxSize().flechas({ pasar(-1) }, { pasar(1) }), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.weight(1f).fillMaxWidth().sinFoco(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                FlechaLibro(Iconos.atras, "Página anterior", actual > 0) { pasar(-1) }
                val forma = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 18.dp, bottomEnd = 18.dp)
                Box(Modifier.width(anchoLibro).fillMaxHeight().padding(bottom = 10.dp, top = 2.dp)) {
                    // El canto: las hojas que quedan por leer asoman a la derecha.
                    if (actual < ultimo) {
                        Box(Modifier.matchParentSize().offset(8.dp, 8.dp).clip(forma).background(p.solido.copy(alpha = 0.45f)))
                        Box(Modifier.matchParentSize().offset(4.dp, 4.dp).clip(forma).background(lerp(p.solido, p.texto, 0.09f)))
                    }
                    val rueda = remember { longArrayOf(0) }
                    val paso by rememberUpdatedState<(Int) -> Unit> { pasar(it) }
                    Box(
                        Modifier.fillMaxSize().shadow(18.dp, forma, ambientColor = Color(0x40000000), spotColor = Color(0x4D000000)).clip(forma).background(p.solido)
                            .pointerInput(Unit) { detectTapGestures { o -> paso(if (o.x < size.width / 2) -1 else 1) } }
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val d = if (ev.type == PointerEventType.Scroll) ev.changes.first().scrollDelta.y else 0f
                                        // Un giro de la rueda, una página: los que siguen enseguida son el mismo giro.
                                        if (d != 0f && ev.changes.first().uptimeMillis - rueda[0] > 260) { rueda[0] = ev.changes.first().uptimeMillis; paso(if (d > 0) 1 else -1) }
                                    }
                                }
                            },
                    ) {
                        if (hojas.isEmpty()) Box(Modifier.fillMaxWidth(0.5f).fillMaxHeight().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                            Text(if (listas == null) "Maquetando…" else "Esta historia todavía no tiene texto.", style = Tipo.pequeno, color = p.tenue)
                        }
                        else AnimatedContent(
                            actual, Modifier.fillMaxSize(), label = "pagina",
                            transitionSpec = {
                                val s = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(spring(0.86f, 480f)) { with(densidad) { 28.dp.roundToPx() } * s } + fadeIn(tween(170))) togetherWith (slideOutHorizontally(tween(150)) { with(densidad) { -18.dp.roundToPx() } * s } + fadeOut(tween(110))) using null
                            },
                        ) { n ->
                            Row(Modifier.fillMaxSize()) {
                                for (k in 0..1) Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = lado).padding(top = 40.dp)) {
                                    val i = n * 2 + k
                                    val h = hojas.getOrNull(i)
                                    if (h != null) {
                                        h.titulo?.let { TextoPropio(it, style = Tipo.titulo.copy(fontFamily = if (Tipo.titulo.fontFamily == Serif) Serif else fuente), color = p.texto, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().height(96.dp)) }
                                        if (h.imagen.isNotEmpty()) ImagenArchivo(a.repo.archivo(h.imagen), Modifier.fillMaxWidth().weight(1f), lado = 1200, escala = ContentScale.Fit)
                                        else {
                                            val dice = lectura?.tramos(suena, i).orEmpty()
                                            Text(if (dice.isEmpty()) h.texto else AnnotatedString.Builder(h.texto).apply { dice.forEach { addStyle(androidx.compose.ui.text.SpanStyle(background = p.acento.copy(alpha = 0.2f)), it.first, it.last + 1) } }.toAnnotatedString(), style = estilo, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f).requiredWidth(with(densidad) { anchoPx.toDp() })) // el ancho con que se repartió: un píxel menos baja una palabra y corta el último renglón
                                        }
                                        Text("${i + 1}", style = Tipo.diminuto, color = p.tenue, traducir = false, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().height(36.dp))
                                    }
                                }
                            }
                        }
                        // El lomo: la sombra donde se juntan las dos páginas.
                        val sombra = if (p.claro) Color(0xFF3A220A) else Color.Black
                        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color.Transparent, 0.455f to Color.Transparent, 0.5f to sombra.copy(alpha = if (p.claro) 0.2f else 0.5f), 0.545f to Color.Transparent, 1f to Color.Transparent)))
                    }
                }
                FlechaLibro(Iconos.derecha, "Página siguiente", actual < ultimo) { pasar(1) }
            }
            Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                val l = lectura
                if (leyendo && l != null) BarraLectura(
                    suena.coerceAtLeast(0), l.frases.size, sonando, prefs.velocidadVoz, { leer(suena - 1) }, { if (sonando) { voz.parar(); sonando = false } else leer(suena) }, { leer(suena + 1) },
                    {
                        val v = listOf(0.8f, 1f, 1.2f, 1.5f).let { x -> x[(x.indexOfFirst { it >= prefs.velocidadVoz - 0.01f } + 1) % x.size] }
                        a.preferencias.cambiar { it.copy(velocidadVoz = v) }
                        if (sonando) voz.leer(l.frases.map { it.dicha }, suena, v)
                    }, alCallar,
                ) else if (hojas.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val va by animateFloatAsState(if (ultimo == 0) 1f else actual.toFloat() / ultimo, spring(0.85f, 420f), label = "avance")
                    Box(Modifier.width(320.dp).height(6.dp).clip(CircleShape).background(p.control)) { Box(Modifier.fillMaxSize().graphicsLayer { scaleX = va.coerceIn(0f, 1f); transformOrigin = TransformOrigin(0f, 0.5f) }.background(p.acento)) }
                    Text("${if (ultimo == 0) 100 else actual * 100 / ultimo} %", style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = Modifier.width(44.dp))
                }
            }
        } }
    }
}

/** La flecha alta al lado del libro. */
@Composable
private fun FlechaLibro(icono: ImageVector, nombre: String, hay: Boolean, alPulsar: () -> Unit) {
    val p = nord
    Pista(nombre) {
        Box(Modifier.toque(habilitado = hay, alPulsar = alPulsar).size(48.dp, 200.dp).clip(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Icon(icono, t(nombre), tint = p.texto.copy(alpha = if (hay) 1f else 0.25f), modifier = Modifier.size(22.dp))
        }
    }
}
