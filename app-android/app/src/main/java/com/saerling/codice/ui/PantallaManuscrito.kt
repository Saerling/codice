package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Capitulo
import com.saerling.codice.datos.Escena
import com.saerling.codice.datos.EstadoEscena
import com.saerling.codice.datos.Proyecto

@Composable
fun PantallaManuscrito(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var vista by remember { mutableStateOf(0) }
    var abierto by remember { mutableStateOf(pr.capituloDe(pr.ultimaEscenaId)?.id ?: "") }
    var renombrar by remember { mutableStateOf<Pair<String, String>?>(null) } // (id, "cap"|"esc")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp)) {
        Encabezado("Manuscrito") {
            BotonIcono(Iconos.exportar, "Exportar") {
                val f = java.io.File(a.getExternalFilesDir(null), "${pr.titulo.ifBlank { "manuscrito" }}.md")
                f.writeText(a.repo.exportarMarkdown())
                android.widget.Toast.makeText(a, "Exportado a ${f.absolutePath}", android.widget.Toast.LENGTH_LONG).show()
            }
            BotonIcono(Iconos.mas, "Nuevo capítulo") { abierto = a.repo.nuevoCapitulo() }
        }
        Segmentado(listOf("Lista", "Tablero"), vista) { vista = it }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            val nEsc = pr.capitulos.sumOf { it.escenas.size }
            Text("${pr.capitulos.size} capítulos · $nEsc escenas", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
            Text("${miles(pr.palabrasTotales)} palabras", style = Tipo.diminuto, color = p.tenue)
        }

        if (vista == 1) {
            Tablero(pr) { nav.ir(Ruta.Editor(it)) }
        } else {
            var parte = ""
            pr.capitulos.forEachIndexed { i, c ->
                if (c.parte.isNotBlank() && c.parte != parte) {
                    parte = c.parte
                    Etiqueta(parte, Modifier.padding(top = 16.dp, bottom = 6.dp))
                }
                FilaCapitulo(i + 1, c, c.id == abierto, alPulsar = { abierto = if (abierto == c.id) "" else c.id }, alRenombrar = { renombrar = c.id to "cap" })
                if (c.id == abierto) {
                    Column(Modifier.padding(start = 18.dp, bottom = 6.dp)) {
                        c.escenas.forEach { e ->
                            FilaEscena(pr, e, alAbrir = { nav.ir(Ruta.Editor(e.id)) }, alRenombrar = { renombrar = e.id to "esc" })
                        }
                        Row(
                            Modifier.clip(RoundedCornerShape(10.dp)).clickable { nav.ir(Ruta.Editor(a.repo.nuevaEscena(c.id))) }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Iconos.mas, null, tint = p.acento, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Escena", style = Tipo.pequeno, color = p.acento)
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text("Las sinopsis con chispa las escribió la Musa a partir de tu texto", style = Tipo.diminuto, color = p.tenue)
            }
        }
    }

    renombrar?.let { (id, tipo) ->
        val actual = if (tipo == "cap") pr.capitulos.firstOrNull { it.id == id }?.titulo.orEmpty() else pr.escena(id)?.titulo.orEmpty()
        DialogoTexto(if (tipo == "cap") "Título del capítulo" else "Título de la escena", actual, alCerrar = { renombrar = null }) { nuevo ->
            if (tipo == "cap") a.repo.renombrarCapitulo(id, nuevo) else a.repo.editarEscena(id) { it.copy(titulo = nuevo) }
            renombrar = null
        }
    }
}

@Composable
private fun FilaCapitulo(n: Int, c: Capitulo, abierto: Boolean, alPulsar: () -> Unit, alRenombrar: () -> Unit) {
    val p = nord
    val estado = when {
        c.escenas.isEmpty() -> EstadoEscena.IDEA
        else -> c.escenas.minOf { it.estado }
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$n", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.width(22.dp))
        Text(c.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f))
        Icon(Iconos.pluma, "Renombrar", tint = p.tenue, modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = alRenombrar).padding(7.dp))
        val pal = c.escenas.sumOf { it.palabras }
        Text(if (pal > 0) miles(pal) else "—", style = Tipo.diminuto, color = p.tenue)
        Spacer(Modifier.width(8.dp))
        ChipEstado(estado)
        Spacer(Modifier.width(4.dp))
        Icon(if (abierto) Iconos.arriba else Iconos.abajo, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.linea))
}

