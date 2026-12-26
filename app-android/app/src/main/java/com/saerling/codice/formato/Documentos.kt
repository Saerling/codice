package com.saerling.codice.formato

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** El texto de un documento, con los títulos marcados con «#» como en Markdown. */
object Documentos {

    val extensiones = setOf("docx", "odt", "rtf", "html", "htm", "md", "markdown", "txt", "csv")
    val imagenes = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif")

    fun extension(nombre: String) = nombre.substringAfterLast('.', "").lowercase()

    /** Todo menos PDF, que depende del sistema (ver LectorPdf). */
    fun texto(nombre: String, bytes: ByteArray): String = when (val ext = extension(nombre)) {
        "docx" -> docx(bytes)
        "odt" -> odt(bytes)
        "rtf" -> rtf(bytes.toString(Charsets.ISO_8859_1))
        "html", "htm" -> html(bytes.toString(Charsets.UTF_8))
        else -> {
            val s = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            require(ext in extensiones || s.take(2000).none { it == '\u0000' }) { "formato no reconocido" }
            s.replace("\r\n", "\n").replace('\r', '\n')
        }
    }

    /** Los PDF cortan las frases al final de cada renglón: se vuelven a unir. */
    fun unirRenglones(s: String): String {
        val res = StringBuilder()
        var anterior = ""
        for (l in s.replace("\r", "").split('\n').map { it.trim() }) {
            val sigue = anterior.length > 45 && l.isNotEmpty() && anterior.last() !in ".?!:»\"”" && l.first().isLowerCase()
            if (res.isNotEmpty()) res.append(if (sigue) " " else "\n")
            res.append(l)
            anterior = l
        }
        return res.toString().trim()
    }

    private fun entradaZip(bytes: ByteArray, nombre: String): String {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (e.name == nombre) return z.readBytes().toString(Charsets.UTF_8)
                e = z.nextEntry
            }
        }
        error("el documento está dañado")
    }

    private fun docx(bytes: ByteArray): String {
        val doc = Jsoup.parse(entradaZip(bytes, "word/document.xml"), "", Parser.xmlParser())
        val nivel = Regex("(?:heading|t[ií]?tulo) ?([1-6])")
        return doc.getElementsByTag("w:p").joinToString("\n") { p ->
            val estilo = p.getElementsByTag("w:pStyle").firstOrNull()?.attr("w:val").orEmpty().lowercase()
            val t = p.getElementsByTag("w:r").joinToString("") { r ->
                r.children().joinToString("") { c -> when (c.tagName()) { "w:t" -> c.wholeText(); "w:tab", "w:br" -> " "; else -> "" } }
            }.trim()
            val n = nivel.find(estilo)?.groupValues?.get(1)?.toInt() ?: if (estilo == "title") 1 else 0
            when {
                t.isEmpty() -> ""
                n > 0 -> "#".repeat(n) + " " + t
                p.getElementsByTag("w:numPr").isNotEmpty() -> "- $t"
                else -> t
            }
        }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun odt(bytes: ByteArray): String {
        val doc = Jsoup.parse(entradaZip(bytes, "content.xml"), "", Parser.xmlParser())
        return doc.getElementsByTag("office:text").flatMap { it.allElements }
            .filter { it.tagName() == "text:h" || it.tagName() == "text:p" }
            .joinToString("\n") { e ->
                val t = e.wholeText().trim()
                if (e.tagName() == "text:h" && t.isNotEmpty()) "#".repeat(e.attr("text:outline-level").toIntOrNull()?.coerceIn(1, 6) ?: 1) + " " + t else t
            }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun html(s: String): String {
        val doc = Jsoup.parse(s)
        return doc.body().select("h1, h2, h3, h4, p, li, tr, pre").joinToString("\n") { e ->
            val t = e.text().trim()
            when {
                t.isEmpty() || (e.tagName() == "p" && e.parents().any { it.tagName() == "li" }) -> ""
                e.tagName().startsWith("h") -> "#".repeat(e.tagName().drop(1).toInt()) + " " + t
                e.tagName() == "li" -> "- $t"
                else -> t
            }
        }.ifBlank { doc.body().wholeText() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** RTF sencillo (WordPad, LibreOffice, Word): se queda con el texto y los párrafos. */
    private fun rtf(s: String): String {
        val res = StringBuilder()
        val ignorar = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "themedata", "listtable", "rsidtbl", "generator", "latentstyles", "datastore")
        val pila = ArrayList<Boolean>()
        var fuera = false
        val token = Regex("\\\\([a-z]+)(-?\\d+)? ?|\\\\'([0-9a-fA-F]{2})|\\\\(.)|([{}])|([^\\\\{}\r\n]+)", RegexOption.DOT_MATCHES_ALL)
        var saltar = 0
        for (m in token.findAll(s)) {
            val (palabra, num, hex, simbolo, llave, plano) = m.destructured
            when {
                llave == "{" -> pila.add(fuera)
                llave == "}" -> fuera = if (pila.isEmpty()) false else pila.removeAt(pila.lastIndex)
                simbolo == "*" -> fuera = true
                palabra in ignorar -> fuera = true
                fuera -> Unit
                palabra == "par" || palabra == "line" -> res.append('\n')
                palabra == "tab" -> res.append(' ')
                palabra == "u" -> { num.toIntOrNull()?.let { res.append((if (it < 0) it + 65536 else it).toChar()) }; saltar = 1 }
                hex.isNotEmpty() -> if (saltar > 0) saltar-- else res.append(String(byteArrayOf(hex.toInt(16).toByte()), charset("windows-1252")))
                simbolo in listOf("{", "}", "\\") -> res.append(simbolo)
                plano.isNotEmpty() -> { res.append(plano.drop(saltar)); saltar = 0 }
            }
        }
        return res.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
