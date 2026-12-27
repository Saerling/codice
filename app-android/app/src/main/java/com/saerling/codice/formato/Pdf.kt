package com.saerling.codice.formato

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import androidx.core.content.res.ResourcesCompat
import java.io.OutputStream

/**
 * Maquetación en PDF (A5 de novela o carta): capítulos en página nueva, sangría, cortes centrados,
 * imágenes, números de página y la fuente elegida. El modo página de la app usa este mismo PDF,
 * así lo que ves es exactamente lo que exportas (y el número de páginas coincide).
 */
object Pdf {
    data class Formato(val ancho: Int, val alto: Int, val margen: Int, val tamano: Float, val interlineado: Float)
    val A5 = Formato(420, 595, 50, 10.5f, 1.45f)
    val CARTA = Formato(612, 792, 72, 12f, 1.5f)

    fun generar(ctx: Context, l: Libro, salida: OutputStream, fuenteRegular: Int?, fuenteItalica: Int?, f: Formato = A5, espacioParrafos: Boolean = false, alCapitulo: (Int) -> Unit = {}): Int {
        val regular = fuenteRegular?.let { runCatching { ResourcesCompat.getFont(ctx, it) }.getOrNull() } ?: Typeface.SERIF
        val italica = fuenteItalica?.let { runCatching { ResourcesCompat.getFont(ctx, it) }.getOrNull() } ?: Typeface.create(regular, Typeface.ITALIC)
        val doc = PdfDocument()
        val anchoTexto = f.ancho - 2 * f.margen
        val pintura = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = regular; textSize = f.tamano; color = Color.BLACK }
        val pie = TextPaint(pintura).apply { textSize = f.tamano * 0.8f; color = Color.DKGRAY }
        var numero = 0
        /** Páginas del principio que no llevan número. */
        var cubiertas = 1
        var pagina: PdfDocument.Page? = null
        var y = 0f
        val abajo = (f.alto - f.margen).toFloat()

        fun cerrar() {
            pagina?.let { pg ->
                if (numero > cubiertas) { val s = "$numero"; pg.canvas.drawText(s, (f.ancho - pie.measureText(s)) / 2f, f.alto - f.margen / 2f, pie) }
                doc.finishPage(pg)
            }
            pagina = null
        }
        fun nueva() { cerrar(); numero++; pagina = doc.startPage(PdfDocument.PageInfo.Builder(f.ancho, f.alto, numero).create()); y = f.margen.toFloat() }
        fun layout(texto: CharSequence, p: TextPaint = pintura) =
            StaticLayout.Builder.obtain(texto, 0, texto.length, p, anchoTexto).setLineSpacing(0f, f.interlineado).setIncludePad(false).build()

        /** Dibuja un bloque de texto partiéndolo entre páginas por líneas. */
        fun dibujar(texto: CharSequence, p: TextPaint = pintura, antes: Float = 0f) {
            if (pagina == null) nueva()
            y += antes
            val lay = layout(texto, p)
            var linea = 0
            while (linea < lay.lineCount) {
                if (y + (lay.getLineBottom(linea) - lay.getLineTop(linea)) > abajo) nueva()
                var ultima = linea
                while (ultima + 1 < lay.lineCount && y + (lay.getLineBottom(ultima + 1) - lay.getLineTop(linea)) <= abajo) ultima++
                val c = pagina!!.canvas
                c.save()
                c.clipRect(0f, y, f.ancho.toFloat(), y + lay.getLineBottom(ultima) - lay.getLineTop(linea))
                c.translate(f.margen.toFloat(), y - lay.getLineTop(linea))
                lay.draw(c)
                c.restore()
                y += lay.getLineBottom(ultima) - lay.getLineTop(linea)
                linea = ultima + 1
            }
        }

