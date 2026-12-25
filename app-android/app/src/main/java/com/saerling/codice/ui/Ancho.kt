package com.saerling.codice.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Los márgenes de una pantalla. En el teléfono son solo eso; en una ventana o tablet ancha el contenido se queda en una
 * columna cómoda al centro, para que filas y campos no se estiren de lado a lado. Va después de verticalScroll, así
 * la rueda del ratón sirve también sobre los márgenes.
 */
fun Modifier.columna(margen: Dp = 20.dp, maximo: Dp = 880.dp): Modifier = layout { medible, c ->
    val dos = margen.roundToPx() * 2
    val ancho = if (c.hasBoundedWidth) (c.maxWidth - dos).coerceIn(0, maximo.roundToPx()) else Constraints.Infinity
    val m = medible.measure(c.copy(minWidth = (c.minWidth - dos).coerceIn(0, ancho), maxWidth = ancho))
    val total = (if (c.minWidth == c.maxWidth) c.maxWidth else m.width + dos).coerceIn(c.minWidth, c.maxWidth)
    layout(total, m.height) { m.place((total - m.width) / 2, 0) }
}
