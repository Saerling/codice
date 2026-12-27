@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.saerling.codice.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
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
    /** La luz de detrás: la de leer y la de la portada, más encendida. */
    val luz: TonosLuz = TonosLuz(fondo, fondo, fondo),
    val luzViva: TonosLuz = luz,
    /** Lo que tapa del todo: menús, diálogos y paneles. */
    val solido: Color = tarjeta,
    /** Lo elegido y la acción principal: tinta llena con su letra al revés. */
    val lleno: Color = texto,
    val sobreLleno: Color = fondo,
    /** Los fondos más difíciles que puede tener detrás un texto; con ellos se mide el contraste. */
    val peores: List<Color> = listOf(fondo),
)

private fun contraste(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/** El mismo color, oscurecido o aclarado lo justo para que se lea (4,5 o más) sobre la luz y sobre las tarjetas. */
fun Paleta.legible(c: Color, minimo: Float = 4.55f): Color {
    // En los temas oscuros medios (Nord), pedirle 4,5 sobre su propio tono dejaba todos los colores blancos: en el PC basta 3,3 ahí.
    val sobreSuTono = if (ES_PC && !claro) 3.3f else minimo - 0.05f
    var k = 0f
    while (k < 1f) {
        val x = lerp(c, if (claro) Color.Black else Color.White, k)
        if (peores.all { contraste(x, it) >= minimo && contraste(x, x.copy(alpha = 0.15f).compositeOver(it)) >= sobreSuTono }) return x
        k += 0.04f
    }
    return if (claro) Color.Black else Color.White
}

/** La luz nunca llega al tono más claro entero: estos son sus extremos reales, con el grano sumado. */
private fun TonosLuz.extremos(): List<Color> {
    fun punto(u: Float, v: Float, g: Float) = Color(
        (a.red + u * (b.red - a.red) + v * (c.red - a.red) + g).coerceIn(0f, 1f),
        (a.green + u * (b.green - a.green) + v * (c.green - a.green) + g).coerceIn(0f, 1f),
        (a.blue + u * (b.blue - a.blue) + v * (c.blue - a.blue) + g).coerceIn(0f, 1f),
    )
    return listOf(punto(0f, 0f, -0.03f), punto(0f, 0f, 0.03f), punto(0.55f, 0f, 0.03f), punto(0.45f, 0.25f, 0.03f), punto(0.45f, 0.25f, -0.03f))
}

/** Cada tema tiñe la misma luz con su fondo y su acento, y ajusta sus letras para que se lean encima. */
fun Paleta.conLuz(): Paleta {
    val propia = luz.a != luz.b
    val l = if (propia) luz else TonosLuz(fondo, lerp(fondo, acento, if (claro) 0.20f else 0.16f), if (claro) lerp(fondo, Color.White, 0.85f) else lerp(fondo, acento, 0.5f))
    val viva = if (propia) luzViva else TonosLuz(if (claro) lerp(fondo, acento, 0.12f) else fondo, lerp(fondo, acento, 0.38f), if (claro) Color.White else lerp(fondo, acento, 0.8f))
    // En la pantalla grande las tarjetas casi negras se perdían en un fondo casi negro: un punto más claras.
    val perdida = ES_PC && !claro && contraste(tarjeta.copy(alpha = 1f), fondo) < 1.2f
    val solidoTarjeta = tarjeta.copy(alpha = 1f).let { if (perdida) lerp(it, texto, 0.05f) else it }
    // Todo sobre la luz: las tarjetas son papel mate que la deja pasar.
    val t = solidoTarjeta.copy(alpha = if (claro) 0.56f else if (perdida) 0.82f else 0.72f)
    val ctl = texto.copy(alpha = if (claro) 0.09f else 0.11f)
    val ext = l.extremos()
    val base = copy(peores = ext + ext.map { t.compositeOver(it) } + ext.map { ctl.compositeOver(t.compositeOver(it)) } + solidoTarjeta + ctl.compositeOver(solidoTarjeta))
    fun leer(c: Color) = base.legible(c)
    return base.copy(
        luz = l, luzViva = viva, tarjeta = t, control = ctl, solido = solidoTarjeta, vidrio = (if (claro) solidoTarjeta else lerp(solidoTarjeta, texto, 0.05f)).copy(alpha = 0.97f),
        linea = texto.copy(alpha = 0.10f), borde = texto.copy(alpha = 0.28f), texto2 = leer(texto2.compositeOver(solidoTarjeta)), tenue = leer(tenue), acento = leer(acento), acento2 = leer(acento2.compositeOver(solidoTarjeta)),
        rojo = leer(rojo), naranja = leer(naranja), amarillo = leer(amarillo), verde = leer(verde), morado = leer(morado),
        sobreAcento = if (claro) Color.White else fondo, lleno = texto, sobreLleno = if (claro) solidoTarjeta else fondo,
    )
}

/** Luz de vela sobre pergamino: la de Códice, de día y de noche. */
val VelaDia = Paleta(
    fondo = Color(0xFFE9C98E), tarjeta = Color(0xFFFFFAF0), control = Color(0x1420140A), linea = Color(0x1A20140A), borde = Color(0x4720140A),
    texto = Color(0xFF20140A), texto2 = Color(0xFF3B2813), tenue = Color(0xFF5A3D17), acento = Color(0xFF6E3B00), acento2 = Color(0xFF8A5A1C), acento3 = Color(0xFF5A3200),
    sobreAcento = Color.White, vidrio = Color(0xEDFFFAF0), tinta = Color(0xFF20140A),
    rojo = Color(0xFF9C2B22), naranja = Color(0xFF8A3A10), amarillo = Color(0xFF6F4A00), verde = Color(0xFF2C5A2D), morado = Color(0xFF65397A), claro = true,
    luz = TonosLuz(Color(0xFFE9C98E), Color(0xFFF4DFB4), Color(0xFFFFFCF4)), luzViva = TonosLuz(Color(0xFFDDA048), Color(0xFFF1C877), Color(0xFFFFF6DE)),
)

val VelaNoche = Paleta(
    fondo = Color(0xFF0B0704), tarjeta = Color(0xFF1E160E), control = Color(0x1CFFFFFF), linea = Color(0x1AF5EBDA), borde = Color(0x47F5EBDA),
    texto = Color(0xFFF5EBDA), texto2 = Color(0xFFE0D2BC), tenue = Color(0xFFC3B299), acento = Color(0xFFF0BD62), acento2 = Color(0xFFD9A34A), acento3 = Color(0xFFB07A2A),
    sobreAcento = Color(0xFF1A0F02), vidrio = Color(0xED1E160E), tinta = Color(0xFFEFE4D2),
    rojo = Color(0xFFF29A8C), naranja = Color(0xFFF0A878), amarillo = Color(0xFFECC76A), verde = Color(0xFFA9CF93), morado = Color(0xFFD3AEDE),
    luz = TonosLuz(Color(0xFF0B0704), Color(0xFF3A2409), Color(0xFF8E6224)), luzViva = TonosLuz(Color(0xFF0B0704), Color(0xFF70450F), Color(0xFFF0C070)),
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

/** «vela» sigue el modo claro u oscuro del celular; los demás son fijos. */
val TEMAS = listOf(
    TemaVisual("vela", "Luz de vela", VelaDia),
    TemaVisual("veladia", "Vela de día", VelaDia),
    TemaVisual("velanoche", "Vela de noche", VelaNoche),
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
            add(fuente(regular, w, FontStyle.Normal, ajustes = FontVariation.Settings(FontVariation.weight(w.weight))))
            if (italica != null) add(fuente(italica, w, FontStyle.Italic, ajustes = FontVariation.Settings(FontVariation.weight(w.weight))))
        }
    },
)

