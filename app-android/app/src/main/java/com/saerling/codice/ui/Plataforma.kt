@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.saerling.codice.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.saerling.codice.R

/* Lo poco del diseño que depende de Android. En otra plataforma se cambia este archivo y nada más. */

/** El mapa de la luz (ver Luz.kt). */
@Composable
fun mapaLuz(): ImageBitmap = ImageBitmap.imageResource(R.drawable.luz_mapa)

/** Íconos de la barra de estado oscuros sobre temas claros y claros sobre oscuros. */
@Composable
fun BarrasDelSistema(claro: Boolean) {
    val vista = LocalView.current
    val actividad = LocalContext.current.actividad() ?: return
    SideEffect {
        WindowCompat.getInsetsController(actividad.window, vista).apply { isAppearanceLightStatusBars = claro; isAppearanceLightNavigationBars = claro }
    }
}

/** En el PC el editor toma el teclado al abrirse; aquí no, para no sacar el teclado sin que lo pidas. */
const val ES_PC = false

/** Una fuente de res/font; con [ajustes] si es variable. */
fun fuente(recurso: Int, peso: FontWeight = FontWeight.Normal, estilo: FontStyle = FontStyle.Normal, ajustes: FontVariation.Settings? = null): Font =
    if (ajustes == null) Font(recurso, peso, estilo) else Font(recurso, peso, estilo, variationSettings = ajustes)
