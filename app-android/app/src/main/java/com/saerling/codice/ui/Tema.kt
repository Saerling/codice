@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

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
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saerling.codice.R

/** Una paleta por tema. Profundidad por tono, no por sombra. */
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
    fondo = Color(0xFF2E3440), tarjeta = Color(0xFF3B4252), control = Color(0xFF434C5E), linea = Color(0x14D8DEE9),
    borde = Color(0xFF4C566A), texto = Color(0xFFECEFF4), texto2 = Color(0xFFD8DEE9), tenue = Color(0xFF97A1B3),
    acento = Color(0xFF88C0D0), acento2 = Color(0xFF81A1C1), acento3 = Color(0xFF5E81AC), sobreAcento = Color(0xFF2E3440),
    vidrio = Color(0xD93B4252), tinta = Color(0xFFE5E9F0),
)

val PaletaClara = Paleta(
    fondo = Color(0xFFE5E9F0), tarjeta = Color(0xFFF3F5F8), control = Color(0xFFDDE3EC), linea = Color(0x142E3440),
    borde = Color(0xFFC9D1DD), texto = Color(0xFF2E3440), texto2 = Color(0xFF3B4252), tenue = Color(0xFF677086),
    acento = Color(0xFF5E81AC), acento2 = Color(0xFF81A1C1), acento3 = Color(0xFF4C6A93), sobreAcento = Color(0xFFF3F5F8),
    vidrio = Color(0xDDF3F5F8), tinta = Color(0xFF2E3440), amarillo = Color(0xFFB8913A), verde = Color(0xFF6E9A52), claro = true,
)

private fun claro(fondo: Long, tarjeta: Long, control: Long, borde: Long, texto: Long, tenue: Long, acento: Long, acento3: Long) = Paleta(
    fondo = Color(fondo), tarjeta = Color(tarjeta), control = Color(control), linea = Color(texto).copy(alpha = 0.08f), borde = Color(borde),
    texto = Color(texto), texto2 = Color(texto).copy(alpha = 0.85f), tenue = Color(tenue), acento = Color(acento), acento2 = Color(acento).copy(alpha = 0.7f),
    acento3 = Color(acento3), sobreAcento = Color(tarjeta), vidrio = Color(tarjeta).copy(alpha = 0.88f), tinta = Color(texto),
    amarillo = Color(0xFFB8913A), verde = Color(0xFF6E9A52), claro = true,
)

private fun oscuro(fondo: Long, tarjeta: Long, control: Long, borde: Long, texto: Long, tenue: Long, acento: Long, acento3: Long) = Paleta(
    fondo = Color(fondo), tarjeta = Color(tarjeta), control = Color(control), linea = Color(texto).copy(alpha = 0.08f), borde = Color(borde),
    texto = Color(texto), texto2 = Color(texto).copy(alpha = 0.88f), tenue = Color(tenue), acento = Color(acento), acento2 = Color(acento).copy(alpha = 0.75f),
    acento3 = Color(acento3), sobreAcento = Color(fondo), vidrio = Color(tarjeta).copy(alpha = 0.86f), tinta = Color(texto).copy(alpha = 0.92f),
)

data class TemaVisual(val clave: String, val nombre: String, val paleta: Paleta)

val TEMAS = listOf(
    TemaVisual("nord", "Nord noche", PaletaOscura),
    TemaVisual("nieve", "Nord nieve", PaletaClara),
    TemaVisual("papel", "Papel", claro(0xFFF4EEE3, 0xFFFBF7F0, 0xFFEAE1D3, 0xFFDCCFBC, 0xFF3A3128, 0xFF85786A, 0xFF8C5E3C, 0xFF6E4527)),
    TemaVisual("cafe", "Café", oscuro(0xFF221C17, 0xFF2D261F, 0xFF3A3129, 0xFF4A3F35, 0xFFEFE4D6, 0xFFA8998A, 0xFFD4A373, 0xFF9C6B44)),
    TemaVisual("medianoche", "Medianoche", oscuro(0xFF000000, 0xFF111214, 0xFF1C1E22, 0xFF2A2D33, 0xFFE8EAED, 0xFF8A8F98, 0xFF8AB4F8, 0xFF5B7FC7)),
    TemaVisual("bosque", "Bosque", oscuro(0xFF1B2420, 0xFF24302A, 0xFF2E3C35, 0xFF3D4D44, 0xFFE3EDE6, 0xFF93A69A, 0xFF8FC1A0, 0xFF5E8F6E)),
    TemaVisual("oceano", "Océano", oscuro(0xFF0F1B26, 0xFF172634, 0xFF1F3243, 0xFF2B4257, 0xFFE2EEF7, 0xFF8BA3B8, 0xFF6EC1E4, 0xFF3B87B0)),
    TemaVisual("bombon", "Bombón", claro(0xFFFBEFF2, 0xFFFFF8FA, 0xFFF5E1E7, 0xFFEACAD4, 0xFF4A2B35, 0xFF96717D, 0xFFC0587A, 0xFF9C3D5C)),
    TemaVisual("lavanda", "Lavanda", claro(0xFFF1EEF8, 0xFFFAF8FD, 0xFFE6E0F2, 0xFFD6CDEA, 0xFF33294A, 0xFF7C7194, 0xFF7B5EB8, 0xFF5A4090)),
    TemaVisual("gomita", "Gomita", claro(0xFFEEF8F4, 0xFFF9FDFB, 0xFFDDF1E8, 0xFFC8E6D8, 0xFF203A31, 0xFF6B8C7F, 0xFF2FA37A, 0xFF1F7A5A)),
    TemaVisual("calabaza", "Calabaza", oscuro(0xFF1E1712, 0xFF2A2019, 0xFF372A20, 0xFF4A382A, 0xFFF4E6D8, 0xFFB09A86, 0xFFF0954A, 0xFFC0662A)),
    TemaVisual("calaverita", "Calaverita", oscuro(0xFF1A1420, 0xFF251C2D, 0xFF30253A, 0xFF41334D, 0xFFF3E9F6, 0xFFA898B3, 0xFFF26CA7, 0xFF9B59D0)),
)

