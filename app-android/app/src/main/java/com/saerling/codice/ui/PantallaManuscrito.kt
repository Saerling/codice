package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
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
    var vista by rememberSaveable { mutableStateOf(0) }
    var abierto by remember { mutableStateOf(pr.capituloDe(pr.ultimaEscenaId)?.id ?: "") }
    var renombrar by remember { mutableStateOf<Pair<String, String>?>(null) } // (id, "cap"|"esc"|"parte"|"historia")
    var nuevaHistoria by remember { mutableStateOf(false) }
    var moverEscena by remember { mutableStateOf<String?>(null) }
    var elegirPov by remember { mutableStateOf<String?>(null) }
    var borrarCap by remember { mutableStateOf<Capitulo?>(null) }
    var estadoDe by remember { mutableStateOf<Capitulo?>(null) }
    // La pantalla entera del PC; en el panel junto a la hoja se queda la lista compacta.
    val enHoja = ES_PC && LocalTitulo.current != null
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

    // Lo que se puede hacer con un capítulo o una de sus partes: sirve al menú de puntos y al clic derecho.
    fun abrirCap(c: Capitulo) = nav.ir(Ruta.Editor(a.repo.hojaDeCapitulo(c.id)))
    fun ponerEstado(c: Capitulo, e: EstadoEscena) { a.repo.hojaDeCapitulo(c.id); a.repo.editarCapitulo(c.id) { x -> x.copy(escenas = x.escenas.map { it.copy(estado = e) }) } }
    fun revisar(eid: String) = a.conMusa { a.musa.revisarEscena(eid).let { r -> "Listo: ${r.nuevas} cosas nuevas, ${r.hechos} hechos, ${r.avisos} avisos." } }
    fun deCapitulo(c: Capitulo): List<Opcion> = buildList {
        if (ES_PC && c.escenas.size < 2) add(Opcion("Abrir", Iconos.libro) { abrirCap(c) })
        add(Opcion("Renombrar", Iconos.pluma) { renombrar = c.id to "cap" })
        if (ES_PC) add(Opcion("Cambiar estado", Iconos.ok) { estadoDe = c })
        add(Opcion("Parte (I, II…)", Iconos.capas) { renombrar = c.id to "parte" })
        if (!ES_PC) add(Opcion("Nueva escena", Iconos.mas) { a.repo.nuevaEscena(c.id); abierto = c.id })
        if (ES_PC && c.escenas.size < 2) {
            add(Opcion("Punto de vista", Iconos.ojo) { elegirPov = a.repo.hojaDeCapitulo(c.id) })
            add(Opcion("Versiones", Iconos.version) { nav.ir(Ruta.Versiones(a.repo.hojaDeCapitulo(c.id))) })
        }
        add(Opcion("Leer desde aquí", Iconos.tarjetas) { c.escenas.firstOrNull()?.let { nav.ir(Ruta.Lectura(hid, it.id)) } })
        add(Opcion("Copiar para AO3", Iconos.copiar) { Acciones.copiarParaAo3(a, pr, c.id) })
        if (ES_PC && c.escenas.size == 1 && !pr.ajustes.iaApagada) add(Opcion("Revisar con la Musa", Iconos.chispa) { revisar(c.escenas.first().id) })
        add(Opcion("Eliminar capítulo", Iconos.basura, peligro = true) { borrarCap = c })
    }
    fun deParte(e: Escena): List<Opcion> = buildList {
        if (ES_PC) add(Opcion("Abrir", Iconos.libro) { nav.ir(Ruta.Editor(e.id)) })
        add(Opcion("Renombrar", Iconos.pluma) { renombrar = e.id to "esc" })
        add(Opcion("Punto de vista", Iconos.ojo) { elegirPov = e.id })
        add(Opcion("Mover a otro capítulo", Iconos.mover) { moverEscena = e.id })
        add(Opcion("Versiones", Iconos.version) { nav.ir(Ruta.Versiones(e.id)) })
        add(Opcion("Copiar para AO3", Iconos.copiar) { Acciones.copiarEscenaParaAo3(a, e.id) })
        if (!pr.ajustes.iaApagada) add(Opcion("Revisar con la Musa", Iconos.chispa) { revisar(e.id) })
        add(Opcion("Eliminar", Iconos.basura, peligro = true) {
            EditorAbierto.guardarTodo()
            val repo = a.repo
            val el = repo.eliminarEscena(e.id)
            if (ES_PC && el != null) avisarConBoton(a, t("Parte eliminada")) { repo.restaurar(el) } else a.avisarYa("Escena en la papelera (30 días).")
        })
    }
    fun separar(c: Capitulo) { EditorAbierto.guardarTodo(); if (a.repo.desunirCapitulo(c.id)) abierto = c.id }
    fun unir(c: Capitulo) { EditorAbierto.guardarTodo(); a.repo.unirCapitulo(c.id)?.let { abierto = ""; nav.ir(Ruta.Editor(it)) } }

    val detalle = if (!enHoja) "" else "${cuantos(capitulos.size, "capítulo", "capítulos")} · ${miles(pr.palabrasDe(hid))} ${t("de")} ${miles(pr.ajustes.metaProyecto)} ${t("palabras")}"
    // En la ventana ancha el selector va arriba, a su medida; si no, ocupa su renglón.
    val arriba = enHoja && Pc.ancho
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna(maximo = if (enHoja) 1080.dp else 880.dp).padding(bottom = 110.dp)) {
        Encabezado("Manuscrito", detalle = detalle) {
            if (arriba) Box(Modifier.width(290.dp)) { Segmentado(listOf(t("Lista"), t("Tablero"), t("Escaleta")), vista) { vista = it } }
            BotonIcono(Iconos.buscar, t("Buscar en el libro")) { nav.ir(Ruta.Buscar()) }
            BotonIcono(Iconos.tarjetas, t("Leer")) { nav.ir(Ruta.Lectura(hid)) }
            BotonIcono(Iconos.exportar, t("Exportar")) { nav.ir(Ruta.Exportar(hid)) }
            MenuPuntos(
                listOf(
                    t("Importar capítulos (Word, AO3, Markdown, texto)") to { importar() },
                    t("Subir archivos (fichas, contexto, fotos)") to { Subida.abrir(a) },
                    t("Nuevo capítulo") to { nuevoCapitulo() },
                    (t("Papelera") + if (pr.enPapelera.isNotEmpty()) " (${pr.enPapelera.size})" else "") to { nav.ir(Ruta.Papelera) },
                    t("Proyectos e historias") to { nav.ir(Ruta.Biblioteca) },
                ),
            )
        }

        // Historias del proyecto: la canónica y los AU, todas con el mismo mundo.
        FilaDeChips(Modifier.padding(bottom = 10.dp), 6.dp) {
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
        if (!arriba) Segmentado(listOf(t("Lista"), t("Tablero"), t("Escaleta")), vista) { vista = it }
        Spacer(Modifier.height(10.dp))

        if (capitulos.isEmpty()) {
            Vacio("Esta historia no tiene capítulos. Crea uno o importa tus archivos.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton("Nuevo capítulo", principal = true, icono = Iconos.mas) { nuevoCapitulo() }
                Boton("Importar", icono = Iconos.importar) { importar() }
            }
        }

        if (enHoja) {
            // El más largo llena la barra: se ve de un vistazo qué capítulo va corto.
            val mayor = capitulos.maxOfOrNull { c -> c.escenas.sumOf { it.palabras } } ?: 0
            when (vista) {
                0 -> ListaReordenable(
                    capitulos, { it.id }, { d, h -> a.repo.reordenarCapitulos(capitulos.movido(d, h).map { it.id }) },
                    encabezado = { c ->
                        val i = capitulos.indexOf(c)
                        if (c.parte.isNotBlank() && (i == 0 || capitulos[i - 1].parte != c.parte)) TextoPropio(c.parte, style = Tipo.pestana, color = p.acento, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    },
                ) { c, asa, _ ->
                    val i = capitulos.indexOf(c)
                    val varias = c.escenas.size > 1
                    TarjetaCapitulo(
                        i + 1, c, mayor, asa, desplegado = if (varias) abierto == c.id else null, opciones = { deCapitulo(c) }, alEstado = { ponerEstado(c, it) },
                        alPulsar = { if (varias) abierto = if (abierto == c.id) "" else c.id else abrirCap(c) },
                    ) {
                        if (a.repo.sePuedeDesunir(c.id)) Box(Modifier.padding(start = 44.dp, bottom = 10.dp)) { Boton("Separar otra vez", pequeno = true, icono = Iconos.deshacer) { separar(c) } }
                        if (varias && abierto == c.id) {
                            ListaReordenable(c.escenas, { it.id }, { d, h -> a.repo.moverEscenaA(c.escenas[d].id, c.id, h) }, Modifier.padding(start = 16.dp, end = 4.dp)) { e, asaE, _ ->
                                FilaParte(pr, e, asaE, ultima = e.id == c.escenas.last().id, opciones = { deParte(e) }, alAbrir = { nav.ir(Ruta.Editor(e.id)) }) { n -> a.repo.editarEscena(e.id) { it.copy(estado = n) } }
                            }
                            Row(Modifier.padding(start = 44.dp, end = 12.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Boton("Unir en un solo texto", pequeno = true) { unir(c) }
                                Text("Está en ${c.escenas.size} partes. Las sueltas quedan 30 días en la papelera.", style = Tipo.pequeno, color = p.texto2)
                            }
                        }
                    }
                }
                1 -> TableroCapitulos(pr, capitulos, { deCapitulo(it) }, { deParte(it) }, { abrirCap(it) }, { nav.ir(Ruta.Editor(it)) }, ::ponerEstado, { elegirPov = it }) { nuevoCapitulo() }
                else -> EscaletaCapitulos(pr, capitulos, { deCapitulo(it) }, { deParte(it) }, { abrirCap(it) }, { nav.ir(Ruta.Editor(it)) }, ::ponerEstado) { elegirPov = it }
            }
            if (vista != 1 && capitulos.isNotEmpty()) {
                val palabras = capitulos.sumOf { c -> c.escenas.sumOf { it.palabras } }
                Boton("Nuevo capítulo", Modifier.padding(top = 10.dp), principal = true, icono = Iconos.mas) { nuevoCapitulo() }
                Tarjeta(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                        listOf("Palabras" to miles(palabras), "Capítulos" to "${capitulos.size}", "Finales" to "${capitulos.count { c -> c.escenas.isNotEmpty() && c.escenas.all { it.estado == EstadoEscena.FINAL } }} ${t("de")} ${capitulos.size}", "Tiempo de lectura" to if (palabras == 0) "—" else "${(palabras / 230).coerceAtLeast(1)} min").forEach { (de, cifra) ->
                            Column { Text(de, style = Tipo.pequeno, color = p.texto2); Text(cifra, style = Tipo.subtitulo, color = p.texto, traducir = false) }
                        }
                    }
                }
            }
        } else when (vista) {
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
                    opciones = deCapitulo(c),
                )
                if (ES_PC && a.repo.sePuedeDesunir(c.id)) Boton("Separar otra vez", pequeno = true, icono = Iconos.deshacer) { separar(c) }
                if (ES_PC && c.escenas.size > 1) Column(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                    Boton("Unir en un solo texto", pequeno = true, principal = true) { unir(c) }
                    Spacer(Modifier.height(4.dp))
                    Text("Está en ${c.escenas.size} partes. Las sueltas quedan 30 días en la papelera.", style = Tipo.diminuto, color = p.tenue)
                }
                if (abierto == c.id && !(ES_PC && c.escenas.size < 2)) {
                    ListaReordenable(c.escenas, { it.id }, { d, h -> a.repo.moverEscenaA(c.escenas[d].id, c.id, h) }, Modifier.padding(start = 10.dp, bottom = 6.dp)) { e, asaE, _ ->
                        FilaEscena(pr, e, asaE, alAbrir = { nav.ir(Ruta.Editor(e.id)) }, opciones = deParte(e))
                    }
                    if (!ES_PC) Row(Modifier.padding(start = 12.dp, bottom = 10.dp).clip(RoundedCornerShape(12.dp)).clickable { a.repo.nuevaEscena(c.id) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Iconos.mas, null, tint = p.acento, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Nueva escena", style = Tipo.pequeno, color = p.acento)
                    }
                }
            }
            if (ES_PC && capitulos.isNotEmpty()) Boton("Nuevo capítulo", Modifier.padding(top = 10.dp), principal = true, icono = Iconos.mas) { nuevoCapitulo() }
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
        val titulo = when (tipo) { "cap" -> "Título del capítulo"; "parte" -> "Parte a la que pertenece (vacío = ninguna)"; else -> if (ES_PC) "Título de la parte" else "Título de la escena" }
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
    estadoDe?.let { c -> DialogoElegir(t("¿En qué va «{}»?").replace("{}", c.titulo), EstadoEscena.entries, { t(it.etiqueta) }, { estadoDe = null }) { ponerEstado(c, it); estadoDe = null } }
    borrarCap?.let { c ->
        val n = c.escenas.size
        val aviso = if (n < 2) t("Va a la papelera. Puedes recuperarlo durante 30 días.") else t(if (ES_PC) "Va a la papelera con sus {} partes. Puedes recuperarlo durante 30 días." else "Va a la papelera con sus {} escenas. Puedes recuperarlo durante 30 días.").replace("{}", "$n")
        DialogoConfirmar(t("¿Eliminar «{}»?").replace("{}", c.titulo), aviso, t("Eliminar"), { borrarCap = null }) {
            EditorAbierto.guardarTodo()
            val repo = a.repo
            repo.eliminarCapitulo(c.id)?.let { el -> if (ES_PC) avisarConBoton(a, t("Capítulo eliminado")) { repo.restaurar(el) } }
        }
    }
}

fun povDe(pr: Proyecto, e: Escena) = pr.entidad(e.pov) ?: pr.entidadPorNombre(e.pov)

@Composable
private fun FilaCapitulo(pr: Proyecto, n: Int, c: Capitulo, abierto: Boolean, asa: Modifier, alPulsar: () -> Unit, opciones: List<Opcion>) {
    val p = nord
    val estado = if (c.escenas.isEmpty()) EstadoEscena.IDEA else c.escenas.minOf { it.estado }
    ConMenu({ opciones }) { Row(
        Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(vertical = if (ES_PC) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Asa(asa)
        Text("$n", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.width(22.dp))
        TextoPropio(c.titulo, style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f), maxLines = 2)
        val pal = c.escenas.sumOf { it.palabras }
        Text(if (pal > 0) miles(pal) else "—", style = Tipo.diminuto, color = p.tenue)
        Spacer(Modifier.width(8.dp))
        ChipEstado(estado)
        if (ES_PC) PuntosDe { opciones } else MenuPuntos(opciones.enPares())
        if (!ES_PC || c.escenas.size > 1) Icon(if (abierto) Iconos.arriba else Iconos.abajo, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    } }
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.linea))
}

@Composable
private fun FilaEscena(pr: Proyecto, e: Escena, asa: Modifier, alAbrir: () -> Unit, opciones: List<Opcion>) {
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
    ConMenu({ opciones }) { Column(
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
            if (ES_PC) PuntosDe { opciones } else MenuPuntos(opciones.enPares())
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
    } }
}

// ---------------- La pantalla entera en el PC ----------------

private fun estadoDe(c: Capitulo) = if (c.escenas.isEmpty()) EstadoEscena.IDEA else c.escenas.minOf { it.estado }

/** Un capítulo: número y título grandes, cuánto lleva, en qué va y su menú. [desplegado] solo si tiene varias partes. */
@Composable
private fun TarjetaCapitulo(n: Int, c: Capitulo, mayor: Int, asa: Modifier, desplegado: Boolean?, opciones: () -> List<Opcion>, alEstado: (EstadoEscena) -> Unit, alPulsar: () -> Unit, debajo: @Composable () -> Unit) {
    val p = nord
    val palabras = c.escenas.sumOf { it.palabras }
    ConMenu(opciones, Modifier.padding(vertical = 5.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints { val angosta = maxWidth < 620.dp; Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.tarjeta)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).height(64.dp).padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Asa(asa)
                Row(Modifier.weight(1f).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextoPropio("$n. ${c.titulo}", style = Tipo.subtitulo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    if (desplegado != null) Icon(if (desplegado) Iconos.arriba else Iconos.abajo, t(if (desplegado) "Cerrar" else "Ver sus partes"), tint = p.texto2, modifier = Modifier.padding(start = 10.dp).size(16.dp))
                }
                // En una ventana angosta el título importa más que la barra.
                if (!angosta) Barra(if (mayor == 0) 0f else palabras.toFloat() / mayor, Modifier.width(120.dp))
                Text(if (palabras > 0) cuantos(palabras, "palabra", "palabras") else t("Sin texto"), style = Tipo.pequeno, color = p.texto2, traducir = false, maxLines = 1, modifier = Modifier.padding(start = 12.dp).width(108.dp))
                Box(Modifier.width(96.dp), contentAlignment = Alignment.Center) { EstadoConMenu(estadoDe(c), alEstado) }
                PuntosDe(opciones)
            }
            debajo()
        } }
    }
}

