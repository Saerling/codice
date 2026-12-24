package com.saerling.codice.formato

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.saerling.codice.R
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.OutputWStream
import org.jetbrains.skia.Rect
import org.jetbrains.skia.pdf.PDFDocument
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

    private fun familia(regular: Int?, italica: Int?): FontFamily {
        if (regular == null) return FontFamily.Serif
        val nombre = R.rutas.getValue(regular)
        val negritaAparte = R.rutas.entries.firstOrNull { it.value == nombre.replace(".ttf", "_b.ttf") }?.key
        return FontFamily(
            listOfNotNull(
                Font(regular, FontWeight.Normal),
                Font(negritaAparte ?: regular, FontWeight.Bold),
                italica?.let { Font(it, FontWeight.Normal, FontStyle.Italic) },
                italica?.let { Font(it, FontWeight.Bold, FontStyle.Italic) },
            ),
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun generar(ctx: Context, l: Libro, salida: OutputStream, fuenteRegular: Int?, fuenteItalica: Int?, f: Formato = A5, espacioParrafos: Boolean = false): Int {
        val medidor = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr, 0)
        val doc = PDFDocument.make(OutputWStream(salida))
        val anchoTexto = f.ancho - 2 * f.margen
        val fuente = familia(fuenteRegular, fuenteItalica)
        fun estilo(tam: Float) = TextStyle(fontFamily = fuente, fontSize = tam.sp, lineHeight = (tam * f.interlineado).sp, color = Color.Black)
        val normal = estilo(f.tamano)
        val centrado = ParagraphStyle(textAlign = TextAlign.Center)
        val sangrado = ParagraphStyle(textIndent = TextIndent(firstLine = (f.tamano * 1.6f).sp))
        val abajo = (f.alto - f.margen).toFloat()
        var numero = 0
        var pagina: org.jetbrains.skia.Canvas? = null
        var y = 0f

        fun cerrar() {
            pagina?.let { c ->
                if (numero > 1) {
                    val n = medidor.measure("$numero", estilo(f.tamano * 0.8f).copy(color = Color.DarkGray))
                    n.multiParagraph.let { m ->
                        c.save()
                        c.translate((f.ancho - n.size.width) / 2f, f.alto - f.margen / 2f - n.firstBaseline)
                        m.paint(c.asComposeCanvas(), Color.DarkGray)
                        c.restore()
                    }
                }
                doc.endPage()
            }
            pagina = null
        }
        fun nueva() { cerrar(); numero++; pagina = doc.beginPage(f.ancho.toFloat(), f.alto.toFloat()); y = f.margen.toFloat() }

        /** Dibuja un bloque de texto partiéndolo entre páginas por líneas. */
        fun dibujar(texto: AnnotatedString, st: TextStyle = normal, antes: Float = 0f) {
            if (texto.isEmpty()) return
            if (pagina == null) nueva()
            y += antes
            val lay = medidor.measure(texto, st, constraints = Constraints(minWidth = anchoTexto, maxWidth = anchoTexto))
            var linea = 0
            while (linea < lay.lineCount) {
                if (y > f.margen && y + (lay.getLineBottom(linea) - lay.getLineTop(linea)) > abajo) nueva()
                var ultima = linea
                while (ultima + 1 < lay.lineCount && y + (lay.getLineBottom(ultima + 1) - lay.getLineTop(linea)) <= abajo) ultima++
                val alto = lay.getLineBottom(ultima) - lay.getLineTop(linea)
                val c = pagina!!
                c.save()
                c.clipRect(Rect.makeLTRB(0f, y, f.ancho.toFloat(), y + alto))
                c.translate(f.margen.toFloat(), y - lay.getLineTop(linea))
                lay.multiParagraph.paint(c.asComposeCanvas(), Color.Black)
                c.restore()
                y += alto
                linea = ultima + 1
            }
        }

        fun AnnotatedString.Builder.parrafo(tramos: List<Tramo>, centro: Boolean) = withStyle(if (centro) centrado else sangrado) {
            if (tramos.all { it.texto.isEmpty() }) append(" ")
            tramos.forEach { t ->
                withStyle(SpanStyle(fontStyle = if (t.cursiva) FontStyle.Italic else null, fontWeight = if (t.negrita) FontWeight.Bold else null)) { append(t.texto) }
            }
        }

        // Portada
        nueva()
        y = f.alto * 0.32f
        dibujar(AnnotatedString(l.titulo), estilo(f.tamano * 2.1f).copy(textAlign = TextAlign.Center))
        if (l.autor.isNotBlank()) dibujar(AnnotatedString(l.autor), estilo(f.tamano * 1.2f).copy(textAlign = TextAlign.Center, fontStyle = FontStyle.Italic), f.tamano * 2)

        fun capitulo(titulo: String, md: String) {
            nueva()
            y = f.margen + f.alto * 0.12f
            dibujar(AnnotatedString(titulo), estilo(f.tamano * 1.5f).copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Bold))
            y += f.tamano * 2.5f
            val pendiente = ArrayList<AnnotatedString.Builder.() -> Unit>()
            fun soltar() { if (pendiente.isNotEmpty()) { dibujar(buildAnnotatedString { pendiente.forEach { it() } }); pendiente.clear() } }
            val vacia: AnnotatedString.Builder.() -> Unit = { withStyle(ParagraphStyle()) { append(" ") } }
            Marcado.bloques(md).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> { pendiente.add { parrafo(b.tramos, false) }; if (espacioParrafos) pendiente.add(vacia) }
                    Bloque.Corte -> pendiente.add { parrafo(listOf(Tramo("*   *   *")), true) }
                    Bloque.Vacio -> pendiente.add(vacia)
                    is Bloque.Titulo -> pendiente.add { parrafo(listOf(Tramo(b.texto, negrita = true)), true) }
                    is Bloque.Imagen -> {
                        soltar()
                        val bytes = l.imagen(b.ruta) ?: return@forEach
                        val img = runCatching { Image.makeFromEncoded(bytes) }.getOrNull() ?: return@forEach
                        val alto = (anchoTexto.toFloat() * img.height / img.width).coerceAtMost(abajo - f.margen)
                        val ancho = alto * img.width / img.height
                        if (y + alto > abajo) nueva()
                        val x = f.margen + (anchoTexto - ancho) / 2f
                        pagina!!.drawImageRect(img, Rect.makeWH(img.width.toFloat(), img.height.toFloat()), Rect.makeXYWH(x, y + 6, ancho, alto), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                        y += alto + 14
                    }
                }
            }
            soltar()
        }
        l.capitulos.forEachIndexed { i, c -> capitulo(l.tituloCapitulo(i), c.texto) }
        if (l.certificado.isNotEmpty()) capitulo(l.certificado.first(), l.certificado.drop(1).joinToString("\n\n"))
        cerrar()
        doc.close()
        salida.flush()
        return numero
    }
}
