package com.saerling.codice.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.saerling.codice.CodiceApp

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
