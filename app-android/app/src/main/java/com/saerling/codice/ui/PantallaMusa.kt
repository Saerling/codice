package com.saerling.codice.ui

import androidx.compose.foundation.layout.fillMaxHeight
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.ia.Catalogo
import com.saerling.codice.ia.EstadoMotor
import com.saerling.codice.ia.MensajeChat
import kotlinx.coroutines.launch

@Composable
fun PantallaMusa(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val estado by a.motor.estado.collectAsState()
    val modelos by a.modelos.modelos.collectAsState()
    val tarea by a.musa.tarea.collectAsState()
    val chat by a.musa.chat.collectAsState()
    val parcial by a.musa.parcial.collectAsState()
    var pregunta by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(chat.size, parcial.length) { scroll.animateScrollTo(scroll.maxValue) }
    if (pr.ajustes.iaApagada) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Orbe(54.dp)
            Spacer(Modifier.height(14.dp))
            Text("La IA está apagada en este proyecto", style = Tipo.subtitulo, color = p.texto)
            Text("Nada lee tu texto. Si cambias de idea, la Musa corre en tu teléfono y nunca escribe por ti.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(vertical = 10.dp))
            Boton("Encender la Musa lectora", principal = true) { a.repo.ajustes { it.copy(iaApagada = false) } }
        }
        return
    }

    val pc = enPc()
    val sugerencias = remember(pr.entidades, pr.capitulos) { sugerenciasPara(pr) }
    val casilla = remember { FocusRequester() }
    val sinModelo = modelos.isEmpty() && estado !is EstadoMotor.Listo
    val esperar = tarea != null || estado is EstadoMotor.Cargando
    /** Se intentó preguntar sin modelo: la pregunta se queda en la casilla y se enseña cómo descargarlo. */
    var falta by remember { mutableStateOf(false) }
    fun preguntar() {
        val q = pregunta.trim()
        if (q.isEmpty() || esperar) return
        if (sinModelo) { falta = true; return }
        // La casilla se vacía cuando la pregunta entra a la conversación: si el modelo no carga, no se pierde.
        a.conMusa { if (pregunta.trim() == q) pregunta = ""; a.musa.preguntar(q); null }
    }
    Row(Modifier.fillMaxSize()) {
    if (pc) {
        val fase = when {
            tarea != null -> 2
            estado is EstadoMotor.Cargando -> 1
            chat.isNotEmpty() && !chat.last().deAutor -> 3
            else -> 0
        }
        val raton = remember { MutableInteractionSource() }
        val encima by raton.collectIsHoveredAsState()
        // Con el ratón encima saluda un momento y vuelve a quedarse quieta: girar sin parar gasta.
        var saluda by remember { mutableStateOf(false) }
        LaunchedEffect(encima) { saluda = encima; if (encima) { kotlinx.coroutines.delay(3000); saluda = false } }
        val pulso = rememberPulso(when { fase == 2 -> 1f; fase == 1 -> 0.6f; saluda -> 0.45f; else -> 0f })
        TarjetaLuz(Modifier.width(320.dp).fillMaxHeight().padding(start = 12.dp, top = 12.dp, bottom = 12.dp).hoverable(raton), pulso) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                OrbeDePuntos(pulso, 250.dp)
                Spacer(Modifier.height(10.dp))
                Text(listOf("Aquí estoy", "Cargando el modelo", "Leyendo y pensando", "Esto encontré")[fase], style = Tipo.subtitulo, color = CREMA)
            }
        }
    }
    Column(Modifier.weight(1f).fillMaxHeight().imePadding().padding(bottom = if (pc) 10.dp else 92.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).columna()) {
            Row(Modifier.padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Orbe(48.dp, pensando = tarea != null, despierto = estado is EstadoMotor.Listo)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Musa", style = Tipo.titulo.copy(fontSize = Tipo.titulo.fontSize * 0.9f), color = p.texto)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val (color, texto) = when (val e = estado) {
                            is EstadoMotor.Listo -> p.verde to "${e.archivo.removeSuffix(".litertlm")} · ${e.backend} · sin conexión"
                            EstadoMotor.Cargando -> p.amarillo to "Cargando el modelo…"
                            is EstadoMotor.Error -> p.rojo to "Error: ${e.mensaje}"
                            EstadoMotor.Apagado -> p.tenue to if (modelos.isEmpty()) "Sin modelo: descárgalo o impórtalo" else "Modelo apagado (se carga al usarlo)"
                        }
                        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(6.dp))
                        Text(texto, style = Tipo.diminuto, color = p.tenue, maxLines = 1)
                    }
                }
                BotonIcono(Iconos.chip, "Modelo") { nav.ir(Ruta.Modelo) }
            }
            Segmentado(listOf("Lector", "Taller"), if (pr.ajustes.modoTaller) 1 else 0) { i -> a.repo.ajustes { it.copy(modoTaller = i == 1) } }
            Text(
                if (pr.ajustes.modoTaller) "Modo Taller: propone ideas, nombres y alternativas, siempre marcadas como sugerencias."
                else "Modo Lector: analiza y responde con citas. No escribe tu prosa.",
                style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 7.dp, bottom = 12.dp),
            )
            FilaInterruptor("Consultar Wikipedia", "Para datos de ciencia, historia o geografía", Iconos.mundo, pr.ajustes.internet) { v -> a.repo.ajustes { it.copy(internet = v) } }

            if (sinModelo && (ES_PC || falta)) Tarjeta(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text("A la Musa le falta su modelo", style = Tipo.fuerte, color = p.texto)
                Text(if (falta) "Tu pregunta sigue abajo. Descarga el modelo una vez y envíala." else "Se descarga una sola vez y después funciona sin internet.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                Boton("Descargar el modelo", principal = true, icono = Iconos.nube) { nav.ir(Ruta.Modelo) }
            }
            if (chat.isEmpty()) {
                Etiqueta("Prueba a preguntar", Modifier.padding(top = 14.dp, bottom = 8.dp))
                sugerencias.forEach { s ->
                    Text(
                        s, style = Tipo.cuerpo, color = p.texto2,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
                            .clickable { pregunta = s; if (ES_PC) runCatching { casilla.requestFocus() } }.padding(12.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            chat.forEach { m -> Burbuja(m) }
            if (tarea != null) {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Orbe(14.dp, pensando = true)
                    Spacer(Modifier.width(8.dp))
                    Text(if (parcial.isNotBlank()) parcial.takeLast(140) else "$tarea…", style = Tipo.pequeno, color = p.tenue)
                }
            }
            if (chat.isNotEmpty()) Text("Nueva conversación", style = Tipo.pequeno, color = p.acento, modifier = Modifier.padding(vertical = 8.dp).clickable { a.musa.limpiarChat() })
        }
        Row(
            Modifier.fillMaxWidth().columna(16.dp).padding(vertical = 8.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
                .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Campo(pregunta, { pregunta = it }, "Pregúntale a tu mundo…", Modifier.weight(1f), unaLinea = false, foco = casilla, alEnter = if (ES_PC) ::preguntar else null, alEntrar = pc)
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (pregunta.isBlank() || esperar) p.control else p.lleno)
                    .sinFoco().clickable(enabled = pregunta.isNotBlank() && !esperar, onClick = ::preguntar),
                contentAlignment = Alignment.Center,
            ) { Icon(Iconos.enviar, "Enviar", tint = if (pregunta.isBlank() || esperar) p.tenue else p.sobreLleno, modifier = Modifier.size(18.dp)) }
        }
    }
    val citas = chat.lastOrNull { !it.deAutor }?.citas.orEmpty()
    if (pc && citas.isNotEmpty()) {
        Column(Modifier.width(260.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(14.dp)) {
            Etiqueta("De dónde salió", Modifier.padding(bottom = 8.dp))
            citas.forEach { c ->
                val escena = pr.escenaPorCodigo(c.substringBefore(' ').trim('[', ']'))
                Tarjeta(Modifier.fillMaxWidth().padding(bottom = 8.dp), alPulsar = escena?.let { e -> { nav.ir(Ruta.Editor(e.id)) } }) {
                    Text(c, style = Tipo.diminuto, color = p.acento, traducir = false)
                    if (escena != null) {
                        TextoPropio(escena.titulo, style = Tipo.fuerte, color = p.texto)
                        val inicio = remember(escena.id, pr.modificado) { a.repo.texto(escena.id).take(160) }
                        TextoPropio(inicio, style = Tipo.pequeno, color = p.tenue, maxLines = 4)
                    }
                }
            }
        }
    }
    }
}

