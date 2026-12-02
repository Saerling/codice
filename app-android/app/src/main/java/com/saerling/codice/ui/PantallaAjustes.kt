package com.saerling.codice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saerling.codice.estilo.AnalizadorEstilo

@Composable
fun PantallaAjustes(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var titulo by remember { mutableStateOf(pr.titulo) }
    var genero by remember { mutableStateOf(pr.genero) }
    var resumen by remember { mutableStateOf(pr.resumen) }
    var muletillas by remember { mutableStateOf(pr.ajustes.muletillas.joinToString(", ")) }
    var confirmarBorrado by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado("Ajustes", volver = { nav.atras() }, textoVolver = "Escritorio")

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("Proyecto", Modifier.padding(bottom = 8.dp))
            Campo(titulo, { titulo = it }, "Título", Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Campo(genero, { genero = it }, "Género", Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Campo(resumen, { resumen = it }, "Resumen (la Musa lo usa como contexto)", Modifier.fillMaxWidth(), unaLinea = false)
            Spacer(Modifier.height(10.dp))
            Boton("Guardar", principal = true, pequeno = true) { a.repo.datosProyecto(titulo.trim(), genero.trim(), resumen.trim()) }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("Apariencia", Modifier.padding(bottom = 4.dp))
            FilaInterruptor("Tema claro (Nord Snow Storm)", null, Iconos.ojo, pr.ajustes.temaClaro) { v -> a.repo.ajustes { it.copy(temaClaro = v) } }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("Muletillas que marca el editor", Modifier.padding(bottom = 8.dp))
            Campo(muletillas, { muletillas = it }, "Separadas por comas", Modifier.fillMaxWidth(), unaLinea = false)
            Spacer(Modifier.height(10.dp))
            Boton("Guardar lista", pequeno = true) {
                a.repo.ajustes { it.copy(muletillas = muletillas.split(',').map { m -> m.trim() }.filter { m -> m.isNotBlank() }) }
            }
            Spacer(Modifier.height(6.dp))
            Boton("Restablecer", pequeno = true) {
                muletillas = AnalizadorEstilo.MULETILLAS_POR_DEFECTO.joinToString(", ")
                a.repo.ajustes { it.copy(muletillas = AnalizadorEstilo.MULETILLAS_POR_DEFECTO) }
            }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("La Musa", Modifier.padding(bottom = 4.dp))
            FilaInterruptor("Consultar Wikipedia", "Datos del mundo real cuando hace falta", Iconos.mundo, pr.ajustes.internet) { v -> a.repo.ajustes { it.copy(internet = v) } }
            FilaInterruptor("Modo Taller", "Permite ideas y alternativas generadas (marcadas)", Iconos.chispa, pr.ajustes.modoTaller) { v -> a.repo.ajustes { it.copy(modoTaller = v) } }
            Spacer(Modifier.height(6.dp))
            Boton("Revisar ahora las escenas pendientes", Modifier.fillMaxWidth(), icono = Iconos.chispa) {
                a.conMusa { "Revisadas ${a.musa.revisarPendientes(limite = 20)} escenas." }
            }
            Spacer(Modifier.height(6.dp))
            Boton("Modelo y rendimiento", Modifier.fillMaxWidth(), icono = Iconos.chip) { nav.ir(Ruta.Modelo) }
        }

        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("Datos", Modifier.padding(bottom = 6.dp))
            Text("Tu proyecto se guarda en el teléfono como archivos (proyecto.json y una escena por archivo .md). Nada sale del teléfono, salvo las consultas a Wikipedia si las activas.", style = Tipo.pequeno, color = p.tenue)
            Spacer(Modifier.height(10.dp))
            Boton(if (pr.ejemplo) "Empezar mi propio proyecto" else "Borrar todo y empezar de cero", Modifier.fillMaxWidth()) { confirmarBorrado = true }
        }

        Text(
            "Códice 0.1 · Inter y Literata (SIL OFL 1.1) · Gemma 4 (Apache 2.0) · Wikipedia (CC BY-SA)",
            style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 6.dp),
        )
    }

    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            containerColor = p.tarjeta,
            title = { Text(if (pr.ejemplo) "¿Borrar el ejemplo?" else "¿Borrar todo?", style = Tipo.subtitulo, color = p.texto) },
            text = { Text("Se borran las escenas, el mundo y los avisos de este proyecto. Los ajustes se conservan.", style = Tipo.cuerpo, color = p.texto2) },
            confirmButton = {
                TextButton(onClick = {
                    a.repo.empezarDeCero(if (pr.ejemplo) "Mi novela" else titulo.ifBlank { "Mi novela" })
                    confirmarBorrado = false
                    nav.raiz(Ruta.Escritorio)
                }) { Text("Borrar", color = p.rojo) }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text("Cancelar", color = p.tenue) } },
        )
    }
}
