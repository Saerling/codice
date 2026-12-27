package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.NotaMargen
import com.saerling.codice.util.Texto

/** Lo que [PanelNotas] tiene abierto: nada, todas o la nota a la que se llegó. */
internal const val TODAS_LAS_NOTAS = "*"

/** Las notas al margen, encima de la escena: se sigue viendo y escribiendo el texto debajo. */
@Composable
internal fun PanelNotas(
    notas: List<NotaMargen>, sitios: Map<String, IntRange>, abierta: String, arriba: Int,
    alCerrar: () -> Unit, alIr: (IntRange) -> Unit, alHecha: (NotaMargen) -> Unit, alEditar: (NotaMargen) -> Unit, alBorrar: (NotaMargen) -> Unit, alNueva: () -> Unit,
) {
    PanelSobre(abierta.isNotEmpty(), arriba, alCerrar) {
        val p = nord
        // Las del texto en su orden; las que perdieron su trozo, después; las hechas, al final.
        val orden = notas.filter { !it.borrada }.sortedWith(compareBy({ it.hecha }, { sitios[it.id]?.first ?: Int.MAX_VALUE }, { it.creada }))
        val desplaza = rememberScrollState()
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notas al margen", style = Tipo.subtitulo, color = p.texto, modifier = Modifier.weight(1f))
            Tecla(Iconos.mas, t("Nota nueva"), true, alNueva)
            Tecla(Iconos.cerrar, t("Cerrar"), true, alCerrar)
        }
        Column(Modifier.verticalScroll(desplaza).padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
            if (orden.isEmpty()) Text("Marca un trozo del texto y toca la nota de la barra. Las notas no salen al exportar.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(vertical = 10.dp))
            orden.forEach { n -> FilaNota(n, sitios[n.id], n.id == abierta, alIr, alHecha, alEditar, alBorrar) }
        }
    }
}

@Composable
private fun FilaNota(n: NotaMargen, sitio: IntRange?, elegida: Boolean, alIr: (IntRange) -> Unit, alHecha: (NotaMargen) -> Unit, alEditar: (NotaMargen) -> Unit, alBorrar: (NotaMargen) -> Unit) {
    val p = nord
    var porBorrar by remember(n.id) { mutableStateOf(false) }
    if (porBorrar) DialogoConfirmar(t("¿Borrar esta nota?"), t("También se borra en tus otros equipos, y no se puede recuperar."), t("Borrar"), { porBorrar = false }) { alBorrar(n) }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(18.dp)).background(if (elegida) p.acento.copy(alpha = 0.12f) else p.control)
            .clickable(enabled = sitio != null) { sitio?.let(alIr) }.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
    ) {
        if (n.cita.isNotEmpty()) TextoPropio("«${n.cita.replace('\n', ' ').let { if (it.length > 60) it.take(58) + "…" else it }}»", style = Tipo.pequeno.copy(fontStyle = FontStyle.Italic), color = p.tenue, maxLines = 1)
        TextoPropio(n.texto, style = Tipo.cuerpo, color = if (n.hecha) p.tenue else p.texto, modifier = Modifier.padding(end = 8.dp))
        if (sitio == null && n.cita.isNotEmpty()) Text("Ese trozo ya no está en la escena.", style = Tipo.diminuto, color = p.tenue)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(if (n.hecha) t("Reabrir") else t("Hecha"), if (n.hecha) TonoChip.NEUTRO else TonoChip.ACENTO, Iconos.ok) { alHecha(n) }
            Spacer(Modifier.weight(1f))
            Tecla(Iconos.pluma, t("Cambiar la nota"), true) { alEditar(n) }
            Tecla(Iconos.basura, t("Borrar la nota"), true) { porBorrar = true }
        }
    }
}

/** El punto junto a la línea que tiene una nota. */
@Composable
internal fun PuntoNota(y: Int, alPulsar: () -> Unit) {
    val p = nord
    val marca = t("Nota al margen")
    Box(
        Modifier.sinFoco().offset { IntOffset(0, y) }.offset(x = if (ES_PC) 34.dp else 14.dp).size(26.dp, 30.dp).clip(CircleShape).clickable(onClick = alPulsar).semantics { contentDescription = marca },
        contentAlignment = Alignment.Center,
    ) { Icon(Iconos.nota, null, tint = p.acento, modifier = Modifier.size(15.dp)) }
}

/** Controles mientras se lee en voz alta; ocupan el sitio de la barra de teclas. */
@Composable
internal fun BarraLectura(frase: Int, de: Int, sonando: Boolean, velocidad: Float, alAnterior: () -> Unit, alPausa: () -> Unit, alSiguiente: () -> Unit, alVelocidad: () -> Unit, alCerrar: () -> Unit) {
    val p = nord
    Row(
        Modifier.fillMaxWidth().sinFoco().columna(14.dp, if (ES_PC) 480.dp else 760.dp).padding(vertical = 8.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(p.vidrio).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tecla(Iconos.atras, t("Frase anterior"), frase > 0, alAnterior)
        Box(Modifier.toque(alPulsar = alPausa).size(40.dp).clip(CircleShape).background(p.lleno), contentAlignment = Alignment.Center) {
            Icon(if (sonando) Iconos.pausa else Iconos.reproducir, if (sonando) t("Pausa") else t("Seguir leyendo"), tint = p.sobreLleno, modifier = Modifier.size(18.dp))
        }
        Tecla(Iconos.derecha, t("Frase siguiente"), frase < de - 1, alSiguiente)
        Text("${frase + 1} / $de", style = Tipo.pequeno, color = p.texto2, traducir = false, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
        Chip("${if (velocidad % 1f == 0f) velocidad.toInt().toString() else velocidad.toString()}×", alPulsar = alVelocidad)
        Tecla(Iconos.cerrar, t("Dejar de leer"), true, alCerrar)
    }
}

/** Los sinónimos de la palabra tocada, un sentido detrás de otro. */
@Composable
internal fun FilaSinonimos(grupos: List<List<String>>, alCerrar: () -> Unit, alElegir: (String) -> Unit) {
    val p = nord
    val desplaza = rememberScrollState()
    LaunchedEffect(grupos) { desplaza.scrollTo(0) }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Tecla(Iconos.cerrar, t("Cerrar"), true, alCerrar)
        Row(Modifier.weight(1f).horizontalScroll(desplaza).padding(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            grupos.forEachIndexed { i, g ->
                if (i > 0) Box(Modifier.padding(horizontal = 4.dp).size(4.dp).clip(CircleShape).background(p.tenue))
                g.forEach { s -> Chip(s, traducir = false) { alElegir(s) } }
            }
        }
    }
}

/** El trozo para una nota: lo marcado, o la palabra donde está el cursor. */
internal fun trozoPara(texto: String, ini: Int, fin: Int): IntRange? {
    val a = minOf(ini, fin); val b = maxOf(ini, fin)
    if (b > a) {
        var x = a; var y = minOf(b, a + 400)
        while (x < y && texto[x].isWhitespace()) x++
        while (y > x && texto[y - 1].isWhitespace()) y--
        return if (x < y) x until y else null
    }
    return palabraEn(texto, a)
}

/** La palabra que toca el cursor. */
internal fun palabraEn(texto: String, cursor: Int): IntRange? {
    fun letra(i: Int) = i in texto.indices && (texto[i].isLetterOrDigit() || Character.getType(texto[i]) == Character.NON_SPACING_MARK.toInt())
    var a = cursor; while (letra(a - 1)) a--
    var b = cursor; while (letra(b)) b++
    return if (a < b) a until b else null
}