fun temaDe(clave: String): TemaVisual = TEMAS.firstOrNull { it.clave == clave } ?: TEMAS.first()

// ---------------- Fuentes ----------------

private fun variable(regular: Int, italica: Int? = null): FontFamily = FontFamily(
    buildList {
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).forEach { w ->
            add(Font(regular, w, FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))))
            if (italica != null) add(Font(italica, w, FontStyle.Italic, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))))
        }
    },
)

private fun estatica(regular: Int, italica: Int?, negrita: Int?): FontFamily = FontFamily(
    buildList {
        add(Font(regular, FontWeight.Normal))
        if (italica != null) add(Font(italica, FontWeight.Normal, FontStyle.Italic))
        if (negrita != null) add(Font(negrita, FontWeight.Bold))
    },
)

data class FuenteEditor(val clave: String, val nombre: String, val familia: FontFamily, val recurso: Int?, val italica: Int? = null, val negrita: Int? = null)

/** Inter (variable) para la interfaz, Literata (variable) para el manuscrito. */
val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium, FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, FontWeight.SemiBold, FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.inter, FontWeight.Bold, FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

val Literata = FontFamily(
    Font(R.font.literata, FontWeight.Normal),
    Font(R.font.literata, FontWeight.SemiBold, FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.literata, FontWeight.Bold, FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.literata_italica, FontWeight.Normal, FontStyle.Italic),
)

val FUENTES = listOf(
    FuenteEditor("literata", "Literata", Literata, R.font.literata, R.font.literata_italica),
    FuenteEditor("lora", "Lora", variable(R.font.f_lora, R.font.f_lora_i), R.font.f_lora, R.font.f_lora_i),
    FuenteEditor("garamond", "EB Garamond", variable(R.font.f_ebgaramond, R.font.f_ebgaramond_i), R.font.f_ebgaramond, R.font.f_ebgaramond_i),
    FuenteEditor("crimson", "Crimson Pro", variable(R.font.f_crimson, R.font.f_crimson_i), R.font.f_crimson, R.font.f_crimson_i),
    FuenteEditor("sourceserif", "Source Serif", variable(R.font.f_sourceserif, R.font.f_sourceserif_i), R.font.f_sourceserif, R.font.f_sourceserif_i),
    FuenteEditor("spectral", "Spectral", estatica(R.font.f_spectral, R.font.f_spectral_i, R.font.f_spectral_b), R.font.f_spectral, R.font.f_spectral_i, R.font.f_spectral_b),
    FuenteEditor("plexserif", "IBM Plex Serif", estatica(R.font.f_plexserif, R.font.f_plexserif_i, R.font.f_plexserif_b), R.font.f_plexserif, R.font.f_plexserif_i, R.font.f_plexserif_b),
    FuenteEditor("alegreya", "Alegreya", variable(R.font.f_alegreya, R.font.f_alegreya_i), R.font.f_alegreya, R.font.f_alegreya_i),
    FuenteEditor("cormorant", "Cormorant", variable(R.font.f_cormorant, R.font.f_cormorant_i), R.font.f_cormorant, R.font.f_cormorant_i),
    FuenteEditor("playfair", "Playfair Display", variable(R.font.f_playfair, R.font.f_playfair_i), R.font.f_playfair, R.font.f_playfair_i),
    FuenteEditor("serif", "Serif del sistema", FontFamily.Serif, null),
    FuenteEditor("inter", "Inter", Inter, R.font.inter),
    FuenteEditor("nunito", "Nunito", variable(R.font.f_nunito, R.font.f_nunito_i), R.font.f_nunito, R.font.f_nunito_i),
    FuenteEditor("quicksand", "Quicksand", variable(R.font.f_quicksand), R.font.f_quicksand),
    FuenteEditor("lexend", "Lexend (lectura fácil)", variable(R.font.f_lexend), R.font.f_lexend),
    FuenteEditor("atkinson", "Atkinson Hyperlegible", estatica(R.font.f_atkinson, R.font.f_atkinson_i, R.font.f_atkinson_b), R.font.f_atkinson, R.font.f_atkinson_i, R.font.f_atkinson_b),
    FuenteEditor("sans", "Sans del sistema", FontFamily.SansSerif, null),
    FuenteEditor("courier", "Courier Prime", estatica(R.font.f_courier, R.font.f_courier_i, R.font.f_courier_b), R.font.f_courier, R.font.f_courier_i, R.font.f_courier_b),
    FuenteEditor("jetbrains", "JetBrains Mono", variable(R.font.f_jetbrains, R.font.f_jetbrains_i), R.font.f_jetbrains, R.font.f_jetbrains_i),
    FuenteEditor("maquina", "Máquina de escribir", estatica(R.font.f_specialelite, null, null), R.font.f_specialelite),
    FuenteEditor("caveat", "Caveat (a mano)", variable(R.font.f_caveat), R.font.f_caveat),
    FuenteEditor("mono", "Mono del sistema", FontFamily.Monospace, null),
)