@Composable
private fun FilaEscena(pr: Proyecto, e: Escena, alAbrir: () -> Unit, alRenombrar: () -> Unit) {
    val a = app()
    val p = nord
    var menu by remember { mutableStateOf(false) }
    val avisos = pr.avisosAbiertos.count { it.escenaId == e.id && it.tipo != com.saerling.codice.datos.TipoAviso.LECTOR }
    val activa = e.id == pr.ultimaEscenaId
    Column(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(12.dp))
            .then(if (activa) Modifier.background(p.tarjeta).border(1.dp, p.acento.copy(alpha = 0.35f), RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = alAbrir).padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (e.estado == EstadoEscena.IDEA) p.borde else p.acento))
            Spacer(Modifier.width(7.dp))
            Text(e.titulo, style = Tipo.fuerte.copy(fontSize = Tipo.pequeno.fontSize), color = p.texto, modifier = Modifier.weight(1f))
            if (avisos > 0) { Chip("$avisos", TonoChip.ROJO); Spacer(Modifier.width(6.dp)) }
            Text(if (e.palabras > 0) miles(e.palabras) else "", style = Tipo.diminuto, color = p.tenue)
            Spacer(Modifier.width(6.dp))
            ChipEstado(e.estado) { a.repo.editarEscena(e.id) { it.copy(estado = it.estado.siguiente()) } }
            Box {
                Icon(Iconos.puntos, "Opciones", tint = p.tenue, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { menu = true }.padding(5.dp))
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Subir") }, onClick = { a.repo.moverEscena(e.id, -1); menu = false })
                    DropdownMenuItem(text = { Text("Bajar") }, onClick = { a.repo.moverEscena(e.id, 1); menu = false })
                    DropdownMenuItem(text = { Text("Renombrar") }, onClick = { alRenombrar(); menu = false })
                    DropdownMenuItem(text = { Text("Revisar con la Musa") }, onClick = {
                        menu = false
                        a.conMusa { a.musa.revisarEscena(e.id).let { r -> "Listo: ${r.nuevas} cosas nuevas, ${r.hechos} hechos, ${r.avisos} avisos." } }
                    })
                    DropdownMenuItem(text = { Text("Eliminar", color = p.rojo) }, onClick = { a.repo.eliminarEscena(e.id); menu = false })
                }
            }
        }
        if (e.sinopsis.isNotBlank()) {
            Row(Modifier.padding(top = 3.dp, start = 14.dp)) {
                if (e.sinopsisMusa) {
                    Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(12.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(e.sinopsis, style = Tipo.pequeno, color = p.tenue)
            }
        }
    }
}

@Composable
private fun Tablero(pr: Proyecto, abrir: (String) -> Unit) {
    val p = nord
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pr.escenasOrdenadas().chunked(2).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { (cod, _, e) ->
                    Tarjeta(Modifier.weight(1f).height(150.dp), alPulsar = { abrir(e.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(cod, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
                            ChipEstado(e.estado)
                        }
                        Text(e.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.padding(vertical = 5.dp), maxLines = 1)
                        Text(e.sinopsis.ifBlank { "Sin sinopsis todavía." }, style = Tipo.pequeno, color = p.tenue, maxLines = 4)
                    }
                }
                if (fila.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ChipEstado(e: EstadoEscena, alPulsar: (() -> Unit)? = null) {
    val tono = when (e) {
        EstadoEscena.IDEA -> TonoChip.MORADO
        EstadoEscena.BORRADOR -> TonoChip.ACENTO
        EstadoEscena.REVISION -> TonoChip.AMARILLO
        EstadoEscena.FINAL -> TonoChip.VERDE
    }
    Chip(e.etiqueta, tono, alPulsar = alPulsar)
}

@Composable
fun Segmentado(opciones: List<String>, elegido: Int, alElegir: (Int) -> Unit) {
    val p = nord
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(p.tarjeta)
            .border(1.dp, p.linea, RoundedCornerShape(11.dp)).padding(3.dp),
    ) {
        opciones.forEachIndexed { i, o ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    .background(if (i == elegido) p.control else p.tarjeta)
                    .clickable { alElegir(i) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text(o, style = Tipo.pequeno, color = if (i == elegido) p.texto else p.tenue) }
        }
    }
}

@Composable
fun DialogoTexto(titulo: String, inicial: String, alCerrar: () -> Unit, alGuardar: (String) -> Unit) {
    val p = nord
    var t by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.tarjeta,
        title = { Text(titulo, style = Tipo.subtitulo, color = p.texto) },
        text = { Campo(t, { t = it }, "Escribe aquí", Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (t.isNotBlank()) alGuardar(t.trim()) }) { Text("Guardar", color = p.acento) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar", color = p.tenue) } },
    )
}