        fun parrafo(sb: SpannableStringBuilder, tramos: List<Tramo>, centrado: Boolean) {
            val ini = sb.length
            tramos.forEach { t ->
                val s = sb.length
                sb.append(t.texto)
                if (t.cursiva) sb.setSpan(TypefaceSpan(italica), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (t.negrita) sb.setSpan(StyleSpan(Typeface.BOLD), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            sb.append('\n')
            if (centrado) sb.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), ini, sb.length, Spanned.SPAN_PARAGRAPH)
            else sb.setSpan(LeadingMarginSpan.Standard((f.tamano * 1.6f).toInt(), 0), ini, sb.length, Spanned.SPAN_PARAGRAPH)
        }

        // La imagen de portada, a página entera y sin número.
        l.portada?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size) }?.let { bmp ->
            cubiertas = 2; nueva()
            val e = maxOf(f.ancho.toFloat() / bmp.width, f.alto.toFloat() / bmp.height)
            val an = bmp.width * e; val al = bmp.height * e
            pagina!!.canvas.drawBitmap(bmp, null, RectF((f.ancho - an) / 2, (f.alto - al) / 2, (f.ancho + an) / 2, (f.alto + al) / 2), null)
        }
        // Portada
        nueva()
        y = f.alto * 0.32f
        dibujar(SpannableStringBuilder(l.titulo).apply { setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, length, 0) }, TextPaint(pintura).apply { textSize = f.tamano * 2.1f })
        if (l.autor.isNotBlank()) dibujar(SpannableStringBuilder(l.autor).apply { setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, length, 0); setSpan(TypefaceSpan(italica), 0, length, 0) }, TextPaint(pintura).apply { textSize = f.tamano * 1.2f }, f.tamano * 2)

        fun capitulo(titulo: String, md: String) {
            nueva()
            y = f.margen + f.alto * 0.12f
            dibujar(SpannableStringBuilder(titulo).apply { setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, length, 0); setSpan(StyleSpan(Typeface.BOLD), 0, length, 0) }, TextPaint(pintura).apply { textSize = f.tamano * 1.5f })
            y += f.tamano * 2.5f
            var sb = SpannableStringBuilder()
            fun soltar() { if (sb.isNotEmpty()) { dibujar(sb.subSequence(0, sb.length - 1)); sb = SpannableStringBuilder() } }
            Marcado.bloques(md).forEach { b ->
                when (b) {
                    is Bloque.Parrafo -> { parrafo(sb, b.tramos, false); if (espacioParrafos) sb.append('\n') }
                    Bloque.Corte -> parrafo(sb, listOf(Tramo("*   *   *")), true)
                    Bloque.Vacio -> sb.append(" \n")
                    is Bloque.Titulo -> parrafo(sb, listOf(Tramo(b.texto, negrita = true)), true)
                    is Bloque.Imagen -> {
                        soltar()
                        val bytes = l.imagen(b.ruta) ?: return@forEach
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@forEach
                        val ancho = anchoTexto.toFloat()
                        val alto = (ancho * bmp.height / bmp.width).coerceAtMost(abajo - f.margen)
                        val anchoFinal = alto * bmp.width / bmp.height
                        if (y + alto > abajo) nueva()
                        val x = f.margen + (ancho - anchoFinal) / 2f
                        pagina!!.canvas.drawBitmap(bmp, null, RectF(x, y + 6, x + anchoFinal, y + 6 + alto), null)
                        y += alto + 14
                    }
                }
            }
            soltar()
        }
        l.capitulos.forEachIndexed { i, c ->
            l.parteEn(i)?.let { parte ->
                nueva(); y = f.alto * 0.38f
                dibujar(SpannableStringBuilder(parte).apply { setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, length, 0) }, TextPaint(pintura).apply { textSize = f.tamano * 2f })
            }
            alCapitulo(numero + 1) // en qué página empieza
            capitulo(l.tituloCapitulo(i), c.texto)
        }
        if (l.certificado.isNotEmpty()) capitulo(l.certificado.first(), l.certificado.drop(1).joinToString("\n\n"))
        cerrar()
        doc.writeTo(salida)
        doc.close()
        return numero
    }
}