fun fuenteDe(clave: String): FuenteEditor = FUENTES.firstOrNull { it.clave == clave } ?: FUENTES.first()

/** Fuente de la interfaz (se cambia en Ajustes › Apariencia). */
object FuenteUI {
    @Volatile var familia: FontFamily = Inter
}

object Tipo {
    private val ui get() = FuenteUI.familia
    // v0.2: títulos en serif (tendencia editorial / type-first); la interfaz sigue en Inter.
    val titulo get() = TextStyle(fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 29.sp, letterSpacing = (-0.012).em, lineHeight = 34.sp)
    val antetitulo get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.14.em)
    val subtitulo get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.01).em)
    val cuerpo get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp)
    val fuerte get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, lineHeight = 19.sp)
    val pequeno get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
    val diminuto get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
    val etiqueta get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.08.em)
    val prosa get() = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 27.sp)
}

@Composable
fun TemaCodice(tema: String, contenido: @Composable () -> Unit) {
    val p = temaDe(tema).paleta
    val esquema = if (p.claro) {
        lightColorScheme(primary = p.acento, onPrimary = p.sobreAcento, background = p.fondo, surface = p.tarjeta, onSurface = p.texto, surfaceContainer = p.tarjeta, surfaceContainerHigh = p.tarjeta)
    } else {
        darkColorScheme(primary = p.acento, onPrimary = p.sobreAcento, background = p.fondo, surface = p.tarjeta, onSurface = p.texto, surfaceContainer = p.tarjeta, surfaceContainerHigh = p.tarjeta)
    }
    CompositionLocalProvider(LocalPaleta provides p) {
        MaterialTheme(colorScheme = esquema, content = contenido)
    }
}

val LocalPaleta = staticCompositionLocalOf { PaletaOscura }

val nord: Paleta
    @Composable get() = LocalPaleta.current

/** Color propio de un personaje (o uno estable a partir de su nombre). */
fun colorDe(e: com.saerling.codice.datos.Entidad?, p: Paleta): Color {
    if (e == null) return p.tenue
    if (e.color != 0L) return Color(e.color.toInt())
    val tonos = listOf(p.acento, p.verde, p.morado, p.amarillo, p.naranja, p.rojo, p.acento3, Color(0xFF7FB6A4), Color(0xFFD99AB8), Color(0xFF9DA8E0))
    return tonos[Math.floorMod(e.id.hashCode(), tonos.size)]
}

val COLORES_PERSONAJE = listOf(
    0xFF88C0D0, 0xFF81A1C1, 0xFF5E81AC, 0xFFA3BE8C, 0xFF7FB6A4, 0xFFEBCB8B, 0xFFD08770, 0xFFBF616A,
    0xFFB48EAD, 0xFFD99AB8, 0xFF9DA8E0, 0xFFC9A27E, 0xFF8FBC8F, 0xFFE8A0A0, 0xFF6C8EBF, 0xFFE0B05A,
)