private fun estatica(regular: Int, italica: Int?, negrita: Int?): FontFamily = FontFamily(
    buildList {
        add(fuente(regular, FontWeight.Normal))
        if (italica != null) add(fuente(italica, FontWeight.Normal, FontStyle.Italic))
        if (negrita != null) add(fuente(negrita, FontWeight.Bold))
    },
)

data class FuenteEditor(val clave: String, val nombre: String, val familia: FontFamily, val recurso: Int?, val italica: Int? = null, val negrita: Int? = null)

/** Inter (variable) para la interfaz, Literata (variable) para el manuscrito. */
val Inter = FontFamily(
    fuente(R.font.inter, FontWeight.Normal),
    fuente(R.font.inter, FontWeight.Medium, FontStyle.Normal, ajustes = FontVariation.Settings(FontVariation.weight(500))),
    fuente(R.font.inter, FontWeight.SemiBold, FontStyle.Normal, ajustes = FontVariation.Settings(FontVariation.weight(600))),
    fuente(R.font.inter, FontWeight.Bold, FontStyle.Normal, ajustes = FontVariation.Settings(FontVariation.weight(700))),
)

val Literata = FontFamily(
    fuente(R.font.literata, FontWeight.Normal),
    fuente(R.font.literata, FontWeight.SemiBold, FontStyle.Normal, ajustes = FontVariation.Settings(FontVariation.weight(600))),
    fuente(R.font.literata, FontWeight.Bold, FontStyle.Normal, ajustes = FontVariation.Settings(FontVariation.weight(700))),
    fuente(R.font.literata_italica, FontWeight.Normal, FontStyle.Italic),
)

