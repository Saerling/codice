package com.saerling.codice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Proyecto
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Un dato y su frase. */
data class Dicho(val dato: String, val frase: String)

/** Lo que la portada muestra en reposo: cómo va el día. */
private fun dichoDelDia(pr: Proyecto): Dicho {
    val hoy = pr.palabrasHoy()
    val meta = pr.ajustes.metaDiaria
    val racha = pr.racha()
    return when {
        hoy >= meta -> Dicho(miles(hoy), t("palabras hoy, y ya pasaste tu meta"))
        hoy > 0 -> Dicho(miles(hoy), t("palabras hoy, te faltan {}").replace("{}", miles(meta - hoy)))
        racha > 1 -> Dicho(t("{} días").replace("{}", "$racha"), t("escribiendo seguido"))
        else -> Dicho(miles(meta), t("palabras es tu meta de hoy"))
    }
}

/** Lo que el signo dice al despertar: la meta cumplida, lo que encontró la Musa o dónde ibas. */
private fun dichoNuevo(pr: Proyecto): Dicho? {
    val avisos = if (pr.ajustes.iaApagada) 0 else pr.avisosAbiertos.size
    val ultima = pr.escena(pr.ultimaEscenaId)
    return when {
        pr.palabrasHoy() >= pr.ajustes.metaDiaria -> Dicho(t("Lo lograste"), t("meta de hoy cumplida"))
        avisos > 0 -> Dicho("$avisos", if (avisos == 1) t("aviso te dejó la Musa") else t("avisos te dejó la Musa"))
        ultima != null -> Dicho(t(etiquetaEscena(pr.codigo(ultima.id))).substringBefore(" ·"), tituloHoja(pr, ultima.id))
        else -> null
    }
}

/**
 * La portada: el signo al 32 % del alto, el dato al 57 % y la frase al 65 %. Al tocar el signo, o si pasó algo,
 * el libro se cierra, abre los ojos, lo dice y vuelve a lo suyo.
 */
@Composable
fun PantallaPortada(pr: Proyecto, modifier: Modifier = Modifier) {
    val p = nord
    val signo = remember { EstadoSigno() }
    val hayAlgo = pr.palabrasHoy() >= pr.ajustes.metaDiaria || (!pr.ajustes.iaApagada && pr.avisosAbiertos.isNotEmpty())
    var toques by remember { mutableIntStateOf(if (hayAlgo) 1 else 0) }
    var diciendo by remember { mutableStateOf<Dicho?>(null) }
    LaunchedEffect(toques) {
        if (toques == 0) return@LaunchedEffect
        if (toques == 1 && hayAlgo) delay(900)
        val nuevo = dichoNuevo(pr)
        try {
            coroutineScope {
                launch { signo.despertar() }
                delay(260)
                diciendo = nuevo
                delay(2800)
            }
        } finally { diciendo = null }
        signo.dormir()
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val ancho = maxWidth
        val d = minOf(maxWidth * 0.48f, maxHeight * 0.3f)
        val alto = maxHeight
        val muestra = diciendo ?: dichoDelDia(pr)
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = maxHeight * 0.32f - d * 0.6f).size(d * 1.2f)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = t("Qué fue lo último")) { toques += 2 }
                .semantics { contentDescription = "Códice" },
        ) { Canvas(Modifier.fillMaxSize()) { signo(center, d.toPx() / 2, p.texto, signo.abierto.value, signo.ojos.value) } }
        Box(Modifier.fillMaxWidth().offset(y = maxHeight * 0.57f - 60.dp).height(120.dp), contentAlignment = Alignment.Center) {
            Text(muestra.dato, style = cabe(muestra.dato, Tipo.portada, ancho - 40.dp, alto * 0.16f), color = p.texto, maxLines = 1, traducir = false)
        }
        Text(
            muestra.frase, style = Tipo.subtitulo, color = p.texto, textAlign = TextAlign.Center, maxLines = 2, traducir = false,
            modifier = Modifier.fillMaxWidth().offset(y = if (alto < 700.dp) alto * 0.65f else alto * 0.65f - 14.dp).padding(horizontal = 32.dp),
        )
    }
}

/** La letra más grande que cabe en [ancho] y [alto], sin pasar de la de [estilo]. */
@Composable
private fun cabe(texto: String, estilo: TextStyle, ancho: Dp, alto: Dp): TextStyle {
    val medidor = rememberTextMeasurer(4)
    val px = with(LocalDensity.current) { ancho.toPx() }
    val py = with(LocalDensity.current) { alto.toPx() }
    return remember(texto, px, py) {
        val m = medidor.measure(texto, estilo, maxLines = 1, softWrap = false).size
        val k = minOf(px / m.width.coerceAtLeast(1), py / m.height.coerceAtLeast(1))
        if (k >= 1f) estilo else estilo.copy(fontSize = estilo.fontSize * (k * 0.98f))
    }
}
