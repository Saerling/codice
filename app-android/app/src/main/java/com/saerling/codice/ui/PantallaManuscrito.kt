package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Capitulo
import com.saerling.codice.datos.Escena
import com.saerling.codice.datos.EstadoEscena
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.TipoAviso
import kotlinx.coroutines.launch

@Composable
fun PantallaManuscrito(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val alcance = rememberCoroutineScope()
    var vista by remember { mutableStateOf(0) }
    var abierto by remember { mutableStateOf(pr.capituloDe(pr.ultimaEscenaId)?.id ?: "") }
    var renombrar by remember { mutableStateOf<Pair<String, String>?>(null) } // (id, "cap"|"esc"|"parte"|"historia")
    var nuevaHistoria by remember { mutableStateOf(false) }
    var moverEscena by remember { mutableStateOf<String?>(null) }
    var elegirPov by remember { mutableStateOf<String?>(null) }
    var borrarCap by remember { mutableStateOf<Capitulo?>(null) }
    var importando by remember { mutableStateOf<String?>(null) }
    val historia = pr.historia
    val hid = historia?.id.orEmpty()
    val capitulos = pr.capitulosDe(hid)
    val importar = rememberAbrirArchivos { uris ->
        importando = t("Importando…")
        alcance.launch {
            val r = Acciones.importar(a, uris, hid) { importando = it }
            importando = null
            a.avisar(r)
        }
    }

    // En el PC un capítulo nuevo se abre ya en su hoja.
    fun nuevoCapitulo() {
        val cid = a.repo.nuevoCapitulo(historiaId = hid)
        abierto = cid
        if (ES_PC) nav.ir(Ruta.Editor(a.repo.hojaDeCapitulo(cid)))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado("Manuscrito") {
            BotonIcono(Iconos.buscar, t("Buscar en el libro")) { nav.ir(Ruta.Buscar()) }
            BotonIcono(Iconos.tarjetas, t("Leer")) { nav.ir(Ruta.Lectura(hid)) }
            BotonIcono(Iconos.exportar, t("Exportar")) { nav.ir(Ruta.Exportar(hid)) }
            MenuPuntos(
                listOf(
                    t("Importar capítulos (Word, AO3, Markdown, texto)") to { importar() },
                    t("Subir archivos (fichas, contexto, fotos)") to { Subida.abrir(a) },
                    t("Nuevo capítulo") to { nuevoCapitulo() },
                    (t("Papelera") + if (pr.papelera.isNotEmpty()) " (${pr.papelera.size})" else "") to { nav.ir(Ruta.Papelera) },
                    t("Proyectos e historias") to { nav.ir(Ruta.Biblioteca) },
                ),
            )
        }

        // Historias del proyecto: la canónica y los AU, todas con el mismo mundo.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pr.historias.forEach { h ->
                Chip((if (h.au) "AU · " else "") + h.titulo, elegido(h.id == hid), if (h.au) Iconos.hilo else Iconos.libro) { a.repo.elegirHistoria(h.id) }
            }
            Chip(t("Historia o AU"), TonoChip.NEUTRO, Iconos.mas) { nuevaHistoria = true }
        }
        importando?.let {
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Orbe(14.dp, pensando = true); Spacer(Modifier.width(8.dp)); Text(it, style = Tipo.pequeno, color = p.tenue, traducir = false)
            }
        }
        Segmentado(listOf(t("Lista"), t("Tablero"), t("Escaleta")), vista) { vista = it }
        Spacer(Modifier.height(10.dp))

        if (capitulos.isEmpty()) {
            Vacio("Esta historia no tiene capítulos. Crea uno o importa tus archivos.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton("Nuevo capítulo", principal = true, icono = Iconos.mas) { nuevoCapitulo() }
                Boton("Importar", icono = Iconos.importar) { importar() }
            }
        }

        when (vista) {
            0 -> { ListaReordenable(capitulos, { it.id }, { d, h -> a.repo.reordenarCapitulos(capitulos.movido(d, h).map { it.id }) }) { c, asa, _ ->
                val i = capitulos.indexOf(c)
                if (c.parte.isNotBlank() && (i == 0 || capitulos[i - 1].parte != c.parte)) {
                    Etiqueta(c.parte, Modifier.padding(top = 14.dp, bottom = 4.dp), color = p.acento)
                }
                FilaCapitulo(
                    pr, i + 1, c, abierto == c.id, asa,
                    alPulsar = {
                        // En el PC el capítulo es una sola hoja: un clic y se escribe.
                        if (ES_PC && c.escenas.size < 2) nav.ir(Ruta.Editor(a.repo.hojaDeCapitulo(c.id)))
                        else abierto = if (abierto == c.id) "" else c.id
                    },
                    opciones = listOf(
                        t("Renombrar") to { renombrar = c.id to "cap" },
                        t("Parte (I, II…)") to { renombrar = c.id to "parte" },
                        *(if (ES_PC) emptyArray() else arrayOf(t("Nueva escena") to { a.repo.nuevaEscena(c.id); abierto = c.id })),
                        t("Leer desde aquí") to { c.escenas.firstOrNull()?.let { nav.ir(Ruta.Lectura(hid, it.id)) } },
                        t("Copiar para AO3") to { Acciones.copiarParaAo3(a, pr, c.id) },
                        ("!" + t("Eliminar capítulo")) to { borrarCap = c },
                    ),
                )
                if (ES_PC && a.repo.sePuedeDesunir(c.id)) Boton("Separar otra vez", pequeno = true, icono = Iconos.deshacer) { EditorAbierto.guardarTodo(); if (a.repo.desunirCapitulo(c.id)) abierto = c.id }
                if (ES_PC && c.escenas.size > 1) Column(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                    Boton("Unir en un solo texto", pequeno = true, principal = true) { EditorAbierto.guardarTodo(); a.repo.unirCapitulo(c.id)?.let { abierto = ""; nav.ir(Ruta.Editor(it)) } }
                    Spacer(Modifier.height(4.dp))
                    Text("Está en ${c.escenas.size} partes. Las sueltas quedan 30 días en la papelera.", style = Tipo.diminuto, color = p.tenue)
                }
                if (abierto == c.id && !(ES_PC && c.escenas.size < 2)) {
                    ListaReordenable(c.escenas, { it.id }, { d, h -> a.repo.moverEscenaA(c.escenas[d].id, c.id, h) }, Modifier.padding(start = 10.dp, bottom = 6.dp)) { e, asaE, _ ->
                        FilaEscena(pr, e, asaE, alAbrir = { nav.ir(Ruta.Editor(e.id)) }, opciones = buildList {
                            add(t("Renombrar") to { renombrar = e.id to "esc" })
                            add(t("Punto de vista") to { elegirPov = e.id })
                            add(t("Mover a otro capítulo") to { moverEscena = e.id })
                            add(t("Versiones") to { nav.ir(Ruta.Versiones(e.id)) })
                            add(t("Copiar para AO3") to { Acciones.copiarEscenaParaAo3(a, e.id) })
                            if (!pr.ajustes.iaApagada) add(t("Revisar con la Musa") to {
                                a.conMusa { a.musa.revisarEscena(e.id).let { r -> "Listo: ${r.nuevas} cosas nuevas, ${r.hechos} hechos, ${r.avisos} avisos." } }
                            })
                            add(("!" + t("Eliminar")) to { a.repo.eliminarEscena(e.id); a.avisarYa("Escena en la papelera (30 días).") })
                        })
                    }
                    if (!ES_PC) Row(Modifier.padding(start = 12.dp, bottom = 10.dp).clip(RoundedCornerShape(12.dp)).clickable { a.repo.nuevaEscena(c.id) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Iconos.mas, null, tint = p.acento, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Nueva escena", style = Tipo.pequeno, color = p.acento)
                    }
                }
            }
            if (ES_PC && capitulos.isNotEmpty()) {
                val palabras = capitulos.sumOf { c -> c.escenas.sumOf { it.palabras } }
                Boton("Nuevo capítulo", Modifier.padding(top = 10.dp), principal = true, icono = Iconos.mas) {
                    nav.ir(Ruta.Editor(a.repo.hojaDeCapitulo(a.repo.nuevoCapitulo(historiaId = hid))))
                }
                Tarjeta(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                        listOf("Palabras" to miles(palabras), "Capítulos" to "${capitulos.size}", "Tiempo de lectura" to "${(palabras / 230).coerceAtLeast(1)} min").forEach { (de, cifra) ->
                            Column { Text(de, style = Tipo.diminuto, color = p.tenue); Text(cifra, style = Tipo.subtitulo, color = p.texto, traducir = false) }
                        }
                    }
                }
            }
            }
            1 -> Tablero(pr, hid) { nav.ir(Ruta.Editor(it)) }
            else -> Escaleta(pr, hid, abrir = { nav.ir(Ruta.Editor(it)) }, pov = { elegirPov = it })
        }
    }

    renombrar?.let { (id, tipo) ->
        val actual = when (tipo) {
            "cap" -> pr.capitulos.firstOrNull { it.id == id }?.titulo
            "parte" -> pr.capitulos.firstOrNull { it.id == id }?.parte
            else -> pr.escena(id)?.titulo
        }.orEmpty()
        val titulo = when (tipo) { "cap" -> "Título del capítulo"; "parte" -> "Parte a la que pertenece (vacío = ninguna)"; else -> "Título de la escena" }
        DialogoTexto(t(titulo), actual, alCerrar = { renombrar = null }) { nuevo ->
            when (tipo) {
                "cap" -> a.repo.renombrarCapitulo(id, nuevo)
                "parte" -> a.repo.editarCapitulo(id) { it.copy(parte = nuevo) }
                else -> a.repo.editarEscena(id) { it.copy(titulo = nuevo) }
            }
            renombrar = null
        }
    }
    if (nuevaHistoria) {
        DialogoTexto(t("Nueva historia del mismo mundo"), "", alCerrar = { nuevaHistoria = false }, marcador = t("Título (p. ej. AU café, Secuela…)")) { titulo ->
            a.repo.nuevaHistoria(titulo, true)
            nuevaHistoria = false
        }
    }
    moverEscena?.let { eid ->
        DialogoElegir(t("Mover a…"), pr.capitulos, { c -> (pr.historias.firstOrNull { it.id == c.historiaId }?.takeIf { pr.historias.size > 1 }?.let { it.titulo + " · " } ?: "") + c.titulo }, { moverEscena = null }) { c ->
            a.repo.moverEscenaA(eid, c.id, c.escenas.size)
            moverEscena = null
        }
    }
    elegirPov?.let { eid ->
        DialogoElegir(t("¿Desde los ojos de quién?"), listOf<com.saerling.codice.datos.Entidad?>(null) + pr.personajes(), { it?.nombre ?: t("Sin punto de vista") }, { elegirPov = null }) { e ->
            a.repo.editarEscena(eid) { it.copy(pov = e?.id.orEmpty()) }
            elegirPov = null
        }
    }
    borrarCap?.let { c ->
        DialogoConfirmar(t("¿Eliminar «{}»?").replace("{}", c.titulo), t("Va a la papelera con sus {} escenas. Puedes recuperarlo durante 30 días.").replace("{}", "${c.escenas.size}"), t("Eliminar"), { borrarCap = null }) {
            a.repo.eliminarCapitulo(c.id)
        }
    }
}

