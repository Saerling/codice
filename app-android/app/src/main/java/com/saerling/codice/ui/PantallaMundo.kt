package com.saerling.codice.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.util.Texto

fun iconoDe(t: TipoEntidad): ImageVector = when (t) {
    TipoEntidad.PERSONAJE -> Iconos.persona
    TipoEntidad.LUGAR -> Iconos.lugar
    TipoEntidad.SISTEMA -> Iconos.capas
    TipoEntidad.FACCION -> Iconos.bandera
    TipoEntidad.OBJETO -> Iconos.gema
    TipoEntidad.TERMINO -> Iconos.lineas
}

@Composable
fun PantallaMundo(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var consulta by remember { mutableStateOf("") }
    val visibles = pr.entidades.filter { !it.propuesta }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp)) {
        Encabezado("Mundo") {
            BotonIcono(Iconos.mas, "Nueva ficha") {
                val e = Entidad(Texto.nuevoId(), "Sin nombre", TipoEntidad.PERSONAJE)
                a.repo.guardarEntidad(e)
                nav.ir(Ruta.Ficha(e.id))
            }
        }
        Campo(consulta, { consulta = it }, "Buscar en tu mundo", Modifier.fillMaxWidth(), icono = Iconos.buscar)
        Spacer(Modifier.height(12.dp))

        if (consulta.isNotBlank()) {
            val q = Texto.normalizar(consulta)
            val hallados = pr.entidades.filter { e ->
                (e.nombres + e.descripcion + e.reglas).any { Texto.normalizar(it).contains(q) } ||
                    pr.hechos.any { it.entidadId == e.id && Texto.normalizar(it.texto).contains(q) }
            }
            if (hallados.isEmpty()) Vacio("Nada con «$consulta». Pregúntale a la Musa: busca también dentro del manuscrito.")
            hallados.forEach { FilaEntidad(it) { nav.ir(Ruta.Ficha(it.id)) } }
            return@Column
        }

        // Categorías
        val tipos = TipoEntidad.entries
        tipos.chunked(3).forEach { fila ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { t ->
                    Tarjeta(Modifier.weight(1f), relleno = PaddingValues(10.dp), alPulsar = { nav.ir(Ruta.ListaMundo(t.name)) }) {
                        Icon(iconoDe(t), null, tint = p.acento, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.height(7.dp))
                        Text(t.plural, style = Tipo.pequeno, color = p.texto)
                        Text("${visibles.count { it.tipo == t }}", style = Tipo.diminuto, color = p.tenue)
                    }
                }
            }
        }
        Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(12.dp), alPulsar = { nav.ir(Ruta.LineaTiempo) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.tiempo, null, tint = p.acento, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text("Línea de tiempo", style = Tipo.fuerte, color = p.texto, modifier = Modifier.weight(1f))
                Text("${pr.eventos.size} eventos", style = Tipo.diminuto, color = p.tenue)
                Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
            }
        }

        // Propuestas de la Musa
        val propuestas = pr.entidades.filter { it.propuesta }
        if (propuestas.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Etiqueta("Detectado por la Musa", Modifier.weight(1f))
                Text("Añadir todo", style = Tipo.diminuto, color = p.acento, modifier = Modifier.clickable { propuestas.forEach { a.repo.aceptarPropuesta(it.id) } })
            }
            propuestas.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CuadroIcono(iconoDe(e.tipo), p.acento, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.nombre, style = Tipo.fuerte, color = p.texto)
                        Text("${e.tipo.etiqueta} · ${e.descripcion}" + if (e.origen.isNotBlank()) " · ${pr.codigo(e.origen)}" else "", style = Tipo.diminuto, color = p.tenue, maxLines = 2)
                    }
                    Boton("Crear", pequeno = true) { a.repo.aceptarPropuesta(e.id) }
                    Spacer(Modifier.width(6.dp))
                    Icon(Iconos.basura, "Descartar", tint = p.tenue, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).clickable { a.repo.eliminarEntidad(e.id) }.padding(6.dp))
                }
            }
        }

        // Sistemas de magia
        val sistemas = visibles.filter { it.tipo == TipoEntidad.SISTEMA }
        if (sistemas.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Tarjeta(Modifier.fillMaxWidth()) {
                Etiqueta("Sistemas del mundo", Modifier.padding(bottom = 4.dp))
                val colores = listOf(p.acento, p.verde, p.morado, p.amarillo, p.naranja)
                sistemas.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().clickable { nav.ir(Ruta.Ficha(s.id)) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(colores[i % colores.size]))
                        Spacer(Modifier.width(10.dp))
                        Text(s.nombre, style = Tipo.fuerte, color = p.texto, modifier = Modifier.width(80.dp), maxLines = 1)
                        Text(s.descripcion, style = Tipo.pequeno, color = p.tenue, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("${s.reglas.size} reglas", style = Tipo.diminuto, color = p.tenue)
                    }
                }
                val huecos = pr.avisosAbiertos.filter { it.tipo == com.saerling.codice.datos.TipoAviso.HUECO }
                huecos.take(2).forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(11.dp)).background(p.amarillo.copy(alpha = 0.1f))
                            .clickable { nav.ir(Ruta.Editor(h.escenaId)) }.padding(10.dp),
                    ) {
                        Icon(Iconos.alerta, null, tint = p.amarillo, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(h.mensaje, style = Tipo.pequeno, color = p.texto2)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaEntidad(e: Entidad, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(iconoDe(e.tipo), p.acento, 32.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(e.nombre, style = Tipo.fuerte, color = p.texto)
            Text(e.descripcion.ifBlank { e.tipo.etiqueta }, style = Tipo.diminuto, color = p.tenue, maxLines = 1)
        }
        if (e.propuesta) Chip("propuesta", TonoChip.ACENTO)
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun PantallaListaMundo(nav: Navegador, tipoNombre: String) {
    val a = app()
    val tipo = TipoEntidad.entries.firstOrNull { it.name == tipoNombre } ?: TipoEntidad.PERSONAJE
    val pr by a.repo.proyecto.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp)) {
        Encabezado(tipo.plural, volver = { nav.atras() }, textoVolver = "Mundo") {
            BotonIcono(Iconos.mas, "Nueva") {
                val e = Entidad(Texto.nuevoId(), "Sin nombre", tipo)
                a.repo.guardarEntidad(e)
                nav.ir(Ruta.Ficha(e.id))
            }
        }
        val lista = pr.entidades.filter { it.tipo == tipo }.sortedBy { it.nombre }
        if (lista.isEmpty()) Vacio("Todavía no hay ${tipo.plural.lowercase()}. La Musa los propone cuando aparecen en tus escenas.")
        lista.forEach { FilaEntidad(it) { nav.ir(Ruta.Ficha(it.id)) } }
    }
}

@Composable
fun PantallaFicha(nav: Navegador, entidadId: String) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val e = pr.entidad(entidadId) ?: run { Vacio("Esta ficha ya no existe."); return }
    var editando by remember(entidadId) { mutableStateOf(e.nombre == "Sin nombre") }
    var nombre by remember(entidadId) { mutableStateOf(e.nombre) }
    var descripcion by remember(entidadId) { mutableStateOf(e.descripcion) }
    var alias by remember(entidadId) { mutableStateOf(e.alias.joinToString(", ")) }
    var reglas by remember(entidadId) { mutableStateOf(e.reglas.joinToString("\n")) }
    var tipo by remember(entidadId) { mutableStateOf(e.tipo) }
    var nuevoHecho by remember { mutableStateOf("") }
    val hechos = pr.hechos.filter { it.entidadId == e.id && it.estado != EstadoHecho.DESCARTADO }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 110.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { nav.atras() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.atras, null, tint = p.tenue, modifier = Modifier.size(16.dp))
                Text(e.tipo.plural, style = Tipo.pequeno, color = p.tenue)
            }
            Text(if (editando) "Guardar" else "Editar", style = Tipo.fuerte, color = p.acento, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                if (editando) {
                    a.repo.guardarEntidad(
                        e.copy(
                            nombre = nombre.ifBlank { e.nombre }, descripcion = descripcion, tipo = tipo, propuesta = false,
                            alias = alias.split(',').map { it.trim() }.filter { it.isNotBlank() },
                            reglas = reglas.split('\n').map { it.trim() }.filter { it.isNotBlank() },
                        ),
                    )
                }
                editando = !editando
            }.padding(6.dp))
        }

        if (editando) {
            Spacer(Modifier.height(10.dp))
            Campo(nombre, { nombre = it }, "Nombre", Modifier.fillMaxWidth(), estilo = Tipo.subtitulo)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TipoEntidad.entries.take(3).forEach { t -> Chip(t.etiqueta, if (t == tipo) TonoChip.ACENTO else TonoChip.NEUTRO) { tipo = t } }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TipoEntidad.entries.drop(3).forEach { t -> Chip(t.etiqueta, if (t == tipo) TonoChip.ACENTO else TonoChip.NEUTRO) { tipo = t } }
            }
            Spacer(Modifier.height(8.dp))
            Campo(descripcion, { descripcion = it }, "Descripción", Modifier.fillMaxWidth(), unaLinea = false)
            Spacer(Modifier.height(8.dp))
            Campo(alias, { alias = it }, "Otros nombres, separados por comas", Modifier.fillMaxWidth())
            if (tipo == TipoEntidad.SISTEMA) {
                Spacer(Modifier.height(8.dp))
                Campo(reglas, { reglas = it }, "Reglas, una por línea", Modifier.fillMaxWidth(), unaLinea = false)
            }
            Spacer(Modifier.height(14.dp))
            Text("Eliminar ficha", style = Tipo.pequeno, color = p.rojo, modifier = Modifier.clickable { a.repo.eliminarEntidad(e.id); nav.atras() })
            return@Column
        }

        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp).clip(RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.acento3, p.fondo))), contentAlignment = Alignment.Center) {
                Text(e.nombre.take(1), style = Tipo.titulo.copy(fontFamily = Literata), color = p.texto)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(e.nombre, style = Tipo.titulo.copy(fontSize = Tipo.titulo.fontSize * 0.9f), color = p.texto)
                Text(e.tipo.etiqueta + if (e.alias.isNotEmpty()) " · también: ${e.alias.joinToString()}" else "", style = Tipo.pequeno, color = p.tenue)
                if (e.propuesta) Row(Modifier.padding(top = 6.dp)) { Boton("Añadir al mundo", principal = true, pequeno = true) { a.repo.aceptarPropuesta(e.id) } }
            }
        }
        if (e.descripcion.isNotBlank()) Text(e.descripcion, style = Tipo.cuerpo, color = p.texto2, modifier = Modifier.padding(bottom = 12.dp))

        if (e.reglas.isNotEmpty()) {
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Etiqueta("Reglas", Modifier.padding(bottom = 6.dp))
                e.reglas.forEachIndexed { i, r -> Text("${i + 1}. $r", style = Tipo.cuerpo, color = p.texto2, modifier = Modifier.padding(vertical = 3.dp)) }
            }
        }

        val escenas = pr.escenasOrdenadas().filter { (_, _, es) -> e.nombres.any { n -> n.length > 2 && a.repo.texto(es.id).contains(n, ignoreCase = true) } }
        if (escenas.isNotEmpty()) {
            Tarjeta(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Etiqueta("Aparece en", Modifier.padding(bottom = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    escenas.take(6).forEach { (cod, _, es) -> Chip(cod, TonoChip.ACENTO) { nav.ir(Ruta.Editor(es.id)) } }
                    if (escenas.size > 6) Chip("+${escenas.size - 6}")
                }
            }
        }

        Etiqueta("Hechos canónicos", Modifier.padding(bottom = 4.dp))
        if (hechos.isEmpty()) Text("Sin hechos todavía. La Musa los extrae al revisar escenas.", style = Tipo.pequeno, color = p.tenue)
        hechos.forEach { h ->
            val propuesto = h.estado == EstadoHecho.PROPUESTO
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(11.dp))
                    .background(if (propuesto) p.acento.copy(alpha = 0.09f) else p.fondo).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (propuesto) Iconos.chispa else Iconos.ok, null, tint = if (propuesto) p.acento else p.verde, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(h.texto, style = Tipo.cuerpo, color = p.texto)
                    val origen = listOfNotNull(
                        h.escenaId.takeIf { it.isNotBlank() }?.let { pr.codigo(it) },
                        if (propuesto) "propuesto por la Musa" else if (h.estado == EstadoHecho.INTENCIONAL) "intencional" else null,
                    ).joinToString(" · ")
                    if (origen.isNotBlank()) Text(origen, style = Tipo.diminuto, color = p.tenue)
                }
                if (propuesto) {
                    Boton("Confirmar", principal = true, pequeno = true) { a.repo.estadoHecho(h.id, EstadoHecho.CONFIRMADO) }
                    Spacer(Modifier.width(4.dp))
                }
                Icon(Iconos.basura, "Descartar", tint = p.tenue, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).clickable { a.repo.estadoHecho(h.id, EstadoHecho.DESCARTADO) }.padding(6.dp))
            }
        }
        val propuestos = hechos.filter { it.estado == EstadoHecho.PROPUESTO }
        if (propuestos.size > 1) {
            Text("Confirmar todos (${propuestos.size})", style = Tipo.pequeno, color = p.acento, modifier = Modifier.padding(vertical = 6.dp).clickable { propuestos.forEach { a.repo.estadoHecho(it.id, EstadoHecho.CONFIRMADO) } })
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Campo(nuevoHecho, { nuevoHecho = it }, "Añadir un hecho", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            BotonIcono(Iconos.mas, "Añadir") {
                if (nuevoHecho.isNotBlank()) { a.repo.nuevoHecho(e.id, nuevoHecho.trim()); nuevoHecho = "" }
            }
        }
    }
}
