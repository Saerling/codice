package com.saerling.codice.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.saerling.codice.CodiceApp
import com.saerling.codice.R
import java.util.concurrent.ConcurrentHashMap

private val mapa: ImageBitmap by lazy {
    org.jetbrains.skia.Image.makeFromEncoded(CodiceApp::class.java.getResourceAsStream("/drawable-nodpi/luz_mapa.webp")!!.readBytes()).toComposeImageBitmap()
}

/** El mapa de la luz (ver Luz.kt). */
@Composable
fun mapaLuz(): ImageBitmap = mapa

/** En Linux no hay barra de estado que teñir. */
@Composable
fun BarrasDelSistema(claro: Boolean) = Unit

/** Hay teclado y ratón siempre: el editor toma el cursor al abrirse y al hacer clic en la hoja. */
const val ES_PC = true

private val fuentes = ConcurrentHashMap<Int, ByteArray>()

/**
 * Una fuente de res/font. No se usa Font(recurso, …) de Compose: en el PC esa función existe pero no carga nada, y
 * el texto sale con la fuente del sistema sin avisar.
 */
fun fuente(recurso: Int, peso: FontWeight = FontWeight.Normal, estilo: FontStyle = FontStyle.Normal, ajustes: FontVariation.Settings? = null): Font {
    val ruta = R.rutas.getValue(recurso)
    val datos = fuentes.getOrPut(recurso) { CodiceApp::class.java.getResourceAsStream("/$ruta")!!.use { it.readBytes() } }
    return androidx.compose.ui.text.platform.Font("$ruta ${peso.weight}", { datos }, peso, estilo, ajustes ?: FontVariation.Settings(FontVariation.weight(peso.weight)))
}