/** Una parte colgada de la rama del capítulo. */
@Composable
private fun FilaParte(pr: Proyecto, e: Escena, asa: Modifier, ultima: Boolean, opciones: () -> List<Opcion>, alAbrir: () -> Unit, alEstado: (EstadoEscena) -> Unit) {
    val p = nord
    val pov = povDe(pr, e)
    val avisos = pr.avisosAbiertos.count { it.escenaId == e.id && it.tipo != TipoAviso.LECTOR }
    ConMenu(opciones) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = alAbrir).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(26.dp).fillMaxHeight().drawBehind {
                val x = 12.dp.toPx(); val g = 1.5.dp.toPx()
                drawLine(p.borde, Offset(x, 0f), Offset(x, if (ultima) size.height / 2 else size.height), g)
                drawLine(p.borde, Offset(x, size.height / 2), Offset(size.width, size.height / 2), g)
            })
            Asa(asa)
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (pov != null) colorDe(pov, p) else p.borde))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                TextoPropio(e.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                val dice = e.sinopsis.ifBlank { pov?.let { "${t("Con los ojos de")} ${it.nombre}" }.orEmpty() }
                if (dice.isNotEmpty()) TextoPropio(dice, style = Tipo.pequeno, color = p.texto2, maxLines = 1)
            }
            if (avisos > 0) { Pista(if (avisos == 1) t("1 aviso de la Musa") else t("{} avisos de la Musa").replace("{}", "$avisos")) { Chip("$avisos", TonoChip.ROJO) }; Spacer(Modifier.width(6.dp)) }
            if (e.notasAbiertas.isNotEmpty()) { Chip("${e.notasAbiertas.size}", TonoChip.ACENTO, Iconos.nota); Spacer(Modifier.width(6.dp)) }
            Text(if (e.palabras > 0) miles(e.palabras) else "—", style = Tipo.pequeno, color = p.texto2, traducir = false, modifier = Modifier.padding(horizontal = 8.dp))
            Box(Modifier.width(96.dp), contentAlignment = Alignment.Center) { EstadoConMenu(e.estado, alEstado) }
            PuntosDe(opciones)
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** La sinopsis de un capítulo o de una parte. Un capítulo vacío estrena su hoja al escribirla. */
@Composable
private fun CampoSinopsis(c: Capitulo, e: Escena?, modifier: Modifier = Modifier) {
    val a = app()
    var texto by remember(c.id, if (c.escenas.size > 1) e?.id else "") { mutableStateOf(e?.sinopsis.orEmpty()) }
    Campo(texto, { nuevo ->
        texto = nuevo
        a.repo.editarEscena(e?.id ?: a.repo.hojaDeCapitulo(c.id)) { s -> s.copy(sinopsis = nuevo, sinopsisMusa = false) }
    }, t(if (c.escenas.size > 1) "¿Qué pasa en esta parte?" else "¿Qué pasa en este capítulo?"), modifier.fillMaxWidth(), estilo = Tipo.pequeno, unaLinea = false)
}

