package com.saerling.codice.ui

import androidx.compose.foundation.layout.FlowRow
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.formato.Bloque
import com.saerling.codice.formato.Exportador
import com.saerling.codice.formato.FormatoExportacion
import com.saerling.codice.formato.Marcado
import com.saerling.codice.formato.Pdf
import com.saerling.codice.formato.Tramo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun tramosAnotados(t: List<Tramo>): AnnotatedString = buildAnnotatedString {
    t.forEach { r -> withStyle(SpanStyle(fontWeight = if (r.negrita) FontWeight.Bold else null, fontStyle = if (r.cursiva) FontStyle.Italic else null)) { append(r.texto) } }
}

/** Leer la historia: como libro, en tarjetas, como novela visual o paginada igual que el PDF. */
@Composable
fun PantallaLectura(nav: Navegador, historiaId: String, escenaId: String, modoInicial: Int) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var modo by remember { mutableIntStateOf(modoInicial) }
    val hid = historiaId.ifBlank { pr.historia?.id.orEmpty() }
    val escenas = pr.escenasDe(hid)
    val inicio = escenas.indexOfFirst { it.third.id == escenaId }.coerceAtLeast(0)

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.atras, t("Volver"), tint = p.texto, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { nav.atras() }.padding(9.dp))
            TextoPropio(pr.historias.firstOrNull { it.id == hid }?.titulo ?: pr.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f), maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().columna(16.dp)) { Segmentado(listOf(t("Libro"), t("Tarjetas"), t("Novela visual"), t("Página")), modo) { modo = it } }
        Spacer(Modifier.height(8.dp))
        if (escenas.isEmpty()) { Vacio("Esta historia todavía no tiene escenas."); return@Column }
        var desde by remember { mutableStateOf(escenaId) }
        var salto by remember { mutableIntStateOf(0) }
        when (modo) {
            0 -> if (enPc()) Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(210.dp).verticalScroll(rememberScrollState())) {
                    Etiqueta(t("Índice"), Modifier.padding(bottom = 6.dp))
                    escenas.forEach { (cod, _, e) ->
                        TextoPropio("$cod · ${e.titulo}", style = Tipo.pequeno, color = if (e.id == desde) p.acento else p.texto, maxLines = 2, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { desde = e.id; salto++ }.padding(8.dp))
                    }
                }
                Box(Modifier.weight(1f)) { LibroAbierto(pr, hid, desde, salto) }
            } else VistaLibro(pr, hid, inicio)
            1 -> VistaTarjetas(pr, hid, inicio, abrir = { nav.ir(Ruta.Editor(it)) })
            2 -> NovelaVisual(pr, hid, inicio)
            else -> VistaPagina(pr, hid)
        }
    }
}

