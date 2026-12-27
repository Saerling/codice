package com.saerling.codice.formato

import android.content.Context
import com.saerling.codice.R
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode
import org.apache.pdfbox.util.Matrix
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.awt.Color
import java.io.InputStream
import java.io.OutputStream

/**
 * La misma maquetación que en Android (A5 de novela o carta): capítulos en página nueva, sangría, cortes
 * centrados, imágenes, números de página y la fuente elegida, con texto seleccionable. El modo página
 * de la app usa este mismo PDF.
 */
object Pdf {
    data class Formato(val ancho: Int, val alto: Int, val margen: Int, val tamano: Float, val interlineado: Float)
    val A5 = Formato(420, 595, 50, 10.5f, 1.45f)
    val CARTA = Formato(612, 792, 72, 12f, 1.5f)

    /** Una fuente del PDF y, si la familia no trae esa variante, cómo imitarla. */
    private class Letra(val fuente: PDFont, val engrosar: Boolean, val inclinar: Boolean)

    /** Trozo de línea con un solo estilo. */
    private class Trozo(val texto: String, val letra: Letra, val ancho: Float)

    private fun recurso(ruta: String): InputStream? = Pdf::class.java.classLoader.getResourceAsStream(ruta)

    private class Fuentes(private val doc: PDDocument, regular: Int?, italica: Int?) {
        private val nombre = R.rutas[regular ?: R.font.literata]!!.substringAfter('/').removeSuffix(".ttf")
        private val nombreItalica = italica?.let { R.rutas[it]!!.substringAfter('/').removeSuffix(".ttf") } ?: if (regular == null) "literata_italica" else null
        private val cargadas = HashMap<String, PDFont?>()

        /** Las variables se reparten en pesos fijos al compilar (paquete/fuentes-pdf.py); si no están, va la original. */
        private fun cargar(archivo: String): PDFont? = cargadas.getOrPut(archivo) { recurso(archivo)?.use { PDType0Font.load(doc, it, true) } }
        private fun peso(n: String, w: Int) = cargar("pdf/$n-$w.ttf")

        fun letra(negrita: Boolean, cursiva: Boolean): Letra {
            val n = if (cursiva && nombreItalica != null) nombreItalica else nombre
            val inclinar = cursiva && nombreItalica == null
            if (negrita) {
                (peso(n, 700) ?: if (n == nombre) cargar("font/${n}_b.ttf") else null)?.let { return Letra(it, false, inclinar) }
            }
            return Letra(peso(n, 400) ?: cargar("font/$n.ttf")!!, negrita, inclinar)
        }

        /** Para signos que la fuente elegida no tiene. */
        val reserva: List<PDFont> by lazy { listOfNotNull(peso("literata", 400) ?: cargar("font/literata.ttf"), peso("inter", 400) ?: cargar("font/inter.ttf")) }

        private val sabe = HashMap<Pair<PDFont, Int>, Boolean>()
        fun tiene(f: PDFont, cp: Int) = sabe.getOrPut(f to cp) { runCatching { f.encode(String(Character.toChars(cp))); true }.getOrDefault(false) }
    }

