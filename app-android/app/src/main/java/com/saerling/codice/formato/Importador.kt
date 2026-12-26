package com.saerling.codice.formato

import com.saerling.codice.datos.CapituloImportado
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Convierte archivos en capítulos: Word (.docx), HTML (también la descarga de AO3), Markdown y texto.
 * Respeta títulos, negritas, cursivas y cortes de escena. Los capítulos se detectan por los títulos
 * del documento; si no hay, por líneas tipo «Capítulo 3» o por saltos de página.
 */
object Importador {

    val extensiones = setOf("docx", "odt", "rtf", "html", "htm", "md", "markdown", "txt")

    fun importar(nombreArchivo: String, bytes: ByteArray): List<CapituloImportado> {
        val ext = nombreArchivo.substringAfterLast('.', "").lowercase()
        val base = nombreArchivo.substringBeforeLast('.').ifBlank { "Capítulo" }
        val caps = when (ext) {
            "docx" -> docx(bytes, base)
            "html", "htm" -> html(bytes.toString(Charsets.UTF_8), base)
            "md", "markdown" -> markdown(bytes.toString(Charsets.UTF_8), base)
            "odt", "rtf" -> markdown(Documentos.texto(nombreArchivo, bytes), base)
            else -> texto(bytes.toString(Charsets.UTF_8), base)
        }
        return caps.filter { it.texto.isNotBlank() || it.titulo.isNotBlank() }.ifEmpty { listOf(CapituloImportado(base, "")) }
    }

    private val lineaCapitulo = Regex("^\\s*(cap[ií]tulo|chapter|cap\\.|pr[oó]logo|ep[ií]logo|interludio|prologue|epilogue)\\b.{0,80}$", RegexOption.IGNORE_CASE)

    /** Parte un texto ya convertido según las líneas «Capítulo…». */
    private fun porLineasDeCapitulo(md: String, base: String): List<CapituloImportado> {
        val lineas = md.split('\n')
        val indices = lineas.indices.filter { lineaCapitulo.matches(lineas[it].replace("*", "")) }
        if (indices.isEmpty()) return listOf(CapituloImportado(base, md.trim('\n')))
        val res = ArrayList<CapituloImportado>()
        if (indices.first() > 0) lineas.subList(0, indices.first()).joinToString("\n").trim('\n').takeIf { it.isNotBlank() }?.let { res.add(CapituloImportado(base, it)) }
        indices.forEachIndexed { k, i ->
            val fin = indices.getOrNull(k + 1) ?: lineas.size
            res.add(CapituloImportado(lineas[i].replace("*", "").trim(), lineas.subList(i + 1, fin).joinToString("\n").trim('\n')))
        }
        return res
    }

    // ---------------- Texto y Markdown ----------------

    /** En .txt y .md los párrafos suelen ir separados por una línea vacía: se vuelven líneas seguidas. */
    private fun normalizarParrafos(s: String): String {
        val t = s.replace("\r\n", "\n").replace('\r', '\n')
        val bloques = t.split(Regex("\\n[ \\t]*\\n"))
        val separadosPorVacia = bloques.size > 2 && bloques.count { '\n' !in it.trim() } > bloques.size / 2
        return if (separadosPorVacia) bloques.map { it.trim().replace('\n', ' ') }.filter { it.isNotEmpty() }.joinToString("\n") else t.trim('\n')
    }

    fun texto(s: String, base: String): List<CapituloImportado> = porLineasDeCapitulo(normalizarParrafos(s), base)