@Composable
private fun VistaLibro(pr: Proyecto, hid: String, inicio: Int) {
    val a = app()
    val p = nord
    val prefs by a.preferencias.prefs.collectAsState()
    val fuente = fuenteDe(prefs.fuente).familia
    val estilo = Tipo.prosa.copy(fontFamily = fuente, fontSize = prefs.tamano.sp, lineHeight = (prefs.tamano * prefs.interlineado).sp, color = p.tinta, textIndent = if (prefs.sangria) TextIndent((prefs.tamano * 1.2f).sp) else TextIndent.None, textAlign = TextAlign.Justify)
    val escenas = pr.escenasDe(hid)
    val estado = rememberLazyListState(initialFirstVisibleItemIndex = inicio)
    LazyColumn(Modifier.fillMaxSize(), state = estado, horizontalAlignment = Alignment.CenterHorizontally) {
        items(escenas.size) { i ->
            val (_, cap, e) = escenas[i]
            Column(Modifier.widthIn(max = prefs.anchoTexto.dp).fillMaxWidth().padding(horizontal = 24.dp)) {
                if (cap.escenas.firstOrNull()?.id == e.id) {
                    TextoPropio(cap.titulo, style = Tipo.titulo.copy(fontFamily = fuente), color = p.texto, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 26.dp))
                } else TextoPropio("*   *   *", style = estilo, color = p.tenue, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
                BloquesTexto(a.repo.texto(e.id), estilo, a.repo::archivo)
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
fun BloquesTexto(md: String, estilo: androidx.compose.ui.text.TextStyle, archivo: (String) -> File) {
    val p = nord
    Marcado.bloques(md).forEach { b ->
        when (b) {
            is Bloque.Parrafo -> Text(tramosAnotados(b.tramos), style = estilo, modifier = Modifier.fillMaxWidth())
            Bloque.Corte -> TextoPropio("*   *   *", style = estilo.copy(textIndent = TextIndent.None), color = p.tenue, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
            Bloque.Vacio -> Spacer(Modifier.height((estilo.lineHeight.value).dp))
            is Bloque.Titulo -> TextoPropio(b.texto, style = estilo.copy(fontWeight = FontWeight.Bold, textIndent = TextIndent.None), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            is Bloque.Imagen -> ImagenArchivo(archivo(b.ruta), Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(12.dp)), lado = 1200, escala = ContentScale.FillWidth)
        }
    }
}

@Composable
private fun VistaTarjetas(pr: Proyecto, hid: String, inicio: Int, abrir: (String) -> Unit) {
    val a = app()
    val p = nord
    val escenas = pr.escenasDe(hid)
    val estado = rememberPagerState(initialPage = inicio) { escenas.size }
    val alcance = rememberCoroutineScope()
    HorizontalPager(estado, Modifier.fillMaxSize().flechas({ alcance.launch { estado.animateScrollToPage((estado.currentPage - 1).coerceAtLeast(0)) } }, { alcance.launch { estado.animateScrollToPage((estado.currentPage + 1).coerceAtMost(escenas.lastIndex)) } }), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 26.dp), pageSpacing = 12.dp) { i ->
        val (cod, cap, e) = escenas[i]
        val pov = povDe(pr, e)
        Column(Modifier.fillMaxSize().padding(vertical = 8.dp).clip(RoundedCornerShape(24.dp)).background(p.tarjeta).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$cod · ${cap.titulo}", style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = Modifier.weight(1f))
                ChipEstado(e.estado)
            }
            TextoPropio(e.titulo, style = Tipo.titulo.copy(fontSize = Tipo.titulo.fontSize * 0.8f), color = p.texto, modifier = Modifier.padding(vertical = 8.dp))
            if (pov != null) Text("POV · ${pov.nombre}", style = Tipo.pequeno, color = colorDe(pov, p), traducir = false)
            if (e.sinopsis.isNotBlank()) TextoPropio(e.sinopsis, style = Tipo.pequeno.copy(fontStyle = FontStyle.Italic), color = p.tenue, modifier = Modifier.padding(vertical = 6.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                BloquesTexto(a.repo.texto(e.id), Tipo.prosa.copy(color = p.tinta, fontSize = 15.sp, lineHeight = 24.sp), a.repo::archivo)
            }
            Boton(t("Editar esta escena"), Modifier.fillMaxWidth().padding(top = 8.dp), icono = Iconos.pluma) { abrir(e.id) }
        }
    }
}

/** Una línea a la vez: narración en el centro y diálogos con el retrato y el color de quien habla. */
@Composable
private fun NovelaVisual(pr: Proyecto, hid: String, inicio: Int) {
    val a = app()
    val p = nord
    data class Linea(val texto: AnnotatedString, val hablante: String?)
    val lineas = remember(pr.capitulos, hid, inicio) {
        pr.escenasDe(hid).drop(inicio).flatMap { (_, _, e) ->
            val texto = a.repo.texto(e.id)
            val dialogos = Dialogos.analizar(texto, pr.personajes(), e.dialogos).associateBy { it.inicio }
            var pos = 0
            texto.split('\n').mapNotNull { l ->
                val ini = pos; pos += l.length + 1
                if (l.isBlank() || Marcado.esCorte(l) || Marcado.imagenDe(l) != null) return@mapNotNull null
                val d = dialogos[ini]
                if (d != null) Linea(AnnotatedString(d.dicho.ifBlank { l }), d.hablanteId) else Linea(tramosAnotados(Marcado.tramos(l.trim())), null)
            }
        }
    }
    var i by remember { mutableIntStateOf(0) }
    if (lineas.isEmpty()) { Vacio("No hay texto que mostrar."); return }
    val actual = lineas[i.coerceIn(0, lineas.lastIndex)]
    val e = actual.hablante?.let { pr.entidad(it) }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, colorDe(e, p).copy(alpha = if (e != null) 0.25f else 0.05f))))
            .flechas({ if (i > 0) i-- }, { if (i < lineas.lastIndex) i++ })
            .clickable { if (i < lineas.lastIndex) i++ },
    ) {
        Text("${i + 1} / ${lineas.size}", style = Tipo.diminuto, color = p.tenue, traducir = false, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp))
        if (e != null) {
            Column(Modifier.align(Alignment.Center).padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (e.imagen.isNotBlank()) ImagenArchivo(a.repo.archivo(e.imagen), Modifier.size(180.dp).clip(RoundedCornerShape(90.dp)), lado = 600)
                else MiniaturaFicha(pr, e, 140.dp)
            }
        }
        AnimatedContent(actual, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), label = "vn") { l ->
            val h = l.hablante?.let { pr.entidad(it) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.vidrio).padding(18.dp)) {
                if (h != null) TextoPropio(h.nombre, style = Tipo.fuerte, color = colorDe(h, p), modifier = Modifier.padding(bottom = 6.dp))
                Text(l.texto, style = Tipo.prosa.copy(color = p.tinta, fontStyle = if (h == null) FontStyle.Italic else FontStyle.Normal, textAlign = if (h == null) TextAlign.Center else TextAlign.Start), modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.align(Alignment.TopStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(t("Atrás"), TonoChip.NEUTRO, Iconos.atras) { if (i > 0) i-- }
            Chip(t("Al inicio")) { i = 0 }
        }
    }
}

