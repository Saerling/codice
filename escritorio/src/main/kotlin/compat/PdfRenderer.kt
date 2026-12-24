@file:Suppress("UNUSED_PARAMETER")

package android.graphics.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.io.ByteArrayOutputStream
import java.io.Closeable
import javax.imageio.ImageIO

/** Pinta las páginas de un PDF, para el modo página. */
class PdfRenderer(pfd: ParcelFileDescriptor) : Closeable {
    private val doc = Loader.loadPDF(pfd.archivo)
    private val pintor = PDFRenderer(doc)
    val pageCount: Int get() = doc.numberOfPages

    fun openPage(i: Int) = Page(this, i)
    override fun close() = doc.close()

    /** Va fuera de «inner» para poder tener constantes, como en Android. */
    class Page internal constructor(private val r: PdfRenderer, private val i: Int) : Closeable {
        private val caja = r.doc.getPage(i).mediaBox
        val width: Int get() = caja.width.toInt()
        val height: Int get() = caja.height.toInt()

        fun render(b: Bitmap, recorte: Any?, matriz: Any?, modo: Int) {
            val img = r.pintor.renderImage(i, b.width / caja.width, ImageType.RGB)
            val png = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
            val pagina = BitmapFactory.decodeByteArray(png, 0, png.size) ?: return
            org.jetbrains.skia.Canvas(b.skia).drawImage(org.jetbrains.skia.Image.makeFromBitmap(pagina.skia), 0f, 0f)
        }

        override fun close() {}

        companion object {
            const val RENDER_MODE_FOR_DISPLAY = 1
        }
    }
}
