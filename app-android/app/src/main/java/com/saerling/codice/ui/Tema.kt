package com.saerling.codice.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saerling.codice.R

/** Paleta Nord: Polar Night para superficies, Frost para acentos, Aurora para señales. */
@Immutable
data class Paleta(
    val fondo: Color,
    val tarjeta: Color,
    val control: Color,
    val linea: Color,
    val borde: Color,
    val texto: Color,
    val texto2: Color,
    val tenue: Color,
    val acento: Color,
    val acento2: Color,
    val acento3: Color,
    val sobreAcento: Color,
    val vidrio: Color,
    val tinta: Color,
    val rojo: Color = Color(0xFFBF616A),
    val naranja: Color = Color(0xFFD08770),
    val amarillo: Color = Color(0xFFEBCB8B),
    val verde: Color = Color(0xFFA3BE8C),
    val morado: Color = Color(0xFFB48EAD),
    val claro: Boolean = false,
)

val PaletaOscura = Paleta(
    fondo = Color(0xFF2E3440),
    tarjeta = Color(0xFF3B4252),
    control = Color(0xFF434C5E),
    linea = Color(0x14D8DEE9),
    borde = Color(0xFF4C566A),
    texto = Color(0xFFECEFF4),
    texto2 = Color(0xFFD8DEE9),
    tenue = Color(0xFF97A1B3),
    acento = Color(0xFF88C0D0),
    acento2 = Color(0xFF81A1C1),
    acento3 = Color(0xFF5E81AC),
    sobreAcento = Color(0xFF2E3440),
    vidrio = Color(0xD93B4252),
    tinta = Color(0xFFE5E9F0),
)

val PaletaClara = Paleta(
    fondo = Color(0xFFE5E9F0),
    tarjeta = Color(0xFFF3F5F8),
    control = Color(0xFFDDE3EC),
    linea = Color(0x142E3440),
    borde = Color(0xFFC9D1DD),
    texto = Color(0xFF2E3440),
    texto2 = Color(0xFF3B4252),
    tenue = Color(0xFF677086),
    acento = Color(0xFF5E81AC),
    acento2 = Color(0xFF81A1C1),
    acento3 = Color(0xFF4C6A93),
    sobreAcento = Color(0xFFF3F5F8),
    vidrio = Color(0xDDF3F5F8),
    tinta = Color(0xFF2E3440),
    amarillo = Color(0xFFB8913A),
    verde = Color(0xFF6E9A52),
    claro = true,
)

val LocalPaleta = staticCompositionLocalOf { PaletaOscura }

/** Inter (variable) para la interfaz, Literata (variable) para el manuscrito. */
val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

val Literata = FontFamily(
    Font(R.font.literata, FontWeight.Normal),
    Font(R.font.literata, FontWeight.SemiBold),
    Font(R.font.literata_italica, FontWeight.Normal, FontStyle.Italic),
)

object Tipo {
    // v0.2: títulos en serif (tendencia editorial / type-first); la interfaz sigue en Inter.
    val titulo = TextStyle(fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 29.sp, letterSpacing = (-0.012).em, lineHeight = 34.sp)
    val antetitulo = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.14.em)
    val subtitulo = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.01).em)
    val cuerpo = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp)
    val fuerte = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, lineHeight = 19.sp)
    val pequeno = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
    val diminuto = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
    val etiqueta = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.08.em)
    val prosa = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 27.sp)
}

@Composable
fun TemaCodice(claro: Boolean, contenido: @Composable () -> Unit) {
    val p = if (claro) PaletaClara else PaletaOscura
    val esquema = if (claro) {
        lightColorScheme(primary = p.acento, onPrimary = p.sobreAcento, background = p.fondo, surface = p.tarjeta, onSurface = p.texto, surfaceContainer = p.tarjeta)
    } else {
        darkColorScheme(primary = p.acento, onPrimary = p.sobreAcento, background = p.fondo, surface = p.tarjeta, onSurface = p.texto, surfaceContainer = p.tarjeta)
    }
    CompositionLocalProvider(LocalPaleta provides p) {
        MaterialTheme(colorScheme = esquema, content = contenido)
    }
}

val nord: Paleta
    @Composable get() = LocalPaleta.current
