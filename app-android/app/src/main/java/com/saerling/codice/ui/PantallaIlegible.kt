package com.saerling.codice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.ResumenProyecto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El proyecto está en el teléfono pero no se deja leer: se dice, y no se escribe nada encima. */
@Composable
internal fun PantallaIlegible() {
    val a = app()
    val p = nord
    val alcance = rememberCoroutineScope()
    val repo = remember { a.repo }
    val legibles by produceState<Pair<Int, Int>?>(null) { value = withContext(Dispatchers.IO) { repo.escenasLegibles() } }
    val otros by produceState(emptyList<ResumenProyecto>()) { value = withContext(Dispatchers.IO) { a.biblioteca.lista().filter { it.id != repo.base.name && !it.ilegible } } }
    var elegir by remember { mutableStateOf(false) }
    var nombre by remember { mutableStateOf(false) }
    val restaurar = rememberAbrirArchivo { uri ->
        alcance.launch(Dispatchers.IO) {
            try { a.contentResolver.openInputStream(uri)?.use { a.biblioteca.importarRespaldo(it) }; a.avisar(a.biblioteca.mensajeRestaurado()) }
            catch (e: Exception) { a.avisar("No se pudo restaurar: ${e.message}") }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().columna().padding(top = 40.dp, bottom = 32.dp)) {
        Text("No pude leer este proyecto", style = Tipo.titulo, color = p.texto)
        Spacer(Modifier.height(10.dp))
        Text("Sus archivos siguen en el teléfono y no toqué nada. Puede ser un archivo que quedó a medias o una clave de cifrado que el sistema no entregó.", style = Tipo.cuerpo, color = p.texto2)
        Spacer(Modifier.height(20.dp))
        Tarjeta(Modifier.fillMaxWidth()) {
            legibles?.let { (si, todas) ->
                Text(if (todas == 0) t("No encontré escenas guardadas.") else t("Puedo leer {} de {} escenas.").replaceFirst("{}", "$si").replaceFirst("{}", "$todas"), style = Tipo.fuerte, color = p.texto, traducir = false)
                if (si > 0) Text("Al rescatarlas quedan juntas en un capítulo, en el orden en que las tocaste. Las fichas del mundo no vuelven: están en el archivo dañado, que se guarda aparte.", style = Tipo.pequeno, color = p.tenue)
                Spacer(Modifier.height(12.dp))
                if (si > 0) Boton("Rescatar mis escenas", Modifier.fillMaxWidth(), principal = true, icono = Iconos.escudo) { nombre = true }
            }
            Spacer(Modifier.height(8.dp))
            Boton("Intentar leerlo otra vez", Modifier.fillMaxWidth(), icono = Iconos.sincronizar) {
                alcance.launch(Dispatchers.IO) { a.biblioteca.reabrir(); if (a.repo.ilegible) a.avisarYa("Sigue sin poderse leer.") }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton("Restaurar un respaldo .codice", Modifier.fillMaxWidth(), icono = Iconos.importar) { restaurar() }
            if (otros.isNotEmpty()) Boton("Abrir otro proyecto", Modifier.fillMaxWidth(), icono = Iconos.libro) { elegir = true }
            Boton("Empezar uno nuevo", Modifier.fillMaxWidth(), icono = Iconos.mas) { alcance.launch(Dispatchers.IO) { a.biblioteca.crear(t("Mi historia")) } }
        }
        Text("Este se queda en Proyectos; puedes volver a él cuando quieras.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 14.dp))
    }
    if (nombre) DialogoTexto(t("Título del proyecto"), "", { nombre = false }, marcador = t("Mi historia")) { titulo ->
        nombre = false
        alcance.launch(Dispatchers.IO) { repo.rescatar(titulo); a.biblioteca.reabrir() }
    }
    if (elegir) DialogoElegir(t("Abrir otro proyecto"), otros, { it.titulo }, { elegir = false }) { elegir = false; a.biblioteca.abrir(it.id) }
}

/** Una sola vez: el proyecto se abrió desde su copia anterior. */
@Composable
internal fun AvisoRecuperado() {
    val p = nord
    var visto by rememberSaveable { mutableStateOf(false) }
    if (visto) return
    AlertDialog(
        onDismissRequest = { visto = true }, containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text("Recuperé tu proyecto", style = Tipo.subtitulo, color = p.texto) },
        text = { Text("El archivo principal estaba dañado y usé la copia de la última vez que lo abriste. Tus textos están completos. Mira si falta algún cambio reciente en capítulos o fichas; si hay un capítulo «Escenas recuperadas», ahí quedó lo que no supe dónde iba.", style = Tipo.cuerpo, color = p.texto2) },
        confirmButton = { TextButton(onClick = { visto = true }) { Text("Entendido", color = p.acento) } },
    )
}