    @Suppress("UNUSED_PARAMETER")
    fun generar(ctx: Context, l: Libro, salida: OutputStream, fuenteRegular: Int?, fuenteItalica: Int?, f: Formato = A5, espacioParrafos: Boolean = false, alCapitulo: (Int) -> Unit = {}): Int = PDDocument().use { doc ->
        val fuentes = Fuentes(doc, fuenteRegular, fuenteItalica)
        doc.documentInformation.apply { title = l.titulo; if (l.autor.isNotBlank()) author = l.autor; creator = "Códice" }
        val anchoTexto = (f.ancho - 2 * f.margen).toFloat()
        val abajo = (f.alto - f.margen).toFloat()
        var numero = 0
        /** Páginas del principio que no llevan número. */
        var cubiertas = 1
        var hoja: PDPageContentStream? = null
        var y = 0f // desde arriba

        fun medir(s: String, fuente: PDFont, tam: Float) = fuente.getStringWidth(s) / 1000f * tam

        fun pintar(c: PDPageContentStream, t: Trozo, x: Float, base: Float, tam: Float, color: Color) {
            c.beginText()
            c.setFont(t.letra.fuente, tam)
            c.setNonStrokingColor(color)
            if (t.letra.engrosar) { c.setStrokingColor(color); c.setLineWidth(tam * 0.03f); c.setRenderingMode(RenderingMode.FILL_STROKE) } else c.setRenderingMode(RenderingMode.FILL)
            c.setTextMatrix(Matrix(1f, 0f, if (t.letra.inclinar) 0.21f else 0f, 1f, x, f.alto - base))
            c.showText(t.texto)
            c.endText()
        }

        /** Parte un texto en trozos cambiando de fuente donde falte un signo. */
        fun trocear(texto: String, letra: Letra, tam: Float): List<Trozo> {
            val res = ArrayList<Trozo>()
            val sb = StringBuilder()
            var actual = letra
            fun soltar() { if (sb.isNotEmpty()) { res.add(Trozo(sb.toString(), actual, medir(sb.toString(), actual.fuente, tam))); sb.setLength(0) } }
            texto.codePoints().forEach { cp ->
                if (cp < 32 || cp == 0x200B || cp == 0xFEFF || cp == 0xFE0F) return@forEach
                val fuente = if (fuentes.tiene(letra.fuente, cp)) letra.fuente else fuentes.reserva.firstOrNull { fuentes.tiene(it, cp) }
                val nueva = if (fuente == null || fuente === letra.fuente) letra else Letra(fuente, letra.engrosar, letra.inclinar)
                if (nueva.fuente !== actual.fuente) { soltar(); actual = nueva }
                sb.append(if (fuente == null) "?" else String(Character.toChars(cp)))
            }
            soltar()
            return res
        }

        fun cerrar() {
            hoja?.let { c ->
                if (numero > cubiertas) {
                    val tam = f.tamano * 0.8f
                    val t = trocear("$numero", fuentes.letra(false, false), tam)
                    pintar(c, t.first(), (f.ancho - t.first().ancho) / 2f, f.alto - f.margen / 2f, tam, Color.DARK_GRAY)
                }
                c.close()
            }
            hoja = null
        }
        fun nueva() {
            cerrar(); numero++
            val pg = PDPage(PDRectangle(f.ancho.toFloat(), f.alto.toFloat()))
            doc.addPage(pg)
            hoja = PDPageContentStream(doc, pg)
            y = f.margen.toFloat()
        }

        /** Un párrafo: reparte las palabras en líneas y pasa de página cuando no caben. */
        fun parrafo(tramos: List<Tramo>, tam: Float = f.tamano, centrado: Boolean = false, sangria: Float = 0f) {
            val base = fuentes.letra(false, false).fuente
            val sube = base.fontDescriptor.ascent / 1000f * tam
            val altoLinea = (base.fontDescriptor.ascent - base.fontDescriptor.descent) / 1000f * tam * f.interlineado
            // Palabras (con sus trozos, porque una palabra puede mezclar estilos) y el espacio que llevan antes.
            class Palabra(val trozos: ArrayList<Trozo> = ArrayList(), var antes: Trozo? = null) { val ancho get() = trozos.sumOf { it.ancho.toDouble() }.toFloat() }
            val palabras = ArrayList<Palabra>()
            var abierta: Palabra? = null
            for (t in tramos) {
                val letra = fuentes.letra(t.negrita, t.cursiva)
                for (parte in Regex("[ \\t\\n]+|[^ \\t\\n]+").findAll(t.texto).map { it.value }) {
                    if (parte.isBlank() && parte.none { it == '\u00A0' }) {
                        abierta = Palabra(antes = trocear(" ".repeat(parte.length), letra, tam).firstOrNull())
                    } else {
                        val p = abierta ?: Palabra().also { abierta = it }
                        if (palabras.lastOrNull() !== p) palabras.add(p)
                        // Una palabra más ancha que la página se corta donde haga falta.
                        if (medir0(parte, letra, tam, ::trocear) > anchoTexto) parte.forEach { ch -> val q = Palabra(ArrayList(trocear(ch.toString(), letra, tam))); palabras.add(q); abierta = q }
                        else p.trozos.addAll(trocear(parte, letra, tam))
                    }
                }
            }
            palabras.removeAll { it.trozos.isEmpty() }
            fun linea(ps: List<Palabra>, primera: Boolean) {
                if (hoja == null) nueva()
                if (y > f.margen && y + altoLinea > abajo) nueva()
                var ancho = 0f
                ps.forEachIndexed { i, p -> ancho += p.ancho + if (i > 0) p.antes?.ancho ?: 0f else 0f }
                var x = f.margen + if (centrado) (anchoTexto - ancho) / 2f else if (primera) sangria else 0f
                val pie = y + (altoLinea - (base.fontDescriptor.ascent - base.fontDescriptor.descent) / 1000f * tam) / 2f + sube
                // Trozos seguidos con la misma letra van juntos: así el texto se copia bien del PDF.
                val seguidos = ArrayList<Trozo>()
                ps.forEachIndexed { i, p -> if (i > 0) p.antes?.let { seguidos.add(it) }; seguidos.addAll(p.trozos) }
                var i = 0
                while (i < seguidos.size) {
                    var j = i
                    while (j + 1 < seguidos.size && seguidos[j + 1].letra.fuente === seguidos[i].letra.fuente && seguidos[j + 1].letra.engrosar == seguidos[i].letra.engrosar && seguidos[j + 1].letra.inclinar == seguidos[i].letra.inclinar) j++
                    val g = seguidos.subList(i, j + 1)
                    val t = Trozo(g.joinToString("") { it.texto }, g[0].letra, g.sumOf { it.ancho.toDouble() }.toFloat())
                    pintar(hoja!!, t, x, pie, tam, Color.BLACK)
                    x += t.ancho
                    i = j + 1
                }
                y += altoLinea
            }
            if (palabras.isEmpty()) { linea(emptyList(), true); return }
            var renglon = ArrayList<Palabra>()
            var ancho = sangria
            var primera = true
            for (p in palabras) {
                val conEspacio = if (renglon.isEmpty()) 0f else p.antes?.ancho ?: 0f
                if (renglon.isNotEmpty() && ancho + conEspacio + p.ancho > anchoTexto) {
                    linea(renglon, primera); primera = false
                    renglon = arrayListOf(p); ancho = p.ancho
                } else { renglon.add(p); ancho += conEspacio + p.ancho }
            }
            linea(renglon, primera)
        }

        // La imagen de portada, a página entera y sin número.
        l.portada?.let { b -> runCatching { imagen(doc, b) }.getOrNull() }?.let { img ->
            cubiertas = 2; nueva()
            val e = maxOf(f.ancho.toFloat() / img.width, f.alto.toFloat() / img.height)
            val an = img.width * e; val al = img.height * e
            hoja!!.drawImage(img, (f.ancho - an) / 2, (f.alto - al) / 2, an, al)
        }
        // Portada
        nueva()
        y = f.alto * 0.32f
        parrafo(listOf(Tramo(l.titulo)), f.tamano * 2.1f, centrado = true)
        if (l.autor.isNotBlank()) { y += f.tamano * 2; parrafo(listOf(Tramo(l.autor, cursiva = true)), f.tamano * 1.2f, centrado = true) }

        fun capitulo(titulo: String, md: String) {
            nueva()
            y = f.margen + f.alto * 0.12f
            parrafo(listOf(Tramo(titulo, negrita = true)), f.tamano * 1.5f, centrado = true)
            y += f.tamano * 2.5f
            Marcado.bloques(md).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> { parrafo(b.tramos, sangria = f.tamano * 1.6f); if (espacioParrafos) parrafo(emptyList()) }
                    Bloque.Corte -> parrafo(listOf(Tramo("*   *   *")), centrado = true)
                    Bloque.Vacio -> parrafo(emptyList())
                    is Bloque.Titulo -> parrafo(listOf(Tramo(b.texto, negrita = true)), centrado = true)
                    is Bloque.Imagen -> {
                        val bytes = l.imagen(b.ruta) ?: return@forEach
                        val img = runCatching { imagen(doc, bytes) }.getOrNull() ?: return@forEach
                        val alto = (anchoTexto * img.height / img.width).coerceAtMost(abajo - f.margen - 14)
                        val ancho = alto * img.width / img.height
                        if (y + alto + 6 > abajo) nueva()
                        hoja!!.drawImage(img, f.margen + (anchoTexto - ancho) / 2f, f.alto - (y + 6 + alto), ancho, alto)
                        y += alto + 14
                    }
                }
            }
        }
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { parte -> nueva(); y = f.alto * 0.38f; parrafo(listOf(Tramo(parte)), f.tamano * 2f, centrado = true) }
            alCapitulo(numero + 1) // en qué página empieza
            capitulo(l.tituloCapitulo(i), c.texto)
        }
        if (l.certificado.isNotEmpty()) capitulo(l.certificado.first(), l.certificado.drop(1).joinToString("\n\n"))
        cerrar()
        doc.save(salida)
        numero
    }

    private fun medir0(s: String, letra: Letra, tam: Float, trocear: (String, Letra, Float) -> List<Trozo>) = trocear(s, letra, tam).sumOf { it.ancho.toDouble() }.toFloat()

    private fun imagen(doc: PDDocument, b: ByteArray): PDImageXObject =
        if (b.size > 2 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()) PDImageXObject.createFromByteArray(doc, b, "imagen")
        else PDImageXObject.createFromByteArray(doc, Image.makeFromEncoded(b).encodeToData(EncodedImageFormat.PNG)!!.bytes, "imagen")
}
