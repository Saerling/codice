package com.saerling.codice.escritorio

import com.saerling.codice.ui.toque
import com.saerling.codice.ui.AvisoConBoton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saerling.codice.ui.Text
import com.saerling.codice.ui.Tipo
import com.saerling.codice.ui.nord
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Los avisos cortos que en Android salen como «toast»: aquí, una pastilla abajo de la ventana. */
object Avisos {
    data class Aviso(val texto: String, val id: Long)
    val actual = MutableStateFlow<Aviso?>(null)
    fun mostrar(texto: String) { actual.value = Aviso(texto, System.nanoTime()) }
}

@Composable
fun BoxScope.AvisoFlotante() {
    val p = nord
    val aviso by Avisos.actual.collectAsState()
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(aviso?.id) {
        val a = aviso ?: return@LaunchedEffect
        visible = true
        delay(2500L + a.texto.length * 45L)
        visible = false
    }
    AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp, start = 24.dp, end = 24.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        Box(Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(16.dp)).background(p.solido).border(1.dp, p.linea, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(aviso?.texto.orEmpty(), style = Tipo.cuerpo, color = p.texto)
        }
    }
}

/** El aviso que trae un botón («Deshacer»): dura más y se queda mientras el ratón esté encima. */
@Composable
fun BoxScope.AvisoConAccion() {
    val p = nord
    val aviso = AvisoConBoton.actual
    var ultimo by remember { mutableStateOf<AvisoConBoton.Uno?>(null) }
    if (aviso != null) ultimo = aviso
    val origen = remember { MutableInteractionSource() }
    val encima by origen.collectIsHoveredAsState()
    LaunchedEffect(aviso, encima) { if (aviso != null && !encima) { delay(6000); if (AvisoConBoton.actual === aviso) AvisoConBoton.actual = null } }
    AnimatedVisibility(aviso != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp, start = 24.dp, end = 24.dp), enter = fadeIn() + slideInVertically(spring(0.7f, 420f)) { it }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        val u = ultimo ?: return@AnimatedVisibility
        Row(Modifier.hoverable(origen).widthIn(max = 560.dp).clip(CircleShape).background(p.lleno).padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(u.texto, style = Tipo.cuerpo, color = p.sobreLleno, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Box(Modifier.toque { AvisoConBoton.actual = null; u.accion() }.height(36.dp).clip(CircleShape).background(p.sobreLleno.copy(alpha = 0.16f)).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(u.boton, style = Tipo.fuerte, color = p.sobreLleno, maxLines = 1)
            }
        }
    }
}
