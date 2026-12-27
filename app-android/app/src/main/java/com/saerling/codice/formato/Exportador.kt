package com.saerling.codice.formato

import com.saerling.codice.datos.Proyecto
import com.saerling.codice.util.Texto
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CapituloLibro(val titulo: String, val parte: String, val escenas: List<String>) {
    val texto: String get() = escenas.joinToString("\n* * *\n") { it.trim('\n') }
}

data class Libro(
    val titulo: String,
    val autor: String,
    val capitulos: List<CapituloLibro>,
    /** Bytes de una imagen por su ruta relativa (imagenes/x.jpg). */
    val imagen: (String) -> ByteArray? = { null },
    val certificado: List<String> = emptyList(),
    val fuente: String = "Literata",
    val numerarCapitulos: Boolean = false,
    /** Bytes de la imagen de portada, si se quiere incluir. */
    val portada: ByteArray? = null,
    val conPartes: Boolean = true,
    /** Un renglón en blanco entre párrafos, como en la web. */
    val espacioParrafos: Boolean = false,
) {
    fun tituloCapitulo(i: Int) = if (numerarCapitulos) "${i + 1}. ${capitulos[i].titulo}" else capitulos[i].titulo
    /** El nombre de la parte que empieza en este capítulo, o null si sigue la misma (un capítulo sin parte en medio no la repite). */
    fun parteEn(i: Int): String? = if (!conPartes) null else capitulos[i].parte.trim().takeIf { it.isNotEmpty() && capitulos.take(i).lastOrNull { c -> c.parte.isNotBlank() }?.parte?.trim() != it }
    val portadaMime: String get() = if (portada != null && portada.size > 12 && portada[0] == 0x89.toByte()) "image/png" else if (portada != null && portada.size > 12 && portada[0] == 'R'.code.toByte() && portada[8] == 'W'.code.toByte()) "image/webp" else "image/jpeg"
    val portadaNombre: String get() = "cubierta." + when (portadaMime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
    val palabras: Int get() = capitulos.sumOf { c -> c.escenas.sumOf { Texto.contarPalabras(Marcado.textoPlano(it)) } }
}

enum class FormatoExportacion(val extension: String, val mime: String, val nombre: String) {
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word (.docx)"),
    PDF("pdf", "application/pdf", "PDF"),
    EPUB("epub", "application/epub+zip", "EPUB (libro electrónico)"),
    HTML("html", "text/html", "Página web (.html)"),
    MD("md", "text/markdown", "Markdown"),
    TXT("txt", "text/plain", "Texto plano"),
}

object Exportador {

    /** Arma el libro de una historia (o solo de algunos capítulos). */
    fun libro(p: Proyecto, historiaId: String, texto: (String) -> String, imagen: (String) -> ByteArray?, capitulos: Set<String>? = null, certificado: Boolean = false, portada: Boolean = false): Libro {
        val h = p.historias.firstOrNull { it.id == historiaId }
        val caps = p.capitulosDe(historiaId).filter { capitulos == null || it.id in capitulos }
            .map { c -> CapituloLibro(c.titulo, c.parte, c.escenas.map { texto(it.id) }) }
        val cubierta = if (portada) h?.portada.orEmpty().ifBlank { p.portada }.takeIf { it.isNotBlank() }?.let(imagen) else null
        val libro = Libro(h?.titulo ?: p.titulo, p.autor, caps, imagen, portada = cubierta)
        return if (certificado) libro.copy(certificado = certificadoAutoria(p, libro)) else libro
    }

    /**
     * Certificado de autoría: cuenta lo que de verdad se sabe (qué se importó, qué se pegó, en cuántos días) y dice
     * también lo que no se puede saber. La huella SHA-256 permite comprobar que el texto no cambió después de emitirlo.
     */
    fun certificadoAutoria(p: Proyecto, l: Libro): List<String> {
        val plano = l.capitulos.joinToString("\n") { c -> c.escenas.joinToString("\n") { Marcado.textoPlano(it) } }
        val huella = MessageDigest.getInstance("SHA-256").digest(plano.toByteArray()).joinToString("") { "%02x".format(it) }
        val dias = p.palabrasPorDia.filterValues { it > 0 }.keys.sorted()
        val total = l.palabras
        val fecha = { ms: Long -> java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
        val deFuera = p.palabrasImportadas + p.palabrasPegadas
        // Un proyecto anterior a que se contara lo pegado: se dice, en vez de darlo por escrito.
        val sinContar = p.pegadasDesde <= 0 || p.creado <= 0 || p.rescatado || fecha(p.pegadasDesde).isAfter(fecha(p.creado))
        val ia = when {
            p.ajustes.iaApagada -> "La Musa (la IA local) está apagada en este proyecto al emitir este certificado."
            p.ajustes.modoTaller -> "IA local en modo Taller: puede sugerir ideas aparte, pero no tiene forma de insertar texto en el manuscrito. Si el autor copió y pegó algo de ella, cuenta como pegado."
            else -> "IA local en modo Lector: solo lee y comenta; no tiene forma de insertar texto en el manuscrito."
        }
        return listOf(
            "Certificado de autoría",
            "«${l.titulo}»" + if (l.autor.isNotBlank()) " de ${l.autor}" else "",
            "Emitido por Códice el ${LocalDate.now()}.",
            "Palabras de este manuscrito: $total.",
            if (deFuera == 0) "Códice no detectó texto importado ni pegado en este proyecto."
            else "Palabras importadas o pegadas que Códice detectó, en todo el proyecto: al menos ${p.palabrasImportadas} importadas de archivos y ${p.palabrasPegadas} pegadas. Parte pudo reescribirse o borrarse después.",
            if (!sinContar) "" else if (p.pegadasDesde > 0) "Lo pegado se cuenta desde el ${fecha(p.pegadasDesde)}. De lo anterior no hay registro." else "De lo pegado antes de hoy no hay registro.",
            ia,
            if (dias.isNotEmpty()) "Escrito a lo largo de ${dias.size} días, entre el ${dias.first()} y el ${dias.last()}." else "",
            "Huella SHA-256 del texto: $huella",
            "Este resumen lo hizo la app en el equipo del autor. No comprueba su identidad ni sustituye un registro de propiedad intelectual.",
        ).filter { it.isNotBlank() }
    }

    // ---------------- Texto ----------------

    fun markdown(l: Libro): String = buildString {
        append("# ").append(l.titulo).append("\n\n")
        if (l.autor.isNotBlank()) append("*").append(l.autor).append("*\n\n")
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { append("# ").append(it).append("\n\n") }
            append("## ").append(l.tituloCapitulo(i)).append("\n\n")
            // En Markdown estándar los párrafos van separados por una línea vacía.
            Marcado.bloques(c.texto).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> append(Marcado.tramosMd(b.tramos)).append("\n\n")
                    Bloque.Corte -> append("* * *\n\n")
                    Bloque.Vacio -> append("&nbsp;\n\n")
                    is Bloque.Imagen -> append("![").append(b.pie).append("](").append(b.ruta).append(")\n\n")
                    is Bloque.Titulo -> append("### ").append(b.texto).append("\n\n")
                }
            }
        }
        if (l.certificado.isNotEmpty()) append("---\n\n").append(l.certificado.joinToString("\n\n")).append("\n")
    }

    fun textoPlano(l: Libro): String = buildString {
        append(l.titulo.uppercase()).append("\n")
        if (l.autor.isNotBlank()) append(l.autor).append("\n")
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { append("\n\n\n").append(it.uppercase()).append("\n") }
            append("\n\n").append(l.tituloCapitulo(i)).append("\n\n")
            append(if (l.espacioParrafos) Marcado.textoPlano(c.texto).split('\n').filter { it.isNotBlank() }.joinToString("\n\n") else Marcado.textoPlano(c.texto)).append("\n")
        }
        if (l.certificado.isNotEmpty()) append("\n\n").append(l.certificado.joinToString("\n")).append("\n")
    }

    /** Lo que se pega en el editor HTML de AO3 (un capítulo). */
    fun ao3(textoCapitulo: String): String = Marcado.aHtml(textoCapitulo, paraAo3 = true)

    private const val CSS = """body{font-family:Georgia,'Literata',serif;line-height:1.6;max-width:38em;margin:2em auto;padding:0 1em;color:#222}
p{margin:0;text-indent:1.5em}h1,h2{text-align:center;font-weight:600}h2{margin-top:3em;page-break-before:always}
.corte{text-align:center;text-indent:0;margin:1em 0}.vacio{text-indent:0}.imagen{text-align:center;text-indent:0;margin:1em 0}
.imagen img{max-width:100%}.cubierta{text-align:center;text-indent:0;margin:0}.cubierta img{max-width:100%;max-height:95vh}
.parte{margin-top:35vh;page-break-before:always}.autor{text-align:center;text-indent:0;font-style:italic}.cert{text-indent:0;margin:.4em 0;font-size:.9em}"""

    private fun css(l: Libro) = if (l.espacioParrafos) "$CSS\np{margin-bottom:1em}.cubierta{margin:0}" else CSS

    fun html(l: Libro, imagenesEnLinea: Boolean = true): String = buildString {
        append("<!DOCTYPE html>\n<html lang=\"es\"><head><meta charset=\"utf-8\"><title>").append(Marcado.escaparHtml(l.titulo)).append("</title><style>").append(css(l)).append("</style></head><body>\n")
        l.portada?.let { append("<p class=\"cubierta\"><img src=\"data:${l.portadaMime};base64,").append(java.util.Base64.getEncoder().encodeToString(it)).append("\" alt=\"").append(Marcado.escaparHtml(l.titulo)).append("\"/></p>\n") }
        append("<h1>").append(Marcado.escaparHtml(l.titulo)).append("</h1>\n")
        if (l.autor.isNotBlank()) append("<p class=\"autor\">").append(Marcado.escaparHtml(l.autor)).append("</p>\n")
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { append("<h1 class=\"parte\">").append(Marcado.escaparHtml(it)).append("</h1>\n") }
            append("<h2>").append(Marcado.escaparHtml(l.tituloCapitulo(i))).append("</h2>\n")
            append(Marcado.aHtml(c.texto) { ruta ->
                if (!imagenesEnLinea) ruta else l.imagen(ruta)?.let { "data:${mimeImagen(ruta)};base64," + java.util.Base64.getEncoder().encodeToString(it) } ?: ruta
            })
        }
        if (l.certificado.isNotEmpty()) {
            append("<h2>").append(Marcado.escaparHtml(l.certificado.first())).append("</h2>\n")
            l.certificado.drop(1).forEach { append("<p class=\"cert\">").append(Marcado.escaparHtml(it)).append("</p>\n") }
        }
        append("</body></html>\n")
    }

    // ---------------- DOCX (Office Open XML, escrito a mano) ----------------

    fun docx(l: Libro, salida: OutputStream) {
        val imagenes = LinkedHashMap<String, Triple<String, ByteArray, Pair<Int, Int>>>() // ruta → (rId, bytes, tamaño)
        val cuerpo = StringBuilder()
        fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        fun run(t: Tramo) = buildString {
            append("<w:r>")
            if (t.negrita || t.cursiva) append("<w:rPr>").append(if (t.negrita) "<w:b/>" else "").append(if (t.cursiva) "<w:i/>" else "").append("</w:rPr>")
            append("<w:t xml:space=\"preserve\">").append(xml(t.texto)).append("</w:t></w:r>")
        }
        fun parrafo(estilo: String, contenido: String) { cuerpo.append("<w:p><w:pPr><w:pStyle w:val=\"$estilo\"/></w:pPr>").append(contenido).append("</w:p>") }

        fun dibujo(rId: String, n: Int, anchoEmu: Long, altoEmu: Long) =
            """<w:r><w:drawing><wp:inline><wp:extent cx="$anchoEmu" cy="$altoEmu"/><wp:docPr id="$n" name="Imagen $n"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="$n" name="img$n"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$anchoEmu" cy="$altoEmu"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"""

        l.portada?.let { b ->
            val dim = dimensionesImagen(b) ?: (2 to 3)
            imagenes[l.portadaNombre] = Triple("rIdImg1", b, dim)
            // Cabe entera en la página: hasta 15 × 23 cm.
            val alto = minOf(8_280_000L, 5_400_000L * dim.second / dim.first.coerceAtLeast(1))
            parrafo("Corte", dibujo("rIdImg1", 1, alto * dim.first / dim.second.coerceAtLeast(1), alto))
            cuerpo.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
        }
        parrafo("Title", run(Tramo(l.titulo)))
        if (l.autor.isNotBlank()) parrafo("Autor", run(Tramo(l.autor)))
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { parrafo("Parte", run(Tramo(it))) }
            parrafo("Heading1", run(Tramo(l.tituloCapitulo(i))))
            Marcado.bloques(c.texto).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> parrafo("Normal", b.tramos.joinToString("") { run(it) })
                    Bloque.Corte -> parrafo("Corte", run(Tramo("* * *")))
                    Bloque.Vacio -> parrafo("Vacio", "")
                    is Bloque.Titulo -> parrafo("Heading2", run(Tramo(b.texto)))
                    is Bloque.Imagen -> {
                        val bytes = l.imagen(b.ruta) ?: return@forEach
                        val dim = dimensionesImagen(bytes) ?: (800 to 600)
                        val rId = imagenes[b.ruta]?.first ?: "rIdImg${imagenes.size + 1}"
                        imagenes[b.ruta] = Triple(rId, bytes, dim)
                        val anchoEmu = 5_400_000L // ~15 cm
                        val altoEmu = anchoEmu * dim.second / dim.first.coerceAtLeast(1)
                        val n = imagenes.keys.indexOf(b.ruta) + 1
                        parrafo("Corte", dibujo(rId, n, anchoEmu, altoEmu))
                    }
                }
            }
        }
        if (l.certificado.isNotEmpty()) {
            parrafo("Heading1", run(Tramo(l.certificado.first())))
            l.certificado.drop(1).forEach { parrafo("Vacio", run(Tramo(it))) }
        }

        val documento = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><w:body>$cuerpo<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>"""
        val fuente = xml(l.fuente)
        val estilos = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="$fuente" w:hAnsi="$fuente" w:cs="$fuente"/><w:sz w:val="24"/><w:lang w:val="es-ES"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="0" w:line="360" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:pPr>${if (l.espacioParrafos) "<w:spacing w:after=\"240\"/>" else ""}<w:ind w:firstLine="567"/><w:jc w:val="both"/></w:pPr></w:style>
<w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:pPr><w:jc w:val="center"/><w:spacing w:before="2400" w:after="240"/></w:pPr><w:rPr><w:sz w:val="48"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Autor"><w:name w:val="Autor"/><w:pPr><w:jc w:val="center"/></w:pPr><w:rPr><w:i/><w:sz w:val="28"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:pPr><w:pageBreakBefore/><w:ind w:firstLine="0"/><w:jc w:val="center"/><w:spacing w:before="1200" w:after="600"/><w:outlineLvl w:val="${if (l.capitulos.indices.any { l.parteEn(it) != null }) 1 else 0}"/></w:pPr><w:rPr><w:b/><w:sz w:val="34"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Parte"><w:name w:val="Parte"/><w:next w:val="Heading1"/><w:pPr><w:pageBreakBefore/><w:ind w:firstLine="0"/><w:jc w:val="center"/><w:spacing w:before="4800"/><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:sz w:val="44"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:pPr><w:ind w:firstLine="0"/><w:jc w:val="center"/><w:outlineLvl w:val="1"/></w:pPr><w:rPr><w:b/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Corte"><w:name w:val="Corte de escena"/><w:pPr><w:jc w:val="center"/><w:spacing w:before="240" w:after="240"/></w:pPr></w:style>
<w:style w:type="paragraph" w:styleId="Vacio"><w:name w:val="Espacio"/><w:pPr><w:ind w:firstLine="0"/></w:pPr></w:style>
</w:styles>"""
        val relaciones = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rIdEstilos" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>${
            imagenes.entries.joinToString("") { (ruta, v) -> """<Relationship Id="${v.first}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${ruta.substringAfterLast('/')}"/>""" }
        }</Relationships>"""
        val tipos = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Default Extension="jpg" ContentType="image/jpeg"/><Default Extension="jpeg" ContentType="image/jpeg"/><Default Extension="png" ContentType="image/png"/><Default Extension="webp" ContentType="image/webp"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/></Types>"""
        val raiz = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/></Relationships>"""
        val core = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>${xml(l.titulo)}</dc:title><dc:creator>${xml(l.autor)}</dc:creator></cp:coreProperties>"""
        ZipOutputStream(salida).use { z ->
            fun poner(nombre: String, s: String) { z.putNextEntry(ZipEntry(nombre)); z.write(s.toByteArray()); z.closeEntry() }
            poner("[Content_Types].xml", tipos)
            poner("_rels/.rels", raiz)
            poner("docProps/core.xml", core)
            poner("word/document.xml", documento)
            poner("word/styles.xml", estilos)
            poner("word/_rels/document.xml.rels", relaciones)
            imagenes.forEach { (ruta, v) -> z.putNextEntry(ZipEntry("word/media/${ruta.substringAfterLast('/')}")); z.write(v.second); z.closeEntry() }
        }
    }

    // ---------------- EPUB 3 ----------------

    fun epub(l: Libro, salida: OutputStream) {
        val id = "urn:uuid:" + UUID.nameUUIDFromBytes((l.titulo + l.autor).toByteArray())
        val imagenes = LinkedHashMap<String, ByteArray>()
        val esc = Marcado::escaparHtml
        val paginas = ArrayList<Pair<String, String>>()
        // El índice: cada parte con sus capítulos dentro.
        val indice = StringBuilder()
        var enParte = false
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { parte ->
                if (enParte) indice.append("</ol></li>")
                paginas.add("parte${i + 1}.xhtml" to xhtml(parte, "<h1 class=\"parte\">${esc(parte)}</h1>"))
                indice.append("<li><a href=\"parte${i + 1}.xhtml\">${esc(parte)}</a><ol>"); enParte = true
            } ?: run { if (enParte && l.conPartes && c.parte.isBlank()) { indice.append("</ol></li>"); enParte = false } }
            val cuerpo = Marcado.aHtml(c.texto, xhtml = true) { ruta ->
                l.imagen(ruta)?.let { imagenes[ruta] = it }
                "img/" + ruta.substringAfterLast('/')
            }
            paginas.add("cap${i + 1}.xhtml" to xhtml(l.tituloCapitulo(i), "<h2>${esc(l.tituloCapitulo(i))}</h2>\n$cuerpo"))
            indice.append("<li><a href=\"cap${i + 1}.xhtml\">${esc(l.tituloCapitulo(i))}</a></li>")
        }
        if (enParte) indice.append("</ol></li>")
        if (l.certificado.isNotEmpty()) {
            paginas.add("certificado.xhtml" to xhtml(l.certificado.first(), "<h2>${esc(l.certificado.first())}</h2>\n" + l.certificado.drop(1).joinToString("\n") { "<p class=\"cert\">${esc(it)}</p>" }))
            indice.append("<li><a href=\"certificado.xhtml\">${esc(l.certificado.first())}</a></li>")
        }
        val portada = "portada.xhtml" to xhtml(l.titulo, "<h1>${esc(l.titulo)}</h1>" + if (l.autor.isNotBlank()) "<p class=\"autor\">${esc(l.autor)}</p>" else "")
        val cubierta = l.portada?.let { "cubierta.xhtml" to xhtml(l.titulo, "<p class=\"cubierta\"><img src=\"img/${l.portadaNombre}\" alt=\"${esc(l.titulo)}\"/></p>") }
        val todos = listOfNotNull(cubierta, portada) + paginas
        val nav = xhtml("Índice", "<nav epub:type=\"toc\" id=\"toc\"><h1>Índice</h1><ol>$indice</ol></nav>")
        val manifiesto = todos.joinToString("\n") { (f, _) -> "<item id=\"${f.substringBefore('.')}\" href=\"$f\" media-type=\"application/xhtml+xml\"/>" } +
            "\n<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>\n<item id=\"css\" href=\"estilo.css\" media-type=\"text/css\"/>\n" +
            (if (l.portada != null) "<item id=\"cubierta-img\" href=\"img/${l.portadaNombre}\" media-type=\"${l.portadaMime}\" properties=\"cover-image\"/>\n" else "") +
            imagenes.keys.mapIndexed { i, r -> "<item id=\"img$i\" href=\"img/${r.substringAfterLast('/')}\" media-type=\"${mimeImagen(r)}\"/>" }.joinToString("\n")
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid" xml:lang="es">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="uid">$id</dc:identifier><dc:title>${Marcado.escaparHtml(l.titulo)}</dc:title><dc:creator>${Marcado.escaparHtml(l.autor.ifBlank { "Anónimo" })}</dc:creator><dc:language>es</dc:language><meta property="dcterms:modified">${LocalDate.now()}T00:00:00Z</meta>${if (l.portada != null) "<meta name=\"cover\" content=\"cubierta-img\"/>" else ""}</metadata>
<manifest>
$manifiesto
</manifest>
<spine>${todos.joinToString("") { (f, _) -> "<itemref idref=\"${f.substringBefore('.')}\"/>" }}</spine>
</package>"""
        ZipOutputStream(salida).use { z ->
            // «mimetype» va primero y sin comprimir.
            val mime = "application/epub+zip".toByteArray()
            z.putNextEntry(ZipEntry("mimetype").apply { method = ZipEntry.STORED; size = mime.size.toLong(); compressedSize = size; crc = CRC32().apply { update(mime) }.value })
            z.write(mime); z.closeEntry()
            fun poner(nombre: String, s: String) { z.putNextEntry(ZipEntry(nombre)); z.write(s.toByteArray()); z.closeEntry() }
            poner("META-INF/container.xml", """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            poner("OEBPS/content.opf", opf)
            poner("OEBPS/nav.xhtml", nav)
            poner("OEBPS/estilo.css", css(l))
            todos.forEach { (f, s) -> poner("OEBPS/$f", s) }
            l.portada?.let { b -> z.putNextEntry(ZipEntry("OEBPS/img/${l.portadaNombre}")); z.write(b); z.closeEntry() }
            imagenes.forEach { (r, b) -> z.putNextEntry(ZipEntry("OEBPS/img/${r.substringAfterLast('/')}")); z.write(b); z.closeEntry() }
        }
    }

    private fun xhtml(titulo: String, cuerpo: String) = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="es"><head><meta charset="utf-8"/><title>${Marcado.escaparHtml(titulo)}</title><link rel="stylesheet" href="estilo.css"/></head><body>
$cuerpo
</body></html>"""

    fun mimeImagen(ruta: String) = when (ruta.substringAfterLast('.').lowercase()) {
        "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"; else -> "image/jpeg"
    }

    /** Ancho y alto de un PNG o JPEG leyendo solo su cabecera. */
    fun dimensionesImagen(b: ByteArray): Pair<Int, Int>? {
        fun u16(i: Int) = ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)
        if (b.size > 24 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte()) {
            fun u32(i: Int) = (u16(i) shl 16) or u16(i + 2)
            return u32(16) to u32(20)
        }
        if (b.size > 4 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()) {
            var i = 2
            while (i + 9 < b.size) {
                if (b[i] != 0xFF.toByte()) { i++; continue }
                val marca = b[i + 1].toInt() and 0xff
                if (marca in 0xC0..0xCF && marca != 0xC4 && marca != 0xC8 && marca != 0xCC) return u16(i + 7) to u16(i + 5)
                i += 2 + u16(i + 2)
            }
        }
        return null
    }
}
