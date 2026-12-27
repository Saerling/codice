package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.CampoFicha
import com.saerling.codice.datos.Cancion
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.Historia
import com.saerling.codice.datos.Plantilla
import com.saerling.codice.datos.PlantillasBase
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Relacion
import com.saerling.codice.datos.VINCULOS_AL_REVES
import com.saerling.codice.datos.vinculoConSentido
import com.saerling.codice.datos.Seccion
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.util.Musica
import com.saerling.codice.util.Texto
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.produceState
import kotlinx.coroutines.launch

fun iconoDe(t: TipoEntidad): ImageVector = when (t) {
    TipoEntidad.PERSONAJE -> Iconos.persona
    TipoEntidad.LUGAR -> Iconos.lugar
    TipoEntidad.SISTEMA -> Iconos.capas
    TipoEntidad.FACCION -> Iconos.bandera
    TipoEntidad.OBJETO -> Iconos.gema
    TipoEntidad.TERMINO -> Iconos.lineas
    TipoEntidad.ESPECIE -> Iconos.hilo
    TipoEntidad.PODER -> Iconos.chispa
    TipoEntidad.DOCUMENTO -> Iconos.nota
    TipoEntidad.NOTA -> Iconos.pluma
    TipoEntidad.PROPIO -> Iconos.plantilla
}

internal fun nuevaFicha(pr: Proyecto, tipo: TipoEntidad, tipoPropio: String = "", categoria: String = ""): Entidad =
    Entidad(
        Texto.nuevoId(), "Sin nombre", tipo, tipoPropio = tipoPropio, categoria = categoria,
        secciones = pr.plantillas.firstOrNull { it.tipo == tipo }?.secciones ?: PlantillasBase.para(tipo),
    )

