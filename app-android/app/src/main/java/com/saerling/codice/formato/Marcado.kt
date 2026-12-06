package com.saerling.codice.formato

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * El formato del manuscrito: una línea por párrafo, **negrita**, *cursiva*, «* * *» para un corte
 * de escena, ![pie](imagenes/x.jpg) para una imagen y líneas vacías como espacio entre párrafos.
 */
data class Tramo(val texto: String, val negrita: Boolean = false, val cursiva: Boolean = false)

sealed interface Bloque {
    data class Parrafo(val tramos: List<Tramo>) : Bloque {
        val texto: String get() = tramos.joinToString("") { it.texto }
    }
    data object Corte : Bloque
    data object Vacio : Bloque
    data class Imagen(val ruta: String, val pie: String) : Bloque
    data class Titulo(val nivel: Int, val texto: String) : Bloque
}

object Marcado {
    private val corte = Regex("^\\s*(\\* \\* \\*|\\*\\*\\*|⁂|~{3,}|-{3,}|#)\\s*$")
    private val imagen = Regex("^\\s*!\\[([^]]*)]\\(([^)]+)\\)\\s*$")
    private val titulo = Regex("^(#{1,3})\\s+(.+)$")

    fun esCorte(linea: String) = corte.matches(linea)
    fun imagenDe(linea: String): Pair<String, String>? = imagen.matchEntire(linea)?.let { it.groupValues[2] to it.groupValues[1] }

    fun bloques(md: String): List<Bloque> {
        val res = ArrayList<Bloque>()
        for (l in md.replace("\r", "").split('\n')) {
            when {
                l.isBlank() -> res.add(Bloque.Vacio)
                corte.matches(l) -> res.add(Bloque.Corte)
                imagen.matches(l) -> imagenDe(l)!!.let { (r, p) -> res.add(Bloque.Imagen(r, p)) }
                titulo.matches(l) -> titulo.matchEntire(l)!!.let { res.add(Bloque.Titulo(it.groupValues[1].length, it.groupValues[2].trim())) }
                else -> res.add(Bloque.Parrafo(tramos(l.trim())))
            }
        }
        // Las líneas vacías del principio y del final no cuentan.
        while (res.firstOrNull() == Bloque.Vacio) res.removeAt(0)
        while (res.lastOrNull() == Bloque.Vacio) res.removeAt(res.lastIndex)
        return res
    }

    /** **negrita**, *cursiva* y ***ambas***; un asterisco suelto se queda como texto. */
    fun tramos(s: String, negrita: Boolean = false, cursiva: Boolean = false): List<Tramo> {
        val res = ArrayList<Tramo>()
        var i = 0
        val buf = StringBuilder()
        fun soltar() { if (buf.isNotEmpty()) { res.add(Tramo(buf.toString(), negrita, cursiva)); buf.clear() } }
        while (i < s.length) {
            if (s.startsWith("**", i)) {
                val fin = s.indexOf("**", i + 2)
                if (fin > i + 2) {
                    soltar()
                    res.addAll(tramos(s.substring(i + 2, fin), true, cursiva))
                    i = fin + 2
                    continue
                }
            } else if (s[i] == '*' && i + 1 < s.length && s[i + 1] != ' ') {
                var fin = i + 1
                while (true) {
                    fin = s.indexOf('*', fin)
                    if (fin < 0) break
                    if (s.startsWith("**", fin) && !s.startsWith("***", fin)) { fin += 2; continue }
                    break
                }
                if (fin > i + 1 && s[fin - 1] != ' ') {
                    soltar()
                    res.addAll(tramos(s.substring(i + 1, fin), negrita, true))
                    i = fin + 1
                    continue
                }
            }
            buf.append(s[i])
            i++
        }
        soltar()
        return res
    }

    fun tramosMd(t: List<Tramo>): String = t.joinToString("") { r ->
        val m = when { r.negrita && r.cursiva -> "***"; r.negrita -> "**"; r.cursiva -> "*"; else -> "" }
        if (m.isEmpty() || r.texto.isBlank()) r.texto else m + r.texto + m
    }

    fun textoPlano(md: String): String = bloques(md).joinToString("\n") { b ->
        when (b) {
            is Bloque.Parrafo -> b.texto
            Bloque.Corte -> "* * *"
            Bloque.Vacio -> ""
            is Bloque.Imagen -> b.pie
            is Bloque.Titulo -> b.texto
        }
    }

    fun escaparHtml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun tramosHtml(t: List<Tramo>): String = t.joinToString("") { r ->
        var x = escaparHtml(r.texto)
        if (r.cursiva) x = "<em>$x</em>"
        if (r.negrita) x = "<strong>$x</strong>"
        x
    }