/** Preguntas de ejemplo con lo que de verdad hay en esta novela. */
internal fun sugerenciasPara(pr: Proyecto): List<String> {
    val gente = pr.personajes().sortedByDescending { "protagonista" in it.rol.lowercase() }
    val cosa = pr.entidades.firstOrNull { !it.propuesta && it.tipo in setOf(TipoEntidad.SISTEMA, TipoEntidad.LUGAR, TipoEntidad.FACCION, TipoEntidad.OBJETO, TipoEntidad.TERMINO) }
    val quien = gente.firstOrNull()?.nombre
    val parte = pr.capitulosDe(pr.historia?.id.orEmpty()).map { it.parte.trim() }.filter { it.isNotEmpty() }.distinct().takeIf { it.size > 1 }?.first()
    return listOfNotNull(
        if (quien != null && cosa != null) "¿Qué sabe $quien de ${cosa.nombre} hasta ahora?" else if (quien != null) "¿Qué sé de $quien hasta ahora?" else null,
        gente.getOrNull(1)?.let { "¿Cómo ha cambiado la relación de $quien con ${it.nombre}?" },
        if (parte != null) "¿Qué hilos dejé abiertos en «$parte»?" else "¿Qué hilos he dejado abiertos?",
        "¿Hay algo que se contradiga?",
        "¿Es creíble viajar 300 km a caballo en dos días?",
        "¿A qué temperatura funde el hierro?",
    ).take(4)
}