fun povDe(pr: Proyecto, e: Escena) = pr.entidad(e.pov) ?: pr.entidadPorNombre(e.pov)

@Composable
private fun FilaCapitulo(pr: Proyecto, n: Int, c: Capitulo, abierto: Boolean, asa: Modifier, alPulsar: () -> Unit, opciones: List<Pair<String, () -> Unit>>) {
    val p = nord
    val estado = if (c.escenas.isEmpty()) EstadoEscena.IDEA else c.escenas.minOf { it.estado }
    var menu by remember { mutableStateOf(false) }
    if (menu) DialogoElegir(c.titulo, opciones, { it.first.removePrefix("!") }, { menu = false }) { menu = false; it.second() }
    Row(
        Modifier.fillMaxWidth().then(if (ES_PC) Modifier.clicDerecho { menu = true } else Modifier).clickable(onClick = alPulsar).padding(vertical = if (ES_PC) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Asa(asa)
        Text("$n", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.width(22.dp))
        TextoPropio(c.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f), maxLines = 2)
        val pal = c.escenas.sumOf { it.palabras }
        Text(if (pal > 0) miles(pal) else "—", style = Tipo.diminuto, color = p.tenue)
        Spacer(Modifier.width(8.dp))
        ChipEstado(estado)
        MenuPuntos(opciones)
        Icon(if (abierto) Iconos.arriba else Iconos.abajo, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.linea))
}