@Composable
fun PantallaMundo(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var consulta by remember { mutableStateOf("") }
    var nuevoTipo by remember { mutableStateOf(false) }
    val visibles = pr.entidades.filter { !it.propuesta }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado("Mundo") {
            BotonIcono(Iconos.mas, t("Nueva ficha")) {
                val e = nuevaFicha(pr, TipoEntidad.PERSONAJE)
                a.repo.guardarEntidad(e)
                nav.ir(Ruta.Ficha(e.id))
            }
        }
        Campo(consulta, { consulta = it }, t("Buscar en tu mundo"), Modifier.fillMaxWidth(), icono = Iconos.buscar)
        Spacer(Modifier.height(12.dp))

        if (consulta.isNotBlank()) {
            val q = Texto.normalizar(consulta)
            val hallados = pr.entidades.filter { e ->
                (e.nombres + e.descripcion + e.reglas + e.secciones.flatMap { s -> s.campos.map { it.valor } }).any { Texto.normalizar(it).contains(q) } ||
                    pr.hechos.any { it.entidadId == e.id && Texto.normalizar(it.texto).contains(q) }
            }
            if (hallados.isEmpty()) Vacio("Nada con ese nombre. Pregúntale a la Musa: busca también dentro del manuscrito.")
            hallados.forEach { FilaEntidad(pr, it) { nav.ir(Ruta.Ficha(it.id)) } }
            return@Column
        }

        data class Cat(val nombre: String, val icono: ImageVector, val ruta: Ruta, val n: Int)
        val categorias = TipoEntidad.entries.filter { it != TipoEntidad.PROPIO }.map { tp -> Cat(tp.plural, iconoDe(tp), Ruta.ListaMundo(tp.name), visibles.count { it.tipo == tp }) } +
            pr.tiposPropios.map { tp -> Cat(tp.plural, Iconos.plantilla, Ruta.ListaMundo(TipoEntidad.PROPIO.name, tp.id), visibles.count { it.tipoPropio == tp.id }) }
        val porFila = if (LocalTitulo.current == null) 2 else if (Pc.ancho) 5 else 3 // en el panel angosto de la tablet, de a dos
        if (enPc()) {
            val tonos = listOf(Color(0xFFD9A066), Color(0xFF8FAE8A), Color(0xFFA996BD), Color(0xFFC99A94), Color(0xFF8FA9C4))
            categorias.withIndex().toList().chunked(5).forEach { fila ->
                Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    fila.forEach { (i, c) ->
                        val lista = c.ruta as Ruta.ListaMundo
                        val dentro = visibles.filter { if (lista.tipoPropio.isBlank()) it.tipo.name == lista.tipo else it.tipoPropio == lista.tipoPropio }
                        Carpeta(t(c.nombre), if (c.n == 1) t("1 ficha") else "${c.n} ${t("fichas")}", tonos[i % tonos.size], dentro.take(3).map { it.nombre.take(1).uppercase() }, Modifier.weight(1f)) { nav.ir(c.ruta) }
                    }
                    repeat(5 - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            pr.personajes().filter { !it.propuesta }.chunked(4).forEach { fila ->
                Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    fila.forEach { e ->
                        Tarjeta(Modifier.weight(1f), relleno = PaddingValues(8.dp), alPulsar = { nav.ir(Ruta.Ficha(e.id)) }) {
                            val tono = colorDe(e, p)
                            if (e.imagen.isNotBlank()) ImagenArchivo(a.repo.archivo(e.imagen), Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)), lado = 600)
                            else Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(tono.copy(alpha = 0.28f)), contentAlignment = Alignment.Center) {
                                TextoPropio(e.nombre.take(1).uppercase(), style = Tipo.portada, color = p.texto)
                            }
                            TextoPropio(e.nombre, style = Tipo.subtitulo, color = p.texto, maxLines = 1, modifier = Modifier.padding(top = 8.dp, start = 6.dp))
                            TextoPropio(e.rol.ifBlank { e.categoria }, style = Tipo.pequeno, color = p.tenue, maxLines = 1, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                        }
                    }
                    repeat(4 - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else categorias.chunked(porFila).forEach { fila ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { c ->
                    Tarjeta(Modifier.weight(1f), relleno = PaddingValues(10.dp), alPulsar = { nav.ir(c.ruta) }) {
                        Icon(c.icono, null, tint = p.acento, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.height(7.dp))
                        Text(c.nombre, style = Tipo.pequeno, color = p.texto, maxLines = 2)
                        Text("${c.n}", style = Tipo.diminuto, color = p.tenue)
                    }
                }
                repeat(porFila - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Anadir(t("Tipo de ficha propio (cultura, idiomas, transporte…)"), Modifier.padding(vertical = 6.dp)) { nuevoTipo = true }

        Tarjeta(Modifier.fillMaxWidth().padding(top = 8.dp), relleno = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            FilaIr(Iconos.tiempo, t("Cronología"), "${pr.eventos.size} ${t("eventos")}") { nav.ir(Ruta.LineaTiempo) }
            FilaIr(Iconos.red, t("Mapa de relaciones"), "${pr.relaciones.size} ${t("vínculos")}") { nav.ir(Ruta.Relaciones(0)) }
            FilaIr(Iconos.arbol, t("Árbol familiar")) { nav.ir(Ruta.Relaciones(1)) }
            FilaIr(Iconos.corazon, t("Romance")) { nav.ir(Ruta.Relaciones(2)) }
            FilaIr(Iconos.pulso, t("Cómo se reparte"), t("Quién habla, quién sale y quiénes coinciden")) { nav.ir(Ruta.Reparto) }
            FilaIr(Iconos.regla, t("Comparar estaturas")) { nav.ir(Ruta.Estaturas) }
            FilaIr(Iconos.plantilla, t("Plantillas de fichas"), "${pr.plantillas.size}") { nav.ir(Ruta.Plantillas) }
        }

        Spacer(Modifier.height(10.dp))
        Boton("Subir archivos (fichas, contexto, fotos)", Modifier.fillMaxWidth(), icono = Iconos.importar) { Subida.abrir(a) }

        val propuestas = pr.entidades.filter { it.propuesta }
        if (propuestas.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Etiqueta(t("Detectado por la Musa"), Modifier.weight(1f))
                Boton("Añadir todo", pequeno = true) { propuestas.forEach { a.repo.aceptarPropuesta(it.id) } }
            }
            propuestas.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CuadroIcono(iconoDe(e.tipo), p.acento, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        TextoPropio(e.nombre, style = Tipo.fuerte, color = p.texto)
                        TextoPropio("${t(e.tipo.etiqueta)} · ${e.descripcion}" + if (e.origen.isNotBlank()) " · ${pr.codigo(e.origen)}" else "", style = Tipo.diminuto, color = p.tenue, maxLines = 2)
                    }
                    Boton("Crear", pequeno = true) { a.repo.aceptarPropuesta(e.id) }
                    Spacer(Modifier.width(6.dp))
                    Icon(Iconos.basura, t("Descartar"), tint = p.tenue, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(12.dp)).clickable { a.repo.eliminarEntidad(e.id) }.padding(6.dp))
                }
            }
        }

        val sistemas = visibles.filter { it.tipo == TipoEntidad.SISTEMA }
        if (sistemas.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Tarjeta(Modifier.fillMaxWidth()) {
                Etiqueta(t("Sistemas del mundo"), Modifier.padding(bottom = 4.dp))
                val colores = listOf(p.acento, p.verde, p.morado, p.amarillo, p.naranja)
                sistemas.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().clickable { nav.ir(Ruta.Ficha(s.id)) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(colores[i % colores.size]))
                        Spacer(Modifier.width(10.dp))
                        TextoPropio(s.nombre, style = Tipo.fuerte, color = p.texto, modifier = Modifier.width(90.dp), maxLines = 1)
                        TextoPropio(s.descripcion, style = Tipo.pequeno, color = p.tenue, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("${s.reglas.size} ${t("reglas")}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                    }
                }
                pr.avisosAbiertos.filter { it.tipo == TipoAviso.HUECO }.take(2).forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(p.amarillo.copy(alpha = 0.1f)).clickable { nav.ir(Ruta.Editor(h.escenaId)) }.padding(10.dp)) {
                        Icon(Iconos.alerta, null, tint = p.amarillo, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        TextoPropio(h.mensaje, style = Tipo.pequeno, color = p.texto2)
                    }
                }
            }
        }
    }
    if (nuevoTipo) DialogoTexto(t("Nombre del tipo (en plural)"), "", { nuevoTipo = false }, marcador = t("Culturas, Idiomas, Transportes…")) { n ->
        a.repo.nuevoTipoPropio(n.removeSuffix("s").ifBlank { n }, n)
        nuevoTipo = false
    }
}

