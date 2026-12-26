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
        "html", "htm" -> html(decodificar(bytes))
        else -> {
            val s = decodificar(bytes)
            require(ext in extensiones || s.take(2000).none { it == '\u0000' }) { "formato no reconocido" }
            s.replace("\r\n", "\n").replace('\r', '\n')
        }
    }

    /** UTF-8, UTF-16 o el «ANSI» de Windows: que no salgan las tildes rotas. */
    fun decodificar(bytes: ByteArray): String {
        if (bytes.size >= 2 && (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() || bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())) return bytes.toString(Charsets.UTF_16)
        val s = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        // Un byte suelto dañado no cambia todo el archivo; muchos quieren decir que no era UTF-8.
        val malos = s.count { it == '\uFFFD' }
        return if (malos > s.count { it.code >= 0x80 && it != '\uFFFD' }) bytes.toString(charset("windows-1252")) else s
    }

    /** Los PDF cortan las frases al final de cada renglón: se vuelven a unir. */
    fun unirRenglones(s: String): String {
        val res = StringBuilder()
        var anterior = ""
        for (l in s.replace("\r", "").split('\n').map { it.trim() }) {
            // Una palabra partida con guion al final del renglón.
            if (anterior.length > 1 && anterior.last() == '-' && anterior[anterior.length - 2].isLetter() && l.firstOrNull()?.isLowerCase() == true) {
                res.setLength(res.length - 1)
                res.append(l)
                anterior = l
                continue
            }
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
                if (e.name == nombre) {
                    // Con tope: un archivo tramposo no debe llenar la memoria.
                    val res = java.io.ByteArrayOutputStream()
                    val trozo = ByteArray(65536)
                    while (true) {
                        val n = z.read(trozo)
                        if (n < 0) break
                        res.write(trozo, 0, n)
                        require(res.size() <= 30_000_000) { "el documento es demasiado grande" }
                    }
                    return res.toByteArray().toString(Charsets.UTF_8)
                }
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
                r.children().joinToString("") { c -> when (c.tagName()) { "w:t" -> c.wholeText(); "w:tab" -> " "; "w:br" -> "\n"; else -> "" } }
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
        doc.select("text|tracked-changes, text|note").remove()
        doc.getElementsByTag("text:line-break").forEach { it.text("\n") }
        doc.getElementsByTag("text:tab").forEach { it.text(" ") }
        doc.getElementsByTag("text:s").forEach { it.text(" ") }
        return doc.getElementsByTag("office:text").flatMap { it.allElements }
            .filter { it.tagName() == "text:h" || it.tagName() == "text:p" }
            .joinToString("\n") { e ->
                val t = e.wholeText().trim()
                if (e.tagName() == "text:h" && t.isNotEmpty()) "#".repeat(e.attr("text:outline-level").toIntOrNull()?.coerceIn(1, 6) ?: 1) + " " + t else t
            }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun html(s: String): String {
        val cuerpo = Jsoup.parse(s).body()
        cuerpo.select("h1, h2, h3, h4").forEach { it.prependText("#".repeat(it.tagName().drop(1).toInt()) + " ") }
        cuerpo.select("li > p").forEach { it.unwrap() }
        cuerpo.select("li").forEach { it.prependText("- ") }
        cuerpo.select("td, th").forEach { it.appendText(" ") }
        return Marcado.desdeElemento(cuerpo).replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** RTF sencillo (WordPad, LibreOffice, Word): se queda con el texto y los párrafos. */
    private fun rtf(s: String): String {
        val res = StringBuilder()
        val ignorar = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "themedata", "listtable", "rsidtbl", "generator", "latentstyles", "datastore")
        val pila = ArrayList<Boolean>()
        var fuera = false
        val token = Regex("\\\\([a-z]+)(-?\\d+)? ?|\\\\'([0-9a-fA-F]{2})|\\\\(.)|([{}])|([^\\\\{}\r\n]+)", RegexOption.DOT_MATCHES_ALL)
        var saltar = 0
        var porUnicode = 1
        val signos = mapOf("emdash" to "—", "endash" to "–", "ldblquote" to "“", "rdblquote" to "”", "lquote" to "‘", "rquote" to "’", "bullet" to "•")
        for (m in token.findAll(s)) {
            val (palabra, num, hex, simbolo, llave, plano) = m.destructured
            when {
                llave == "{" -> pila.add(fuera)
                llave == "}" -> fuera = if (pila.isEmpty()) false else pila.removeAt(pila.lastIndex)
                simbolo == "*" -> fuera = true
                palabra in ignorar -> fuera = true
                fuera -> Unit
                palabra in signos -> res.append(signos[palabra])
                palabra == "uc" -> porUnicode = num.toIntOrNull() ?: 1
                // macOS marca los párrafos con una barra al final del renglón.
                simbolo == "\n" || simbolo == "\r" -> res.append('\n')
                simbolo == "~" -> res.append(' ')
                palabra == "par" || palabra == "line" -> res.append('\n')
                palabra == "tab" -> res.append(' ')
                palabra == "u" -> { num.toIntOrNull()?.let { res.append((if (it < 0) it + 65536 else it).toChar()) }; saltar = porUnicode }
                hex.isNotEmpty() -> if (saltar > 0) saltar-- else res.append(String(byteArrayOf(hex.toInt(16).toByte()), charset("windows-1252")))
                simbolo in listOf("{", "}", "\\") -> res.append(simbolo)
                plano.isNotEmpty() -> { res.append(plano.drop(saltar)); saltar = 0 }
            }
        }
        return res.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