@Composable
private fun FilaEscena(pr: Proyecto, e: Escena, asa: Modifier, alAbrir: () -> Unit, opciones: List<Pair<String, () -> Unit>>) {
    val a = app()
    val p = nord
    val avisos = pr.avisosAbiertos.count { it.escenaId == e.id && it.tipo != TipoAviso.LECTOR }
    val activa = e.id == pr.ultimaEscenaId
    val pov = povDe(pr, e)
    // En el panel de la tablet los datos bajan a su propia línea.
    val angosta = LocalTitulo.current == null
    val datos: @Composable () -> Unit = {
        if (avisos > 0) { Chip("$avisos", TonoChip.ROJO); Spacer(Modifier.width(6.dp)) }
        val notas = e.notasAbiertas.size
        if (notas > 0) { Chip("$notas", TonoChip.ACENTO, Iconos.nota); Spacer(Modifier.width(6.dp)) }
        if (e.palabras > 0) { Text(miles(e.palabras), style = Tipo.diminuto, color = p.tenue); Spacer(Modifier.width(6.dp)) }
        ChipEstado(e.estado) { a.repo.editarEscena(e.id) { it.copy(estado = it.estado.siguiente()) } }
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(20.dp))
            .then(if (activa) Modifier.background(p.tarjeta) else Modifier)
            .clickable(onClick = alAbrir).padding(end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Asa(asa)
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (pov != null) colorDe(pov, p) else if (e.estado == EstadoEscena.IDEA) p.borde else p.acento))
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                TextoPropio(e.titulo, style = Tipo.fuerte.copy(fontSize = Tipo.pequeno.fontSize), color = p.texto, maxLines = 2)
                if (pov != null) TextoPropio("POV · " + pov.nombre, style = Tipo.diminuto, color = colorDe(pov, p), maxLines = 1)
                if (angosta) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) { datos() }
            }
            if (!angosta) datos()
            MenuPuntos(opciones)
        }
        if (e.sinopsis.isNotBlank()) {
            Row(Modifier.padding(top = 3.dp, start = 42.dp)) {
                if (e.sinopsisMusa) {
                    Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(12.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(5.dp))
                }
                TextoPropio(e.sinopsis, style = Tipo.pequeno, color = p.tenue)
            }
        }
    }
}