@Composable
private fun Burbuja(m: MensajeChat) {
    val p = nord
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalAlignment = if (m.deAutor) Alignment.End else Alignment.Start) {
        Column(
            Modifier.widthIn(max = if (ES_PC) 560.dp else 300.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (m.deAutor) 16.dp else 6.dp, bottomEnd = if (m.deAutor) 6.dp else 16.dp))
                .background(if (m.deAutor) p.lleno else p.tarjeta)
                .padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            Text(m.texto, style = Tipo.cuerpo, color = if (m.deAutor) p.sobreLleno else p.texto2)
            if (m.citas.isNotEmpty() || m.soloEnFichas.isNotEmpty() || m.herramientas.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    m.citas.take(3).forEach { Chip(it, TonoChip.ACENTO, Iconos.libro) }
                }
                m.soloEnFichas.forEach { Text("Solo en tus fichas: $it", style = Tipo.diminuto, color = p.morado, modifier = Modifier.padding(top = 4.dp)) }
                m.herramientas.forEach { Text("Herramienta · $it", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 4.dp)) }
                m.fuentes.forEach { Text(it, style = Tipo.diminuto, color = p.acento, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
    }
}

@Composable
fun PantallaModelo(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val estado by a.motor.estado.collectAsState()
    val modelos by a.modelos.modelos.collectAsState()
    val progreso by a.modelos.progreso.collectAsState()
    val alcance = rememberCoroutineScope()
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) alcance.launch { a.modelos.importar(uri) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado("Modelo", volver = { nav.atras() }, textoVolver = "Musa")
        Text(
            "La Musa corre en este equipo, sin internet. Escoge un modelo o importa el tuyo; puedes tener varios y cambiar cuando quieras.",
            style = Tipo.cuerpo, color = p.texto2,
        )
        Spacer(Modifier.height(14.dp))

        progreso?.let { pg ->
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Text(pg.titulo, style = Tipo.fuerte, color = if (pg.error) p.rojo else p.texto)
                Spacer(Modifier.height(8.dp))
                if (!pg.terminado) Barra(pg.fraccion)
                Text(pg.detalle, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 6.dp))
                if (pg.terminado) Text("Cerrar", style = Tipo.pequeno, color = p.acento, modifier = Modifier.padding(top = 6.dp).clickable { a.modelos.cerrarProgreso() })
            }
        }

        Etiqueta("Modelos en este equipo", Modifier.padding(bottom = 6.dp))
        if (modelos.isEmpty()) Text("Todavía no hay ningún modelo.", style = Tipo.pequeno, color = p.tenue)
        modelos.forEach { f ->
            val cargado = (estado as? EstadoMotor.Listo)?.archivo == f.name
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 8.dp), relleno = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.chip, null, tint = if (cargado) p.verde else p.tenue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                        Text("%.2f GB".format(f.length() / 1_073_741_824.0) + if (cargado) " · cargado" else "", style = Tipo.diminuto, color = p.tenue)
                    }
                    if (!cargado) {
                        Boton("Usar", principal = true, pequeno = true) { alcance.launch { a.asegurarMotor(f) } }
                        Spacer(Modifier.width(6.dp))
                    }
                    Icon(Iconos.basura, "Borrar", tint = p.tenue, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(12.dp)).clickable {
                        if (cargado) a.motor.liberar()
                        a.modelos.borrar(f)
                    }.padding(6.dp))
                }
            }
        }
        if (estado is EstadoMotor.Cargando) Text("Cargando… puede tardar unos segundos.", style = Tipo.pequeno, color = p.amarillo)
        (estado as? EstadoMotor.Error)?.let { Text("Error: ${it.mensaje}", style = Tipo.pequeno, color = p.rojo) }

        Spacer(Modifier.height(16.dp))
        // El recomendado va primero: en el PC hay memoria y paciencia para el grande; en el celular, el liviano.
        (if (enPc()) listOf(Catalogo.E4B, Catalogo.E2B) else listOf(Catalogo.E2B, Catalogo.E4B)).forEachIndexed { i, m ->
            if (modelos.any { it.name == m.archivo }) return@forEachIndexed
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 8.dp), relleno = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${m.nombre} · ${m.peso}", style = Tipo.fuerte, color = p.texto, traducir = false)
                        Text(m.nota, style = Tipo.pequeno, color = p.tenue)
                    }
                    Spacer(Modifier.width(10.dp))
                    Boton("Descargar", principal = i == 0, pequeno = true, habilitado = progreso?.terminado != false) { a.modelos.descargar(m.url, m.archivo) }
                }
            }
        }
        Boton("Importar mi modelo (.litertlm)", Modifier.fillMaxWidth(), icono = Iconos.exportar) { importar.launch(arrayOf("*/*")) }
        Text("Usa Wi-Fi: el archivo es grande. Se guarda en la carpeta privada de la app.", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(top = 8.dp))

        Spacer(Modifier.height(18.dp))
        Etiqueta("Rendimiento", Modifier.padding(bottom = 4.dp))
        FilaInterruptor("Usar GPU", "Más rápido; si falla, pasa a CPU solo", Iconos.pulso, pr.ajustes.gpu) { v -> if (v) a.motor.olvidarCaidasGpu(); a.repo.ajustes { it.copy(gpu = v) } }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Contexto máximo", style = Tipo.cuerpo, color = p.texto)
                Text("Más contexto = más memoria", style = Tipo.pequeno, color = p.tenue)
            }
            listOf(4096, 8192, 16384).forEach { n ->
                Spacer(Modifier.width(6.dp))
                Chip("${n / 1024}k", elegido(pr.ajustes.maxTokens == n)) { a.repo.ajustes { it.copy(maxTokens = n) } }
            }
        }
        Text("Los cambios se aplican la próxima vez que se cargue el modelo.", style = Tipo.diminuto, color = p.tenue)
    }
}
