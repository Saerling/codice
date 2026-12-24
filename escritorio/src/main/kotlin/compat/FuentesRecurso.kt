package androidx.compose.ui.text.font

import com.saerling.codice.R
import java.util.concurrent.ConcurrentHashMap

private val datos = ConcurrentHashMap<Int, ByteArray>()
private fun datosDe(id: Int) = datos.getOrPut(id) { R::class.java.classLoader.getResourceAsStream(R.rutas.getValue(id))!!.use { it.readBytes() } }

/** ¿Trae ejes de variación? (tabla «fvar» del archivo). */
private fun esVariable(b: ByteArray): Boolean {
    val tablas = ((b[4].toInt() and 0xff) shl 8) or (b[5].toInt() and 0xff)
    return (0 until tablas).any { String(b, 12 + it * 16, 4, Charsets.ISO_8859_1) == "fvar" }
}

/**
 * Font(R.font.x, …) como en Android, leyendo la fuente incluida en la app. A las variables se les fija solo el
 * peso y a las estáticas nada: con otros ajustes Skia pone sin avisar la fuente del sistema.
 */
@Suppress("UNUSED_PARAMETER")
fun Font(
    resId: Int,
    weight: FontWeight = FontWeight.Normal,
    style: FontStyle = FontStyle.Normal,
    loadingStrategy: FontLoadingStrategy = FontLoadingStrategy.Blocking,
    variationSettings: FontVariation.Settings? = null,
): Font {
    val b = datosDe(resId)
    val ajustes = if (esVariable(b)) variationSettings ?: FontVariation.Settings(FontVariation.weight(weight.weight)) else FontVariation.Settings()
    return androidx.compose.ui.text.platform.Font(identity = "${R.rutas.getValue(resId)}|${weight.weight}|$style", getData = { b }, weight = weight, style = style, variationSettings = ajustes)
}