    fun markdown(s: String, base: String): List<CapituloImportado> {
        val t = normalizarParrafos(s).replace(Regex("(?<![\\w*])_([^_\\n]+)_(?![\\w*])"), "*$1*").replace("__", "**")
        val lineas = t.split('\n')
        val titulos = lineas.indices.filter { Regex("^#{1,2}\\s+\\S").containsMatchIn(lineas[it]) }
        if (titulos.isEmpty()) return porLineasDeCapitulo(t, base)
        // Si hay un único «# Título» arriba y varios «##», los capítulos son los «##».
        val nivel = if (lineas.count { it.startsWith("# ") } == 1 && lineas.any { it.startsWith("## ") }) "## " else null
        val cortes = if (nivel != null) lineas.indices.filter { lineas[it].startsWith(nivel) } else titulos
        val res = ArrayList<CapituloImportado>()
        cortes.forEachIndexed { k, i ->
            val fin = cortes.getOrNull(k + 1) ?: lineas.size
            res.add(CapituloImportado(lineas[i].trimStart('#', ' ').trim(), lineas.subList(i + 1, fin).filterNot { it.startsWith("# ") && nivel != null }.joinToString("\n").trim('\n')))
        }
        return res
    }

    // ---------------- HTML y AO3 ----------------

    fun html(s: String, base: String): List<CapituloImportado> {
        val doc = Jsoup.parse(s)
        val tituloObra = doc.selectFirst("#preface .meta h1, h1")?.text()?.trim().orEmpty().ifBlank { base }
        val capitulos = doc.getElementById("chapters")
        if (capitulos != null) {
            // Descarga de AO3: <div id="chapters"> con «h2.heading» y su «div.userstuff».
            val titulos = capitulos.select("h2.heading")
            if (titulos.isNotEmpty()) {
                return titulos.map { h ->
                    val meta = h.parents().firstOrNull { it.hasClass("meta") } ?: h.parent()!!
                    var cuerpo: Element? = meta.nextElementSibling()
                    while (cuerpo != null && !cuerpo.hasClass("userstuff")) cuerpo = cuerpo.nextElementSibling()
                    cuerpo?.select("h3.landmark")?.remove()
                    CapituloImportado(h.text().trim(), cuerpo?.let { Marcado.desdeElemento(it) }.orEmpty())
                }
            }
            capitulos.select(".meta, h3.landmark, .notes, .end").remove()
            return listOf(CapituloImportado(tituloObra, Marcado.desdeElemento(capitulos)))
        }
        // HTML cualquiera (o Word guardado como página web): se parte por h1/h2.
        val cuerpo = doc.body()
        val encabezados = cuerpo.select("h1, h2")
        if (encabezados.size >= 2) {
            val res = ArrayList<CapituloImportado>()
            for (h in encabezados) {
                val sb = StringBuilder()
                var n = h.nextElementSibling()
                while (n != null && n.tagName() !in setOf("h1", "h2")) { sb.append(n.outerHtml()); n = n.nextElementSibling() }
                res.add(CapituloImportado(h.text().trim(), Marcado.desdeHtml(sb.toString())))
            }
            return res
        }
        return porLineasDeCapitulo(Marcado.desdeElemento(cuerpo), tituloObra)
    }

    // ---------------- Word (.docx) ----------------