/** Tablero: una tarjeta por capítulo, con sus partes dentro si tiene varias. */
@Composable
private fun TableroCapitulos(pr: Proyecto, capitulos: List<Capitulo>, deCapitulo: (Capitulo) -> List<Opcion>, deParte: (Escena) -> List<Opcion>, abrirCap: (Capitulo) -> Unit, abrir: (String) -> Unit, estado: (Capitulo, EstadoEscena) -> Unit, pov: (String) -> Unit, nuevo: () -> Unit) {
    val a = app()
    val p = nord
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Columnas((maxWidth / 290.dp).toInt().coerceIn(1, 4), espacio = 14.dp) {
            capitulos.forEachIndexed { i, c ->
                androidx.compose.runtime.key(c.id) {
                    ConMenu({ deCapitulo(c) }) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.tarjeta).clickable { abrirCap(c) }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextoPropio("${i + 1}. ${c.titulo}", style = Tipo.subtitulo, color = p.texto, maxLines = 2, modifier = Modifier.weight(1f))
                                PuntosDe { deCapitulo(c) }
                            }
                            if (c.escenas.size > 1) c.escenas.forEach { e ->
                                ConMenu({ deParte(e) }) {
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.control).clickable { abrir(e.id) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            TextoPropio(e.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                                            if (e.sinopsis.isNotBlank()) TextoPropio(e.sinopsis, style = Tipo.pequeno, color = p.texto2, maxLines = 3)
                                            else if (e.palabras > 0) Text(cuantos(e.palabras, "palabra", "palabras"), style = Tipo.pequeno, color = p.texto2, traducir = false)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        EstadoConMenu(e.estado) { n -> a.repo.editarEscena(e.id) { it.copy(estado = n) } }
                                    }
                                }
                            } else {
                                val e = c.escenas.firstOrNull()
                                CampoSinopsis(c, e)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if ((e?.palabras ?: 0) > 0) cuantos(e!!.palabras, "palabra", "palabras") else t("Sin texto"), style = Tipo.pequeno, color = p.texto2, traducir = false, maxLines = 1, modifier = Modifier.weight(1f))
                                    val quien = e?.let { povDe(pr, it) }
                                    if (quien != null) Chip(quien.nombre, TonoChip.ACENTO, traducir = false) { pov(e.id) }
                                    EstadoConMenu(estadoDe(c)) { estado(c, it) }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.toque(alPulsar = nuevo).fillMaxWidth().height(64.dp).punteado(p.tenue, 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.mas, null, tint = p.texto, modifier = Modifier.size(18.dp))
                Text("Nuevo capítulo", style = Tipo.cuerpo, color = p.texto)
            }
        }
    }
}