    /**
     * HTML de un texto. [paraAo3]: solo etiquetas que AO3 acepta y respeta los espacios entre
     * párrafos (&nbsp;); las imágenes se omiten porque AO3 no guarda archivos.
     */
    fun aHtml(md: String, paraAo3: Boolean = false, xhtml: Boolean = false, rutaImagen: (String) -> String = { it }): String = buildString {
        for (b in bloques(md)) {
            when (b) {
                is Bloque.Parrafo -> append("<p>").append(tramosHtml(b.tramos)).append("</p>\n")
                Bloque.Corte -> append(if (paraAo3) "<p align=\"center\">* * *</p>\n" else "<p class=\"corte\">* * *</p>\n")
                Bloque.Vacio -> append(if (xhtml) "<p class=\"vacio\">&#160;</p>\n" else "<p>&nbsp;</p>\n")
                is Bloque.Imagen -> if (!paraAo3) append("<p class=\"imagen\"><img src=\"").append(escaparHtml(rutaImagen(b.ruta))).append("\" alt=\"").append(escaparHtml(b.pie)).append(if (xhtml) "\"/></p>\n" else "\"></p>\n")
                is Bloque.Titulo -> append("<h${b.nivel + 1}>").append(escaparHtml(b.texto)).append("</h${b.nivel + 1}>\n")
            }
        }
    }

    // ---------------- De HTML (pegar con formato, AO3, Word como HTML) ----------------

    fun desdeHtml(html: String): String {
        val doc = Jsoup.parse(html)
        val sb = StringBuilder()
        recorrer(doc.body(), sb)
        return limpiar(sb.toString())
    }

    fun desdeElemento(e: Element): String {
        val sb = StringBuilder()
        recorrer(e, sb)
        return limpiar(sb.toString())
    }

    private val bloquesHtml = setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "li", "section", "article", "center", "tr")

    private fun recorrer(n: Node, sb: StringBuilder) {
        when (n) {
            is TextNode -> sb.append(n.text().replace(' ', ' '))
            is Element -> {
                val tag = n.tagName().lowercase()
                when (tag) {
                    "br" -> { sb.append('\n'); return }
                    "hr" -> { if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n'); sb.append("* * *\n"); return }
                    "img" -> { return }
                    "script", "style", "head" -> return
                }
                val esBloque = tag in bloquesHtml
                if (esBloque && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                val estilo = n.attr("style").lowercase()
                val negrita = tag == "b" || tag == "strong" || "font-weight:bold" in estilo.replace(" ", "") || "font-weight:700" in estilo.replace(" ", "")
                val cursiva = tag == "i" || tag == "em" || "font-style:italic" in estilo.replace(" ", "")
                val texto = n.text().trim()
                if (esBloque && n.children().isEmpty() && (texto == "*" || texto == "* * *" || texto == "***" || texto == "⁂" || texto == "~" || Regex("^[*~\\-–—•·o ]{1,9}$").matches(texto))) {
                    sb.append("* * *\n"); return
                }
                if (esBloque && texto.isEmpty() && n.select("img").isEmpty()) { sb.append('\n'); return }
                val marca = when { negrita && cursiva -> "***"; negrita -> "**"; cursiva -> "*"; else -> "" }
                if (marca.isNotEmpty() && texto.isNotEmpty()) {
                    // Los espacios quedan fuera de las marcas para que sigan siendo válidas.
                    val interior = StringBuilder()
                    n.childNodes().forEach { recorrer(it, interior) }
                    val s = interior.toString()
                    val ini = s.length - s.trimStart().length
                    val fin = s.trimEnd().length
                    sb.append(s.substring(0, ini)).append(marca).append(s.substring(ini, fin)).append(marca).append(s.substring(fin))
                } else n.childNodes().forEach { recorrer(it, sb) }
                if (esBloque && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
            }
        }
    }

    /** Une espacios, quita líneas basura y deja como mucho una línea vacía seguida. */
    private fun limpiar(s: String): String {
        val lineas = s.split('\n').map { it.replace(Regex("[ \\t]+"), " ").trim() }
        val res = ArrayList<String>()
        for (l in lineas) {
            if (l.isEmpty() && (res.isEmpty() || res.last().isEmpty())) continue
            res.add(l.replace("****", "").replace(Regex("\\*\\* \\*\\*"), " "))
        }
        while (res.lastOrNull()?.isEmpty() == true) res.removeAt(res.lastIndex)
        // Un párrafo vacío en el HTML es un espacio que el autor dejó a propósito: se conserva.
        return res.joinToString("\n")
    }
}