    fun docx(bytes: ByteArray, base: String): List<CapituloImportado> {
        var xml: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (e.name == "word/document.xml") { xml = z.readBytes(); break }
                e = z.nextEntry
            }
        }
        val datos = xml ?: error("No es un documento de Word válido.")
        val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val doc = f.newDocumentBuilder().parse(ByteArrayInputStream(datos))
        val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val parrafos = doc.getElementsByTagNameNS(W, "p")

        data class P(val texto: String, val titulo: Boolean, val saltoAntes: Boolean)
        val lista = ArrayList<P>()
        for (i in 0 until parrafos.length) {
            val p = parrafos.item(i) as org.w3c.dom.Element
            val estilo = p.getElementsByTagNameNS(W, "pStyle").item(0)?.attributes?.getNamedItemNS(W, "val")?.nodeValue.orEmpty().lowercase()
            val esTitulo = estilo.startsWith("heading1") || estilo == "heading 1" || estilo.startsWith("ttulo1") || estilo.startsWith("titulo1") || estilo == "title"
            var salto = p.getElementsByTagNameNS(W, "pageBreakBefore").length > 0
            val sb = StringBuilder()
            val runs = p.getElementsByTagNameNS(W, "r")
            for (j in 0 until runs.length) {
                val r = runs.item(j) as org.w3c.dom.Element
                if (r.parentNode.localName == "del") continue
                val rPr = r.getElementsByTagNameNS(W, "rPr").item(0) as? org.w3c.dom.Element
                fun activo(tag: String): Boolean {
                    val n = rPr?.getElementsByTagNameNS(W, tag)?.item(0) ?: return false
                    val v = n.attributes?.getNamedItemNS(W, "val")?.nodeValue
                    return v == null || v != "0" && v != "false"
                }
                val negrita = activo("b")
                val cursiva = activo("i")
                val texto = StringBuilder()
                for (k in 0 until r.childNodes.length) {
                    val n: Node = r.childNodes.item(k)
                    when (n.localName) {
                        "t" -> texto.append(n.textContent)
                        "tab" -> texto.append(' ')
                        "br" -> if ((n as org.w3c.dom.Element).getAttributeNS(W, "type") == "page") salto = true else texto.append(' ')
                    }
                }
                if (texto.isEmpty()) continue
                val t = texto.toString()
                val m = when { negrita && cursiva -> "***"; negrita && !esTitulo -> "**"; cursiva -> "*"; else -> "" }
                if (m.isEmpty() || t.isBlank()) sb.append(t) else {
                    val ini = t.length - t.trimStart().length
                    val fin = t.trimEnd().length
                    sb.append(t, 0, ini).append(m).append(t, ini, fin).append(m).append(t, fin, t.length)
                }
            }
            val linea = sb.toString().replace("****", "").replace("** **", " ").trim()
            lista.add(P(linea, esTitulo && linea.isNotBlank(), salto))
        }
        fun aTexto(ps: List<P>): String {
            val lineas = ps.map { p ->
                val t = p.texto.replace("*", "").trim()
                if (t == "* * *" || t == "***" || t == "⁂" || t == "#" || (t.isNotEmpty() && Regex("^[*~\\-–—•·o ]{1,9}$").matches(t))) "* * *" else p.texto
            }
            // Los párrafos vacíos sueltos son espacios intencionales; varios seguidos se reducen a uno.
            val res = ArrayList<String>()
            for (l in lineas) if (!(l.isEmpty() && res.lastOrNull()?.isEmpty() == true)) res.add(l)
            return res.joinToString("\n").trim('\n')
        }
        val titulos = lista.indices.filter { lista[it].titulo }
        if (titulos.isNotEmpty()) {
            val res = ArrayList<CapituloImportado>()
            if (titulos.first() > 0) aTexto(lista.subList(0, titulos.first())).takeIf { it.isNotBlank() }?.let { res.add(CapituloImportado(base, it)) }
            titulos.forEachIndexed { k, i ->
                res.add(CapituloImportado(lista[i].texto.replace("*", ""), aTexto(lista.subList(i + 1, titulos.getOrNull(k + 1) ?: lista.size))))
            }
            return res
        }
        val porLinea = porLineasDeCapitulo(aTexto(lista), base)
        if (porLinea.size > 1) return porLinea
        val saltos = lista.indices.filter { lista[it].saltoAntes && it > 0 }
        if (saltos.size in 1..400) {
            val cortes = listOf(0) + saltos
            return cortes.mapIndexed { k, i ->
                val trozo = lista.subList(i, cortes.getOrNull(k + 1) ?: lista.size)
                val primera = trozo.firstOrNull { it.texto.isNotBlank() }?.texto?.replace("*", "")?.take(60).orEmpty()
                CapituloImportado(if (primera.length in 1..50) primera else "$base ${k + 1}", aTexto(if (primera.length in 1..50) trozo.drop(trozo.indexOfFirst { it.texto.isNotBlank() } + 1) else trozo))
            }
        }
        return listOf(CapituloImportado(base, aTexto(lista)))
    }
}
