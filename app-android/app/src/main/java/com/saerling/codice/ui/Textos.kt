package com.saerling.codice.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.saerling.codice.util.Idioma

/** Traduce un texto de la interfaz al idioma elegido (en español lo deja igual). */
fun t(s: String): String = Idioma.t(s)

/**
 * Todas las pantallas usan este Text en vez del de Material: traduce el texto antes de mostrarlo.
 * Lo que no está en la tabla (nombres, tus textos) se muestra tal cual.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = androidx.compose.material3.LocalTextStyle.current,
    traducir: Boolean = true,
) {
    androidx.compose.material3.Text(
        text = if (traducir) Idioma.t(text) else text,
        modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight,
        textAlign = textAlign, overflow = overflow, maxLines = maxLines, minLines = minLines,
        onTextLayout = onTextLayout, style = style,
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = androidx.compose.material3.LocalTextStyle.current,
) {
    androidx.compose.material3.Text(text = text, modifier = modifier, color = color, textAlign = textAlign, overflow = overflow, maxLines = maxLines, style = style)
}

/** Texto del usuario o del manuscrito: nunca se traduce. */
@Composable
fun TextoPropio(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Ellipsis, style: TextStyle = androidx.compose.material3.LocalTextStyle.current, textAlign: TextAlign? = null) =
    Text(text, modifier = modifier, color = color, maxLines = maxLines, overflow = overflow, style = style, textAlign = textAlign, traducir = false)