@Composable
private fun Tablero(pr: Proyecto, historiaId: String, abrir: (String) -> Unit) {
    val p = nord
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pr.escenasDe(historiaId).chunked(2).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { (cod, _, e) ->
                    val pov = povDe(pr, e)
                    Tarjeta(Modifier.weight(1f).height(150.dp), alPulsar = { abrir(e.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pov != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(colorDe(pov, p))); Spacer(Modifier.width(5.dp)) }
                            Text(cod, style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
                            ChipEstado(e.estado)
                        }
                        TextoPropio(e.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.padding(vertical = 5.dp), maxLines = 1)
                        if (e.sinopsis.isBlank()) Text("Sin sinopsis todavía.", style = Tipo.pequeno, color = p.tenue, maxLines = 4)
                        else TextoPropio(e.sinopsis, style = Tipo.pequeno, color = p.tenue, maxLines = 4)
                    }
                }
                if (fila.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Escaleta: toda la historia de un vistazo, con la sinopsis de cada escena editable aquí mismo. */
@Composable
private fun Escaleta(pr: Proyecto, historiaId: String, abrir: (String) -> Unit, pov: (String) -> Unit) {
    val a = app()
    val p = nord
    pr.capitulosDe(historiaId).forEachIndexed { i, c ->
        Row(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}", style = Tipo.subtitulo, color = p.acento, modifier = Modifier.width(26.dp))
            TextoPropio(c.titulo, style = Tipo.subtitulo, color = p.texto, modifier = Modifier.weight(1f))
            Text(miles(c.escenas.sumOf { it.palabras }), style = Tipo.diminuto, color = p.tenue)
        }
        c.escenas.forEach { e ->
            var sinopsis by remember(e.id) { mutableStateOf(e.sinopsis) }
            val v = povDe(pr, e)
            Row(Modifier.fillMaxWidth().padding(start = 9.dp, bottom = 8.dp)) {
                Box(Modifier.padding(top = 12.dp).size(8.dp).clip(CircleShape).background(if (v != null) colorDe(v, p) else p.borde))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextoPropio(e.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f).clickable { abrir(e.id) })
                        Chip(v?.nombre ?: t("POV"), if (v != null) TonoChip.ACENTO else TonoChip.NEUTRO) { pov(e.id) }
                        Spacer(Modifier.width(4.dp))
                        ChipEstado(e.estado) { a.repo.editarEscena(e.id) { it.copy(estado = it.estado.siguiente()) } }
                    }
                    Campo(sinopsis, { sinopsis = it; a.repo.editarEscena(e.id) { s -> s.copy(sinopsis = it, sinopsisMusa = false) } }, t("¿Qué pasa en esta escena?"), Modifier.fillMaxWidth().padding(top = 4.dp), estilo = Tipo.pequeno, unaLinea = false)
                }
            }
        }
    }
}
