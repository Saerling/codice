package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun PantallaLineaTiempo(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var nuevo by remember { mutableStateOf(false) }
    var titulo by remember { mutableStateOf("") }
    var momento by remember { mutableStateOf("") }
    val eventos = pr.eventos.sortedBy { it.orden }
    val ultima = pr.escenasOrdenadas().lastOrNull { it.third.analizada > 0 }?.third?.id

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp)) {
        Encabezado("Línea de tiempo", volver = { nav.atras() }, textoVolver = "Mundo") {
            BotonIcono(Iconos.mas, "Nuevo evento") { nuevo = !nuevo }
        }
        if (nuevo) {
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Campo(titulo, { titulo = it }, "¿Qué pasa?", Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Campo(momento, { momento = it }, "¿Cuándo? (Año 6, esa noche…)", Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Boton("Añadir", principal = true, pequeno = true) {
                    if (titulo.isNotBlank()) {
                        a.repo.nuevoEvento(titulo.trim(), momento.trim())
                        titulo = ""; momento = ""; nuevo = false
                    }
                }
            }
        }
        if (eventos.isEmpty()) Vacio("Sin eventos. La Musa los saca del texto al revisar escenas, o añádelos tú.")
        eventos.forEachIndexed { i, ev ->
            val actual = ev.escenaId.isNotBlank() && ev.escenaId == ultima
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Text(ev.momento, style = Tipo.diminuto, color = p.tenue, textAlign = TextAlign.End, modifier = Modifier.width(62.dp).padding(top = 12.dp, end = 8.dp), maxLines = 2)
                Box(Modifier.width(20.dp).fillMaxHeight()) {
                    Box(Modifier.align(Alignment.TopCenter).width(2.dp).fillMaxHeight().background(if (i == eventos.lastIndex) p.fondo else p.control))
                    Box(
                        Modifier.align(Alignment.TopCenter).padding(top = 13.dp).size(11.dp).clip(CircleShape)
                            .background(if (actual) p.acento else p.fondo).border(2.dp, p.acento, CircleShape),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Tarjeta(Modifier.weight(1f).padding(bottom = 10.dp), alPulsar = { if (ev.escenaId.isNotBlank()) nav.ir(Ruta.Editor(ev.escenaId)) }) {
                    Text(ev.titulo, style = Tipo.fuerte, color = p.texto)
                    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (ev.deMusa) {
                            Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(if (ev.escenaId.isNotBlank()) pr.codigo(ev.escenaId) else "sin escena", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
                        Icon(Iconos.arriba, "Subir", tint = p.tenue, modifier = Modifier.size(26.dp).clip(CircleShape).clickable { a.repo.moverEvento(ev.id, -1) }.padding(5.dp))
                        Icon(Iconos.abajo, "Bajar", tint = p.tenue, modifier = Modifier.size(26.dp).clip(CircleShape).clickable { a.repo.moverEvento(ev.id, 1) }.padding(5.dp))
                        Icon(Iconos.basura, "Eliminar", tint = p.tenue, modifier = Modifier.size(26.dp).clip(CircleShape).clickable { a.repo.eliminarEvento(ev.id) }.padding(5.dp))
                    }
                }
            }
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(6.dp))
            Text("Eventos con chispa: sacados del texto por la Musa. Corrige el orden con las flechas.", style = Tipo.diminuto, color = p.tenue)
        }
    }
}