/** Escaleta: qué pasa en cada capítulo, escrito aquí mismo. */
@Composable
private fun EscaletaCapitulos(pr: Proyecto, capitulos: List<Capitulo>, deCapitulo: (Capitulo) -> List<Opcion>, deParte: (Escena) -> List<Opcion>, abrirCap: (Capitulo) -> Unit, abrir: (String) -> Unit, estado: (Capitulo, EstadoEscena) -> Unit, pov: (String) -> Unit) {
    val a = app()
    val p = nord
    capitulos.forEachIndexed { i, c -> androidx.compose.runtime.key(c.id) {
        ConMenu({ deCapitulo(c) }, Modifier.padding(vertical = 5.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.tarjeta).padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 14.dp)) {
                val sola = c.escenas.size < 2
                val e = c.escenas.firstOrNull()
                Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextoPropio("${i + 1}. ${c.titulo}", style = Tipo.subtitulo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { abrirCap(c) })
                    val n = c.escenas.sumOf { it.palabras }
                    Text(if (n > 0) cuantos(n, "palabra", "palabras") else t("Sin texto"), style = Tipo.pequeno, color = p.texto2, traducir = false, modifier = Modifier.padding(horizontal = 10.dp))
                    if (sola) {
                        val v = e?.let { povDe(pr, it) }
                        Chip(v?.nombre ?: t("Punto de vista"), if (v != null) TonoChip.ACENTO else TonoChip.NEUTRO, traducir = false) { pov(a.repo.hojaDeCapitulo(c.id)) }
                        Spacer(Modifier.width(6.dp))
                    }
                    EstadoConMenu(estadoDe(c)) { estado(c, it) }
                    Spacer(Modifier.width(4.dp))
                    PuntosDe { deCapitulo(c) }
                }
                if (sola) CampoSinopsis(c, e, Modifier.padding(top = 4.dp, end = 6.dp))
                else c.escenas.forEach { x -> androidx.compose.runtime.key(x.id) {
                    ConMenu({ deParte(x) }) {
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp, end = 6.dp)) {
                            val v = povDe(pr, x)
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                TextoPropio(x.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { abrir(x.id) })
                                Chip(v?.nombre ?: t("Punto de vista"), if (v != null) TonoChip.ACENTO else TonoChip.NEUTRO, traducir = false) { pov(x.id) }
                                Spacer(Modifier.width(6.dp))
                                EstadoConMenu(x.estado) { n -> a.repo.editarEscena(x.id) { it.copy(estado = n) } }
                            }
                            CampoSinopsis(c, x)
                        }
                    }
                } }
            }
        }
    } }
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
