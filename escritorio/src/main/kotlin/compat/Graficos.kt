@file:Suppress("unused", "UNUSED_PARAMETER")

package android.graphics

import org.jetbrains.skia.Canvas as LienzoSkia
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Color {
    const val WHITE = -0x1
    const val BLACK = -0x1000000
    const val TRANSPARENT = 0
}

/** Mapa de bits con la misma forma que el de Android, sobre Skia. */
class Bitmap(val skia: org.jetbrains.skia.Bitmap) {
    enum class Config { ARGB_8888 }
    enum class CompressFormat(val skia: EncodedImageFormat) { JPEG(EncodedImageFormat.JPEG), PNG(EncodedImageFormat.PNG), WEBP(EncodedImageFormat.WEBP) }

    val width: Int get() = skia.width
    val height: Int get() = skia.height
    val byteCount: Int get() = skia.width * skia.height * 4

    fun eraseColor(color: Int) { skia.erase(color) }

    fun setPixels(px: IntArray, inicio: Int, ancho: Int, x: Int, y: Int, w: Int, h: Int) {
        val b = ByteBuffer.allocate(w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (fila in 0 until h) for (col in 0 until w) b.putInt(px[inicio + fila * ancho + col])
        val img = Image.makeRaster(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), b.array(), w * 4)
        LienzoSkia(skia).drawImage(img, x.toFloat(), y.toFloat())
        skia.notifyPixelsChanged()
    }

    fun compress(formato: CompressFormat, calidad: Int, salida: OutputStream): Boolean {
        val d = Image.makeFromBitmap(skia).encodeToData(formato.skia, calidad) ?: return false
        salida.write(d.bytes)
        return true
    }

    companion object {
        fun createBitmap(w: Int, h: Int, c: Config): Bitmap =
            Bitmap(org.jetbrains.skia.Bitmap().apply { allocN32Pixels(w.coerceAtLeast(1), h.coerceAtLeast(1)); erase(0) })

        fun createScaledBitmap(b: Bitmap, w: Int, h: Int, filtrar: Boolean): Bitmap = escalada(Image.makeFromBitmap(b.skia), w, h)

        internal fun escalada(img: Image, w: Int, h: Int): Bitmap = createBitmap(w, h, Config.ARGB_8888).also { r ->
            LienzoSkia(r.skia).drawImageRect(img, Rect.makeWH(img.width.toFloat(), img.height.toFloat()), Rect.makeWH(r.width.toFloat(), r.height.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
        }
    }
}

object BitmapFactory {
    class Options {
        var inJustDecodeBounds = false
        var inSampleSize = 1
        var outWidth = -1
        var outHeight = -1
    }

    fun decodeFile(ruta: String, o: Options? = null): Bitmap? = File(ruta).takeIf { it.exists() }?.let { decodificar(it.readBytes(), o) }
    fun decodeStream(s: InputStream, relleno: Any? = null, o: Options? = null): Bitmap? = decodificar(s.readBytes(), o)
    fun decodeByteArray(b: ByteArray, ini: Int, n: Int, o: Options? = null): Bitmap? = decodificar(b.copyOfRange(ini, ini + n), o)

    private fun decodificar(b: ByteArray, o: Options?): Bitmap? = runCatching {
        if (o?.inJustDecodeBounds == true) {
            val c = Codec.makeFromData(Data.makeFromBytes(b))
            o.outWidth = c.width; o.outHeight = c.height
            return null
        }
        val img = Image.makeFromEncoded(b)
        val m = (o?.inSampleSize ?: 1).coerceAtLeast(1)
        Bitmap.escalada(img, (img.width / m).coerceAtLeast(1), (img.height / m).coerceAtLeast(1))
    }.getOrNull()
}