@Composable
fun MiniaturaFicha(pr: Proyecto, e: Entidad, tamano: Dp = 36.dp) {
    val a = app()
    val p = nord
    if (e.imagen.isNotBlank()) {
        ImagenArchivo(a.repo.archivo(e.imagen), Modifier.size(tamano).clip(RoundedCornerShape(tamano / 3)), lado = 160)
    } else if (e.tipo == TipoEntidad.PERSONAJE) {
        Box(Modifier.size(tamano).clip(CircleShape).background(colorDe(e, p).copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            TextoPropio(e.nombre.take(1).uppercase(), style = Tipo.fuerte, color = colorDe(e, p))
        }
    } else CuadroIcono(iconoDe(e.tipo), p.acento, tamano)
}

@Composable
private fun FilaEntidad(pr: Proyecto, e: Entidad, sangria: Int = 0, asa: Modifier? = null, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(start = (sangria * 18).dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (asa != null) Asa(asa)
        MiniaturaFicha(pr, e)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            TextoPropio(e.nombre, style = Tipo.fuerte, color = p.texto)
            val detalle = listOf(e.rol, e.categoria, e.descripcion).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { t(e.tipo.etiqueta) }
            TextoPropio(detalle, style = Tipo.diminuto, color = p.tenue, maxLines = 1)
        }
        if (e.propuesta) Chip("propuesta", TonoChip.ACENTO)
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun PantallaListaMundo(nav: Navegador, tipoNombre: String, tipoPropio: String) {
    val a = app()
    val p = nord
    val tipo = TipoEntidad.entries.firstOrNull { it.name == tipoNombre } ?: TipoEntidad.PERSONAJE
    val pr by a.repo.proyecto.collectAsState()
    val propio = pr.tiposPropios.firstOrNull { it.id == tipoPropio }
    var soloHistoria by remember { mutableStateOf(false) }
    var categoria by remember { mutableStateOf("") }
    val hid = pr.historia?.id.orEmpty()
    val todas = pr.entidades.filter { !it.propuesta && it.tipo == tipo && (propio == null || it.tipoPropio == propio.id) }
        .filter { !soloHistoria || it.visibleEn(hid) }
        .filter { categoria.isBlank() || it.categoria == categoria }
    val anidable = tipo in setOf(TipoEntidad.LUGAR, TipoEntidad.ESPECIE, TipoEntidad.FACCION, TipoEntidad.PODER, TipoEntidad.DOCUMENTO)
    val ids = todas.map { it.id }.toSet()
    val raices = if (anidable) todas.filter { it.padreId.isBlank() || it.padreId !in ids } else todas

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(propio?.plural ?: tipo.plural, volver = { nav.atras() }, textoVolver = t("Mundo")) {
            if (propio != null) MenuPuntos(listOf(("!" + t("Eliminar este tipo")) to { a.repo.eliminarTipoPropio(propio.id); nav.atras() }))
            BotonIcono(Iconos.mas, t("Nueva")) {
                val e = nuevaFicha(pr, tipo, propio?.id.orEmpty(), categoria)
                a.repo.guardarEntidad(e)
                nav.ir(Ruta.Ficha(e.id))
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (pr.historias.size > 1) Chip(t("Solo en «{}»").replace("{}", pr.historia?.titulo.orEmpty()), elegido(soloHistoria)) { soloHistoria = !soloHistoria }
            val cats = (if (tipo == TipoEntidad.ESPECIE) PlantillasBase.CATEGORIAS_ESPECIE else emptyList()) + pr.entidades.filter { it.tipo == tipo }.map { it.categoria }.filter { it.isNotBlank() }
            if (cats.isNotEmpty()) {
                Chip(t("Todas"), elegido(categoria.isBlank())) { categoria = "" }
                cats.distinct().forEach { c -> Chip(c, elegido(categoria == c)) { categoria = c } }
            }
        }
        if (todas.isEmpty()) Vacio("Todavía no hay nada aquí. Toca + para crear la primera ficha.")
        else Text("Mantén presionado ≡ para ordenar a mano.", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(bottom = 4.dp))
        ListaReordenable(raices, { it.id }, { d, h -> a.repo.reordenarEntidades(raices.movido(d, h).map { it.id }) }) { e, asa, _ ->
            FilaEntidad(pr, e, asa = asa) { nav.ir(Ruta.Ficha(e.id)) }
            if (anidable) Descendientes(pr, e.id, todas, 1) { nav.ir(Ruta.Ficha(it)) }
        }
    }
}

@Composable
private fun Descendientes(pr: Proyecto, padre: String, todas: List<Entidad>, nivel: Int, abrir: (String) -> Unit) {
    if (nivel > 6) return
    todas.filter { it.padreId == padre }.forEach { h ->
        FilaEntidad(pr, h, sangria = nivel) { abrir(h.id) }
        Descendientes(pr, h.id, todas, nivel + 1, abrir)
    }
}

// =====================================================================
// Ficha (se guarda sola)
// =====================================================================

@Composable
fun PantallaFicha(nav: Navegador, entidadId: String) {
    val a = app()
    val p = nord
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val pr by a.repo.proyecto.collectAsState()
    val original = pr.entidad(entidadId) ?: run { Vacio("Esta ficha ya no existe."); return }
    var e by remember(entidadId) { mutableStateOf(original) }
    var dialogo by remember { mutableStateOf("") }
    var relacionCon by remember { mutableStateOf<Entidad?>(null) }
    var vinculoPropio by remember { mutableStateOf(false) }
    var nuevoHecho by remember { mutableStateOf("") }
    var cancionUrl by remember { mutableStateOf("") }
    var hechoAFicha by remember { mutableStateOf<String?>(null) }
    var confirmarBorrar by remember { mutableStateOf(false) }

    // Se guarda al dejar de escribir y, sin esperar, al salir de la ficha o de la app. Si la borraste, no vuelve.
    val repo = remember { a.repo }
    val enRepo = remember(entidadId) { mutableStateOf(original) }
    val guardar = remember(entidadId) {
        val f: () -> Unit = { if (e != enRepo.value && repo.actual.entidad(entidadId) != null) { enRepo.value = e; repo.guardarEntidad(e) } }
        f
    }
    LaunchedEffect(e) { if (e != original) { delay(450); guardar() } }
    // Lo que llega de fuera (sincronizar, un hecho de la Musa) se ve aquí; si no, la próxima letra lo pisaría.
    LaunchedEffect(original) { if (e == enRepo.value || e == original) { enRepo.value = original; e = original } }
    DisposableEffect(guardar) { EditorAbierto.pendientes.add(guardar); onDispose { EditorAbierto.pendientes.remove(guardar); guardar() } }
    val foto = rememberElegirImagen { b -> e = e.copy(imagen = a.repo.guardarImagen(b)) }
    val galeria = rememberElegirImagen { b -> e = e.copy(galeria = e.galeria + a.repo.guardarImagen(b)) }
    val hechos = pr.hechos.filter { it.entidadId == e.id && it.estado != EstadoHecho.DESCARTADO }
    val personaje = e.tipo == TipoEntidad.PERSONAJE
    // Recién creada: el cursor va al nombre y, si se sale sin poner nada, no queda.
    val recien = remember(entidadId) { original.nombre == "Sin nombre" }
    DisposableEffect(entidadId) { onDispose { if (recien && Ruta.Ficha(entidadId) !in nav.pila) { guardar(); repo.descartarSiVacia(entidadId) } } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { nav.atras() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.atras, null, tint = p.tenue, modifier = Modifier.size(16.dp))
                Text(pr.tiposPropios.firstOrNull { it.id == e.tipoPropio }?.plural ?: e.tipo.plural, style = Tipo.pequeno, color = p.tenue)
            }
            MenuPuntos(listOf(
                t("Usar una plantilla") to { dialogo = "plantilla" },
                t("Guardar como plantilla") to { a.repo.guardarPlantilla(Plantilla(Texto.nuevoId(), e.nombre, e.tipo, e.secciones.map { s -> s.copy(campos = s.campos.map { it.copy(valor = "", cita = "", escenaId = "") }) })); a.avisarYa("Plantilla guardada.") },
                t("Cambiar tipo") to { dialogo = "tipo" },
                ("!" + t("Eliminar ficha")) to { confirmarBorrar = true },
            ))
        }

        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(86.dp).clip(RoundedCornerShape(26.dp)).clickable { foto() }, contentAlignment = Alignment.Center) {
                if (e.imagen.isNotBlank()) ImagenArchivo(a.repo.archivo(e.imagen), Modifier.size(86.dp), lado = 400)
                else {
                    Box(Modifier.size(86.dp).background(Brush.linearGradient(listOf(colorDe(e, p).copy(alpha = 0.55f), colorDe(e, p).copy(alpha = 0.15f)))))
                    Icon(Iconos.imagen, t("Poner foto"), tint = p.texto.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Campo(if (e.nombre == "Sin nombre") "" else e.nombre, { e = e.copy(nombre = it, propuesta = false) }, t("Nombre"), Modifier.fillMaxWidth(), estilo = Tipo.subtitulo, alEntrar = recien)
                Spacer(Modifier.height(6.dp))
                Campo(e.alias.joinToString(", "), { e = e.copy(alias = it.split(',').map { s -> s.trim() }.filter { s -> s.isNotBlank() }) }, t("Otros nombres, separados por comas"), Modifier.fillMaxWidth(), estilo = Tipo.pequeno)
                if (e.propuesta) Row(Modifier.padding(top = 6.dp)) { Boton("Añadir al mundo", principal = true, pequeno = true) { e = e.copy(propuesta = false) } }
            }
        }
        if (personaje) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PlantillasBase.ROLES.forEach { r -> Chip(r, elegido(e.rol == r)) { e = e.copy(rol = if (e.rol == r) "" else r) } }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Color", style = Tipo.diminuto, color = p.tenue)
                COLORES_PERSONAJE.forEach { c ->
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Color(c.toInt())).then(if (e.color == c) Modifier.border(2.dp, p.texto, CircleShape) else Modifier.border(1.dp, p.borde, CircleShape)).clickable { e = e.copy(color = c) })
                }
            }
        }
        if (e.tipo == TipoEntidad.ESPECIE) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PlantillasBase.CATEGORIAS_ESPECIE.forEach { c -> Chip(c, elegido(e.categoria == c)) { e = e.copy(categoria = c) } }
        }
        Campo(e.descripcion, { e = e.copy(descripcion = it) }, t("Descripción"), Modifier.fillMaxWidth(), unaLinea = false)
        Spacer(Modifier.height(10.dp))

        Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            val etiquetaPadre = when (e.tipo) { TipoEntidad.LUGAR -> "Está dentro de"; TipoEntidad.ESPECIE -> "Subespecie de"; TipoEntidad.PERSONAJE -> "Vive en"; else -> "Forma parte de" }
            FilaIr(Iconos.lugar, t(etiquetaPadre), pr.entidad(e.padreId)?.nombre ?: t("Nada")) { dialogo = "padre" }
            if (e.tipo == TipoEntidad.OBJETO) FilaIr(Iconos.persona, t("Lo tiene"), pr.entidad(e.duenoId)?.nombre ?: t("Nadie")) { dialogo = "dueno" }
            if (pr.historias.size > 1) FilaIr(Iconos.libro, t("Aparece en"), if (e.historias.isEmpty()) t("Todas las historias") else pr.historias.filter { it.id in e.historias }.joinToString { it.titulo }) { dialogo = "historias" }
            if (personaje) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.regla, null, tint = p.acento, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(11.dp))
                Text("Estatura (cm)", style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
                Campo(if (e.estatura > 0) e.estatura.toInt().toString() else "", { v -> e = e.copy(estatura = v.filter { it.isDigit() }.take(4).toDoubleOrNull() ?: 0.0) }, "170", Modifier.width(90.dp))
            }
        }

        if (e.tipo == TipoEntidad.SISTEMA || e.tipo == TipoEntidad.PODER || e.reglas.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Etiqueta(t("Reglas"), Modifier.padding(bottom = 4.dp))
            Campo(e.reglas.joinToString("\n"), { e = e.copy(reglas = it.split('\n')) }, t("Una regla por línea"), Modifier.fillMaxWidth(), unaLinea = false)
        }

        // Secciones y campos propios (se ordenan arrastrando; las plantillas conservan el orden).
        Spacer(Modifier.height(14.dp))
        ListaReordenable(e.secciones.withIndex().toList(), { it.index }, { d, h -> e = e.copy(secciones = e.secciones.movido(d, h)) }) { (si, s), asa, _ ->
            fun cambiar(n: Seccion) { e = e.copy(secciones = e.secciones.toMutableList().also { it[si] = n }) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Asa(asa)
                Campo(s.titulo, { cambiar(s.copy(titulo = it)) }, t("Sección"), Modifier.weight(1f), estilo = Tipo.etiqueta)
                MenuPuntos(listOf(
                    t("Añadir campo") to { cambiar(s.copy(campos = s.campos + CampoFicha(""))) },
                    ("!" + t("Quitar sección")) to { e = e.copy(secciones = e.secciones.filterIndexed { i, _ -> i != si }) },
                ))
            }
            ListaReordenable(s.campos.withIndex().toList(), { it.index }, { d, h -> cambiar(s.copy(campos = s.campos.movido(d, h))) }) { (ci, c), asaC, _ ->
                fun cambiarC(n: CampoFicha?) { cambiar(s.copy(campos = s.campos.toMutableList().also { if (n == null) it.removeAt(ci) else it[ci] = n })) }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Asa(asaC)
                    if (s.titulo != "Frases") { Campo(c.etiqueta, { cambiarC(c.copy(etiqueta = it)) }, t("Campo"), Modifier.width(110.dp), estilo = Tipo.pequeno); Spacer(Modifier.width(6.dp)) }
                    Column(Modifier.weight(1f)) {
                        Campo(c.valor, { cambiarC(c.copy(valor = it)) }, if (s.titulo == "Frases") t("«Una frase suya»") else "…", Modifier.fillMaxWidth(), estilo = Tipo.pequeno, unaLinea = false)
                        if (c.escenaId.isNotBlank()) Text("${t("de")} ${pr.codigo(c.escenaId)}", style = Tipo.diminuto, color = p.acento, traducir = false, modifier = Modifier.clickable { nav.ir(Ruta.Editor(c.escenaId)) })
                    }
                    Icon(Iconos.basura, t("Quitar"), tint = p.tenue, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { cambiarC(null) }.padding(6.dp))
                }
            }
            Anadir(t("campo"), Modifier.padding(start = 30.dp, top = 2.dp)) { cambiar(s.copy(campos = s.campos + CampoFicha(""))) }
        }
        Anadir(t("Sección nueva"), Modifier.padding(vertical = 10.dp)) { e = e.copy(secciones = e.secciones + Seccion(t("Sección nueva"), listOf(CampoFicha("")))) }

        // Frases sacadas del manuscrito, sin IA: lo que este personaje dice.
        if (personaje) {
            val frases by produceState(emptyList<Pair<String, String>>(), pr.capitulos, e.id) {
                value = withContext(Dispatchers.IO) {
                    Dialogos.frasesDe(e.id, pr.escenasOrdenadas().map { it.third.id to a.repo.texto(it.third.id) }, pr.personajes(), { id -> pr.escena(id)?.dialogos.orEmpty() }).take(12)
                }
            }
            if (frases.isNotEmpty()) {
                Etiqueta(t("Lo que dice en tu historia"), Modifier.padding(top = 6.dp, bottom = 4.dp))
                frases.forEach { (eid, f) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextoPropio("«$f»", style = Tipo.pequeno.copy(fontStyle = FontStyle.Italic), color = p.texto2, modifier = Modifier.weight(1f))
                        Text(pr.codigo(eid), style = Tipo.diminuto, color = p.tenue, traducir = false)
                        Icon(Iconos.mas, t("A la ficha"), tint = p.acento, modifier = Modifier.size(28.dp).clip(CircleShape).clickable {
                            val campo = CampoFicha("", f, f, eid)
                            e = e.copy(secciones = if (e.secciones.any { it.titulo == "Frases" }) e.secciones.map { s -> if (s.titulo == "Frases") s.copy(campos = s.campos + campo) else s } else e.secciones + Seccion("Frases", listOf(campo)))
                        }.padding(6.dp))
                    }
                }
            }
        }

        Etiqueta(t("Galería"), Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            e.galeria.forEach { g ->
                Box {
                    ImagenArchivo(a.repo.archivo(g), Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)), lado = 300)
                    Icon(Iconos.basura, t("Quitar"), tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape).background(Color(0x66000000)).clickable { e = e.copy(galeria = e.galeria - g) }.padding(4.dp))
                }
            }
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(p.control).clickable { galeria() }, contentAlignment = Alignment.Center) {
                Icon(Iconos.mas, t("Añadir imagen"), tint = p.tenue)
            }
        }

        Etiqueta(t("Relaciones"), Modifier.padding(top = 16.dp, bottom = 4.dp))
        pr.relacionesDe(e.id).forEach { r ->
            val otro = pr.entidad(if (r.a == e.id) r.b else r.a) ?: return@forEach
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.ir(Ruta.Ficha(otro.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniaturaFicha(pr, otro, 30.dp)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    TextoPropio(otro.nombre, style = Tipo.fuerte, color = p.texto)
                    // Siempre dicho desde esta ficha: «Hijo o hija de Ilse», no «Ilse: padre o madre de Kaelen».
                    val alReves = VINCULOS_AL_REVES[r.tipo]
                    TextoPropio(
                        if (r.a == e.id) (if (vinculoConSentido(r.tipo)) "${t(r.tipo)} ${otro.nombre}" else t(r.tipo)) else if (alReves != null) "${t(alReves)} ${otro.nombre}" else if (vinculoConSentido(r.tipo)) "${otro.nombre}: ${t(r.tipo).lowercase()} ${e.nombre}" else t(r.tipo),
                        style = Tipo.diminuto, color = p.tenue,
                    )
                }
                if (vinculoConSentido(r.tipo)) Icon(Iconos.sincronizar, t("Dar la vuelta"), tint = p.tenue, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { a.repo.voltearRelacion(r.id) }.padding(7.dp))
                Icon(Iconos.basura, t("Quitar"), tint = p.tenue, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { a.repo.eliminarRelacion(r.id) }.padding(6.dp))
            }
        }
        Anadir(t("Relación"), Modifier.padding(vertical = 6.dp)) { dialogo = "relacion" }

        Etiqueta(t("Canciones"), Modifier.padding(top = 12.dp, bottom = 4.dp))
        e.canciones.forEach { c ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { abrirEnlace(ctx, c.url) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (c.portada.isNotBlank()) ImagenRed(c.portada, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))) else CuadroIcono(Iconos.musica, p.morado, 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    TextoPropio(c.titulo.ifBlank { c.url }, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                    TextoPropio(listOf(c.autor, Musica.plataforma(c.url)).filter { it.isNotBlank() }.joinToString(" · "), style = Tipo.diminuto, color = p.tenue, maxLines = 1)
                }
                Icon(Iconos.basura, t("Quitar"), tint = p.tenue, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { e = e.copy(canciones = e.canciones - c) }.padding(6.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Campo(cancionUrl, { cancionUrl = it }, t("Enlace de Spotify, YouTube o Apple Music"), Modifier.weight(1f), estilo = Tipo.pequeno)
            Spacer(Modifier.width(8.dp))
            BotonIcono(Iconos.mas, t("Añadir")) {
                val url = cancionUrl.trim()
                if (url.startsWith("http")) alcance.launch {
                    cancionUrl = ""
                    val c = if (pr.ajustes.internet) Musica.datos(url) else Cancion(url)
                    e = e.copy(canciones = e.canciones + c)
                }
            }
        }

        val hijos = pr.hijosDe(e.id) + pr.entidades.filter { it.duenoId == e.id }
        if (hijos.isNotEmpty()) {
            Etiqueta(if (e.tipo == TipoEntidad.LUGAR) t("Lugares dentro") else t("Relacionado"), Modifier.padding(top = 14.dp, bottom = 4.dp))
            hijos.forEach { h -> FilaEntidad(pr, h) { nav.ir(Ruta.Ficha(h.id)) } }
        }

        val escenas by produceState(emptyList<Triple<String, com.saerling.codice.datos.Capitulo, com.saerling.codice.datos.Escena>>(), pr.capitulos, e.nombres) {
            value = withContext(Dispatchers.IO) { pr.escenasOrdenadas().filter { (_, _, es) -> e.nombres.any { n -> n.length > 2 && a.repo.texto(es.id).contains(n, ignoreCase = true) } } }
        }
        if (escenas.isNotEmpty()) {
            Etiqueta(t("Aparece en"), Modifier.padding(top = 14.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                escenas.take(20).forEach { (cod, _, es) -> Chip(cod, TonoChip.ACENTO) { nav.ir(Ruta.Editor(es.id)) } }
            }
        }

        if (!pr.ajustes.iaApagada || hechos.isNotEmpty()) {
            Etiqueta(t("Hechos canónicos"), Modifier.padding(top = 14.dp, bottom = 4.dp))
            if (hechos.isEmpty()) Text("Sin hechos todavía. La Musa los extrae al revisar escenas.", style = Tipo.pequeno, color = p.tenue)
            hechos.forEach { h ->
                val propuesto = h.estado == EstadoHecho.PROPUESTO
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(if (propuesto) p.acento.copy(alpha = 0.09f) else Color.Transparent).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (propuesto) Iconos.chispa else Iconos.ok, null, tint = if (propuesto) p.acento else p.verde, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        TextoPropio(h.texto, style = Tipo.cuerpo, color = p.texto)
                        val origen = listOfNotNull(h.escenaId.takeIf { it.isNotBlank() }?.let { pr.codigo(it) }, if (propuesto) t("propuesto por la Musa") else if (h.estado == EstadoHecho.INTENCIONAL) t("intencional") else null).joinToString(" · ")
                        if (origen.isNotBlank()) TextoPropio(origen, style = Tipo.diminuto, color = p.tenue)
                    }
                    Chip(t("A la ficha"), TonoChip.ACENTO) { hechoAFicha = h.id }
                    Spacer(Modifier.width(4.dp))
                    if (propuesto) { Boton("Confirmar", principal = true, pequeno = true) { a.repo.estadoHecho(h.id, EstadoHecho.CONFIRMADO) }; Spacer(Modifier.width(4.dp)) }
                    Icon(Iconos.basura, t("Descartar"), tint = p.tenue, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(12.dp)).clickable { a.repo.estadoHecho(h.id, EstadoHecho.DESCARTADO) }.padding(6.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Campo(nuevoHecho, { nuevoHecho = it }, t("Añadir un hecho"), Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                BotonIcono(Iconos.mas, t("Añadir")) { if (nuevoHecho.isNotBlank()) { a.repo.nuevoHecho(e.id, nuevoHecho.trim()); nuevoHecho = "" } }
            }
        }
    }

    val otras = pr.entidades.filter { it.id != e.id && !it.propuesta }
    when (dialogo) {
        "padre" -> DialogoElegir(t("Elegir"), listOf<Entidad?>(null) + otras.filter { it.tipo == e.tipo || e.tipo == TipoEntidad.PERSONAJE && it.tipo == TipoEntidad.LUGAR }, { it?.nombre ?: t("Nada") }, { dialogo = "" }) { o -> e = e.copy(padreId = o?.id.orEmpty()); dialogo = "" }
        "dueno" -> DialogoElegir(t("¿Quién lo tiene?"), listOf<Entidad?>(null) + otras.filter { it.tipo == TipoEntidad.PERSONAJE || it.tipo == TipoEntidad.FACCION }, { it?.nombre ?: t("Nadie") }, { dialogo = "" }) { o -> e = e.copy(duenoId = o?.id.orEmpty()); dialogo = "" }
        "historias" -> DialogoElegir(t("¿En qué historias aparece?"), listOf<Historia?>(null) + pr.historias, { h -> if (h == null) t("En todas") else (if (h.id in e.historias) "✓ " else "") + h.titulo }, { dialogo = "" }) { h ->
            e = if (h == null) e.copy(historias = emptyList()) else e.copy(historias = if (h.id in e.historias) e.historias - h.id else e.historias + h.id)
        }
        "tipo" -> DialogoElegir(t("Tipo de ficha"), TipoEntidad.entries.filter { it != TipoEntidad.PROPIO }.map { it.name to t(it.etiqueta) } + pr.tiposPropios.map { "P:" + it.id to it.nombre }, { it.second }, { dialogo = "" }) { (k, _) ->
            e = if (k.startsWith("P:")) e.copy(tipo = TipoEntidad.PROPIO, tipoPropio = k.removePrefix("P:")) else e.copy(tipo = TipoEntidad.valueOf(k), tipoPropio = "")
            dialogo = ""
        }
        "plantilla" -> DialogoElegir(t("Usar una plantilla"), pr.plantillas.filter { it.tipo == e.tipo } + Plantilla("base", t("Plantilla básica"), e.tipo, PlantillasBase.para(e.tipo)), { it.nombre }, { dialogo = "" }) { pl ->
            // Conserva lo ya escrito y añade, en el orden de la plantilla, lo que falte.
            val actuales = e.secciones.associateBy { it.titulo }
            val fusion = pl.secciones.map { s -> actuales[s.titulo]?.let { a0 -> a0.copy(campos = a0.campos + s.campos.filter { c -> a0.campos.none { it.etiqueta == c.etiqueta } }) } ?: s } +
                e.secciones.filter { s -> pl.secciones.none { it.titulo == s.titulo } }
            e = e.copy(secciones = fusion)
            dialogo = ""
        }
        "relacion" -> DialogoElegir(t("¿Con quién?"), otras, { it.nombre }, { dialogo = "" }) { o -> relacionCon = o; dialogo = "" }
    }
    relacionCon?.let { o ->
        if (vinculoPropio) DialogoTexto(t("Nuevo tipo de vínculo"), "", { relacionCon = null; vinculoPropio = false }, marcador = t("Maestro de, Guardián de…")) { tipo ->
            a.repo.nuevoTipoVinculo(tipo)
            a.repo.guardarRelacion(Relacion(Texto.nuevoId(), e.id, o.id, tipo))
            relacionCon = null; vinculoPropio = false
        } else DialogoElegir("${e.nombre} → ${o.nombre}", pr.tiposDeVinculo() + "+", { if (it == "+") t("Crear tipo de vínculo…") else t(it) }, { relacionCon = null }) { tipo ->
            if (tipo == "+") vinculoPropio = true
            else { a.repo.guardarRelacion(Relacion(Texto.nuevoId(), e.id, o.id, tipo)); relacionCon = null }
        }
    }
    hechoAFicha?.let { hid ->
        DialogoElegir(t("¿En qué sección?"), (e.secciones.map { it.titulo } + "Datos").distinct(), { it }, { hechoAFicha = null }) { sec ->
            guardar()
            a.repo.hechoAFicha(hid, sec, "")
            a.repo.actual.entidad(e.id)?.let { enRepo.value = it; e = it }
            hechoAFicha = null
        }
    }
    if (confirmarBorrar) DialogoConfirmar(t("¿Eliminar «{}»?").replace("{}", e.nombre), t("Va a la papelera con sus hechos y relaciones. Puedes recuperarla durante 30 días."), t("Eliminar"), { confirmarBorrar = false }) {
        a.repo.eliminarEntidad(e.id)
        nav.atras()
    }
}