/** Las páginas reales del PDF, para ver el libro como quedará impreso. */
@Composable
private fun VistaPagina(pr: Proyecto, hid: String) {
    val a = app()
    val p = nord
    val ctx = LocalContext.current
    val prefs by a.preferencias.prefs.collectAsState()
    var carta by remember { mutableStateOf(false) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var paginas by remember { mutableIntStateOf(0) }
    val bloqueo = remember { Any() }
    LaunchedEffect(carta, pr.modificado) {
        withContext(Dispatchers.IO) {
            val f = File(ctx.cacheDir, "pagina.pdf")
            val libro = Exportador.libro(pr, hid, a.repo::texto, { a.repo.archivo(it).takeIf { f0 -> f0.exists() }?.readBytes() })
            val fuente = fuenteDe(prefs.fuente)
            f.outputStream().use { Pdf.generar(ctx, libro, it, fuente.recurso, fuente.italica, if (carta) Pdf.CARTA else Pdf.A5, prefs.espacioParrafos) }
            synchronized(bloqueo) {
                renderer?.close()
                renderer = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY))
            }
            paginas = renderer?.pageCount ?: 0
        }
    }
    DisposableEffect(Unit) { onDispose { synchronized(bloqueo) { renderer?.close() } } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (paginas > 0) "$paginas ${t("páginas")}" else t("Maquetando…"), style = Tipo.pequeno, color = p.tenue, traducir = false, modifier = Modifier.weight(1f))
            Chip("A5", elegido(!carta)) { carta = false }
            Spacer(Modifier.width(6.dp))
            Chip(t("Carta"), elegido(carta)) { carta = true }
        }
        val r = renderer
        if (r != null) LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(paginas) { i ->
                var bmp by remember(r, i) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(r, i) {
                    bmp = withContext(Dispatchers.IO) {
                        synchronized(bloqueo) {
                            runCatching {
                                r.openPage(i).use { pg ->
                                    Bitmap.createBitmap(pg.width * 2, pg.height * 2, Bitmap.Config.ARGB_8888).also { b ->
                                        b.eraseColor(android.graphics.Color.WHITE)
                                        pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    }
                                }
                            }.getOrNull()
                        }
                    }
                }
                Box(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 18.dp).aspectRatio(if (carta) 612f / 792f else 420f / 595f).background(Color.White)) {
                    bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

// =====================================================================
// Exportar
// =====================================================================

@Composable
fun PantallaExportar(nav: Navegador, historiaId: String) {
    val a = app()
    val p = nord
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val pr by a.repo.proyecto.collectAsState()
    val prefs by a.preferencias.prefs.collectAsState()
    var hid by remember { mutableStateOf(historiaId.ifBlank { pr.historia?.id.orEmpty() }) }
    var formato by remember { mutableStateOf(FormatoExportacion.DOCX) }
    var certificado by remember { mutableStateOf(false) }
    var numerar by remember { mutableStateOf(false) }
    var conPortada by remember { mutableStateOf(true) }
    var conPartes by remember { mutableStateOf(true) }
    val imagenPortada = (pr.historias.firstOrNull { it.id == hid }?.portada.orEmpty().ifBlank { pr.portada }).takeIf { it.isNotBlank() && a.repo.archivo(it).exists() }
    val elegirPortada = rememberElegirImagen { b -> a.repo.actualizar { it.copy(portada = a.repo.guardarImagen(b)) } }
    var elegidos by remember(hid) { mutableStateOf(pr.capitulosDe(hid).map { it.id }.toSet()) }
    var autor by remember { mutableStateOf(pr.autor) }
    var carta by remember { mutableStateOf(false) }

    fun libro() = Exportador.libro(pr.copy(autor = autor), hid, a.repo::texto, { a.repo.archivo(it).takeIf { f -> f.exists() }?.readBytes() }, elegidos, certificado, conPortada).copy(numerarCapitulos = numerar, conPartes = conPartes, fuente = fuenteDe(prefs.fuente).nombre, espacioParrafos = prefs.espacioParrafos)
    val guardar = rememberCrearArchivo("*/*") { uri ->
        alcance.launch(Dispatchers.IO) {
            try {
                if (autor != pr.autor) a.repo.actualizar { it.copy(autor = autor) }
                val l = libro()
                a.contentResolver.openOutputStream(uri)?.use { out ->
                    when (formato) {
                        FormatoExportacion.DOCX -> Exportador.docx(l, out)
                        FormatoExportacion.EPUB -> Exportador.epub(l, out)
                        FormatoExportacion.PDF -> fuenteDe(prefs.fuente).let { f -> Pdf.generar(ctx, l, out, f.recurso, f.italica, if (carta) Pdf.CARTA else Pdf.A5, prefs.espacioParrafos) }
                        FormatoExportacion.HTML -> out.write(Exportador.html(l).toByteArray())
                        FormatoExportacion.MD -> out.write(Exportador.markdown(l).toByteArray())
                        FormatoExportacion.TXT -> out.write(Exportador.textoPlano(l).toByteArray())
                    }
                }
                if (ES_PC) avisarGuardado(a, ctx, uri) else a.avisar("Exportado.")
            } catch (e: Exception) { a.avisar("No se pudo exportar: ${e.message}") }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado(t("Exportar"), volver = { nav.atras() })
        if (pr.historias.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pr.historias.forEach { h -> Chip(h.titulo, elegido(h.id == hid)) { hid = h.id } }
        }
        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Para AO3"), Modifier.padding(bottom = 4.dp))
            Text("Copia cada capítulo en HTML y pégalo en el editor HTML de AO3: conserva negritas, cursivas, cortes y los espacios entre párrafos.", style = Tipo.pequeno, color = p.tenue)
            pr.capitulosDe(hid).forEachIndexed { i, c ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Acciones.copiarParaAo3(a, pr, c.id) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.width(24.dp), traducir = false)
                    TextoPropio(c.titulo, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
                    Icon(Iconos.copiar, t("Copiar"), tint = p.acento, modifier = Modifier.size(18.dp))
                }
            }
        }
        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Manuscrito"), Modifier.padding(bottom = 6.dp))
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FormatoExportacion.entries.forEach { f -> Chip(f.nombre, elegido(formato == f)) { formato = f } }
            }
            Campo(autor, { autor = it }, t("Autor o seudónimo"), Modifier.fillMaxWidth(), rotulo = true)
            if (formato == FormatoExportacion.PDF) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("A5", elegido(!carta)) { carta = false }
                Chip(t("Carta"), elegido(carta)) { carta = true }
            }
            // La portada, a la vista: así se sabe qué va a salir.
            if (formato != FormatoExportacion.TXT && formato != FormatoExportacion.MD) {
                if (imagenPortada != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ImagenArchivo(a.repo.archivo(imagenPortada), Modifier.width(38.dp).height(54.dp).clip(RoundedCornerShape(8.dp)), lado = 160)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) { FilaInterruptor(t("Portada"), t("Tu imagen, a página entera al principio"), Iconos.imagen, conPortada) { conPortada = it } }
                } else FilaIr(Iconos.imagen, t("Añadir una portada"), t("Una imagen para la primera página")) { elegirPortada() }
            }
            if (pr.capitulosDe(hid).any { it.parte.isNotBlank() }) FilaInterruptor(t("Partes"), t("Cada parte con su propia página"), Iconos.capas, conPartes) { conPartes = it }
            FilaInterruptor(t("Numerar capítulos"), null, Iconos.lineas, numerar) { numerar = it }
            FilaInterruptor(t("Certificado de autoría"), t("Una página final con lo que Códice sabe de cierto: qué se escribió aquí, qué se importó o se pegó, cómo se usó la IA y una huella para comprobar el texto."), Iconos.escudo, certificado) { certificado = it }
            Etiqueta(t("Capítulos"), Modifier.padding(top = 8.dp, bottom = 4.dp))
            pr.capitulosDe(hid).forEach { c ->
                Row(Modifier.fillMaxWidth().then(if (ES_PC) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier).clickable { elegidos = if (c.id in elegidos) elegidos - c.id else elegidos + c.id }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (c.id in elegidos) Iconos.ok else Iconos.mas, null, tint = if (c.id in elegidos) p.verde else p.tenue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    TextoPropio(c.titulo, style = Tipo.cuerpo, color = p.texto)
                }
            }
            Spacer(Modifier.height(10.dp))
            Boton("${t("Exportar")} ${formato.nombre}", Modifier.fillMaxWidth(), principal = true, icono = Iconos.exportar, habilitado = elegidos.isNotEmpty()) {
                val titulo = pr.historias.firstOrNull { it.id == hid }?.titulo ?: pr.titulo
                guardar("$titulo.${formato.extension}")
            }
            Text("La vista «Página» de Leer muestra el PDF tal como saldrá.", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