/** Geist para filas, botones y datos; Instrument Serif para la portada, los títulos y las frases. */
val Geist = FontFamily(listOf(400, 500, 600, 700).map { w -> fuente(R.font.geist, FontWeight(w), ajustes = FontVariation.Settings(FontVariation.weight(w))) })
val Serif = FontFamily(fuente(R.font.instrument_serif, FontWeight.Normal), fuente(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic))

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
    FuenteEditor("geist", "Geist", Geist, R.font.geist),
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
    /** Como estado: al cambiarla se repinta la letra y nada más; la pantalla sigue donde estaba. */
    var familia: FontFamily by mutableStateOf(Geist)
}

/** Letras de la filosofía: cifra de portada 96, título 36, sección y frases 24, fila 16, detalle 14. Cifras de ancho fijo. */
object Tipo {
    private val ui get() = FuenteUI.familia
    /** Con Geist, los títulos van en Instrument Serif; si escogiste otra letra (Lexend, Atkinson…), la app entera la usa, un poco más chica porque es más ancha. */
    private val propia get() = ui === Geist
    private val rotulo get() = if (propia) Serif else ui
    val portada get() = TextStyle(fontFamily = Serif, fontSize = 96.sp, letterSpacing = (-0.03).em, lineHeight = 100.sp)
    val titulo get() = TextStyle(fontFamily = rotulo, fontSize = if (propia) 36.sp else 30.sp, lineHeight = 40.sp)
    val subtitulo get() = TextStyle(fontFamily = rotulo, fontSize = if (propia) 24.sp else 20.sp, lineHeight = 28.sp)
    val etiqueta get() = TextStyle(fontFamily = rotulo, fontSize = if (propia) 24.sp else 20.sp, lineHeight = 28.sp)
    val pestana get() = TextStyle(fontFamily = rotulo, fontSize = if (propia) 18.sp else 16.sp)
    val cuerpo get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum")
    val fuerte get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum")
    val pequeno get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum")
    val diminuto get() = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum")
    val prosa get() = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 27.sp)
}

@Composable
fun TemaCodice(tema: String, contenido: @Composable () -> Unit) {
    val noche = isSystemInDarkTheme()
    val p = remember(tema, noche) { (if (tema == "vela" && noche) VelaNoche else temaDe(tema).paleta).conLuz() }
    val esquema = if (p.claro) {
        lightColorScheme(primary = p.acento, onPrimary = p.sobreAcento, background = p.solido, surface = p.solido, onSurface = p.texto, surfaceContainer = p.solido, surfaceContainerHigh = p.solido)
    } else {
        darkColorScheme(primary = p.acento, onPrimary = p.sobreAcento, background = p.solido, surface = p.solido, onSurface = p.texto, surfaceContainer = p.solido, surfaceContainerHigh = p.solido)
    }
    val seleccion = remember(p) { TextSelectionColors(p.acento, p.acento.copy(alpha = 0.28f)) }
    BarrasDelSistema(p.claro)
    // Lo que pinta Material por su cuenta (botones de los diálogos, campos) usa la misma letra.
    MaterialTheme(colorScheme = esquema, typography = Typography(bodyLarge = Tipo.cuerpo, bodyMedium = Tipo.cuerpo, labelLarge = Tipo.fuerte)) {
        CompositionLocalProvider(LocalPaleta provides p, LocalTextSelectionColors provides seleccion, content = contenido)
    }
}

val LocalPaleta = staticCompositionLocalOf { VelaNoche }

val nord: Paleta
    @Composable get() = LocalPaleta.current

/** Color propio de un personaje (o uno estable a partir de su nombre). */
fun colorDe(e: com.saerling.codice.datos.Entidad?, p: Paleta): Color {
    if (e == null) return p.tenue
    if (e.color != 0L) return p.legible(Color(e.color.toInt()))
    if (ES_PC) return p.legible(colorVivo(e)) // el mismo tono de su retrato
    val tonos = listOf(p.acento, p.verde, p.morado, p.amarillo, p.naranja, p.rojo, p.acento3, Color(0xFF7FB6A4), Color(0xFFD99AB8), Color(0xFF9DA8E0))
    return p.legible(tonos[Math.floorMod(e.id.hashCode(), tonos.size)])
}

/** El color del personaje para rellenar barras y siluetas: vivo en el PC, como su retrato. */
fun tonoDe(e: com.saerling.codice.datos.Entidad?, p: Paleta): Color = if (ES_PC && e != null) colorVivo(e) else colorDe(e, p)

val COLORES_PERSONAJE = listOf(
    0xFF88C0D0, 0xFF81A1C1, 0xFF5E81AC, 0xFFA3BE8C, 0xFF7FB6A4, 0xFFEBCB8B, 0xFFD08770, 0xFFBF616A,
    0xFFB48EAD, 0xFFD99AB8, 0xFF9DA8E0, 0xFFC9A27E, 0xFF8FBC8F, 0xFFE8A0A0, 0xFF6C8EBF, 0xFFE0B05A,
)
