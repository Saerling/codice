package com.saerling.codice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.estilo.Menciones
import com.saerling.codice.util.Busqueda
import com.saerling.codice.util.Texto

/** Buscar y reemplazar: una franja sobre el texto, que nunca lo tapa. */
@Composable
internal fun BarraBuscar(
    consulta: String, alConsulta: (String) -> Unit,
    nuevo: String, alNuevo: (String) -> Unit,
    op: Busqueda.Opciones, alOp: (Busqueda.Opciones) -> Unit,
    cual: Int, cuantos: Int,
    alAnterior: () -> Unit, alSiguiente: () -> Unit,
    alCambiar: () -> Unit, alCambiarTodo: () -> Unit,
    alLibro: () -> Unit, alCerrar: () -> Unit,
) {
    val p = nord
    val foco = remember { FocusRequester() }
    var cambiando by remember { mutableStateOf(nuevo.isNotEmpty()) }
    LaunchedEffect(Unit) { if (consulta.isEmpty()) runCatching { foco.requestFocus() } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Campo(consulta, alConsulta, t("Buscar en la escena"), Modifier.weight(1f), icono = Iconos.buscar, foco = foco, alTerminar = alSiguiente)
            Spacer(Modifier.width(6.dp))
            if (consulta.isNotEmpty()) Text(if (cuantos == 0) "0" else if (cual >= 0) "${cual + 1}/$cuantos" else "$cuantos", style = Tipo.pequeno, color = if (cuantos == 0) p.rojo else p.texto2, traducir = false)
            // Sin quedarse con el teclado: Intro sigue buscando desde el campo.
            Row(Modifier.sinFoco()) {
                Tecla(Iconos.arriba, t("Anterior"), cuantos > 0, alAnterior)
                Tecla(Iconos.abajo, t("Siguiente"), cuantos > 0, alSiguiente)
                Tecla(Iconos.cerrar, t("Cerrar"), true, alCerrar)
            }
        }
        if (cambiando) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Campo(nuevo, alNuevo, t("Cambiar por"), Modifier.weight(1f), icono = Iconos.pluma)
            Boton(if (nuevo.isEmpty()) "Quitar" else "Cambiar", pequeno = true, habilitado = cuantos > 0, alPulsar = alCambiar)
            Boton("Todo", principal = nuevo.isNotEmpty(), pequeno = true, habilitado = cuantos > 0, alPulsar = alCambiarTodo)
        }
        FilaDeChips(espacio = 6.dp) {
            Chip(t("Reemplazar"), elegido(cambiando)) { cambiando = !cambiando }
            Chip(t("En todo el libro"), icono = Iconos.libro, alPulsar = alLibro)
            OpcionesBusqueda(op, alOp)
        }
    }
}

@Composable
internal fun OpcionesBusqueda(op: Busqueda.Opciones, alOp: (Busqueda.Opciones) -> Unit) {
    Chip(t("Palabra entera"), elegido(op.entera)) { alOp(op.copy(entera = !op.entera)) }
    Chip(t("Mayúsculas"), elegido(op.mayusculas)) { alOp(op.copy(mayusculas = !op.mayusculas)) }
    Chip(t("Sin mirar tildes"), elegido(op.sinTildes)) { alOp(op.copy(sinTildes = !op.sinTildes)) }
}

@Composable
internal fun Tecla(icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, activa: Boolean, alPulsar: () -> Unit) {
    val p = nord
    Pista(descripcion) {
        Box(Modifier.toque(habilitado = activa, alPulsar = alPulsar).size(40.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            Icon(icono, descripcion, tint = if (activa) p.texto else p.tenue.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
        }
    }
}

/** Lo que [PanelFicha] tiene abierto: nada, la lista o una ficha. */
internal const val LISTA_FICHAS = "*"

/**
 * Una ficha encima de la escena, sin salir de ella: se sigue viendo y escribiendo el texto debajo.
 * [abierta] es el id de la ficha, [LISTA_FICHAS] para elegir una, o vacío.
 */
@Composable
internal fun PanelFicha(pr: Proyecto, texto: String, abierta: String, arriba: Int, alAbrir: (String) -> Unit, alCompleta: (String) -> Unit) {
    val visible = pr.entidad(abierta) != null || abierta == LISTA_FICHAS
    // Mientras se cierra sigue mostrando lo último.
    var ultima by remember { mutableStateOf("") }
    if (visible && ultima != abierta) ultima = abierta
    PanelSobre(visible, arriba, { alAbrir("") }) {
        val f = pr.entidad(ultima)
        if (f == null) ListaFichas(pr, texto, alAbrir) else FichaBreve(pr, f, alAbrir, alCompleta)
    }
}

/** Una tarjeta que baja desde arriba y flota sobre la escena, sin taparla ni quitar el teclado. */
@Composable
internal fun PanelSobre(visible: Boolean, arriba: Int, alCerrar: () -> Unit, contenido: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val p = nord
    BackHandler(enabled = visible, onBack = alCerrar)
    Box(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = arriba.dp)) {
            val alto = maxHeight * 0.56f
            val origen = TransformOrigin(0.9f, 0f)
            AnimatedVisibility(
                visible, modifier = Modifier.align(Alignment.TopEnd),
                enter = scaleIn(spring(0.72f, 420f), 0.6f, origen) + fadeIn(), exit = scaleOut(tween(160), 0.8f, origen) + fadeOut(tween(140)),
            ) {
                Column(
                    Modifier.widthIn(max = 400.dp).fillMaxWidth().heightIn(max = alto).shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x33000000), spotColor = Color(0x40000000))
                        .clip(RoundedCornerShape(28.dp)).background(p.solido).clickable(enabled = false) {},
                    content = contenido,
                )
            }
        }
    }
}

@Composable
private fun ListaFichas(pr: Proyecto, texto: String, alAbrir: (String) -> Unit) {
    val p = nord
    var consulta by remember { mutableStateOf("") }
    val todas = remember(pr.entidades) { pr.entidades.filter { !it.propuesta } }
    val aqui = remember(todas) { Menciones.en(texto, todas) }
    val q = Texto.normalizar(consulta)
    val lista = (aqui + todas.filter { it !in aqui }).filter { e -> q.isBlank() || e.nombres.any { Texto.normalizar(it).contains(q) } }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Campo(consulta, { consulta = it }, t("Buscar en tu mundo"), Modifier.weight(1f), icono = Iconos.buscar)
        Tecla(Iconos.cerrar, t("Cerrar"), true) { alAbrir("") }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
        if (lista.isEmpty()) Text("Nada con ese nombre.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(vertical = 12.dp))
        lista.take(60).forEachIndexed { i, e ->
            if (q.isBlank() && aqui.isNotEmpty() && (i == 0 || i == aqui.size)) Text(if (i == 0) "En esta escena" else "Las demás", style = Tipo.pestana, color = p.texto, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { alAbrir(e.id) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniaturaFicha(pr, e, 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    TextoPropio(e.nombre, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                    TextoPropio(e.rol.ifBlank { t(e.tipo.etiqueta) }, style = Tipo.diminuto, color = p.tenue, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun FichaBreve(pr: Proyecto, e: Entidad, alAbrir: (String) -> Unit, alCompleta: (String) -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniaturaFicha(pr, e, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            TextoPropio(e.nombre, style = Tipo.subtitulo, color = p.texto, maxLines = 1)
            TextoPropio(listOf(t(e.rol.ifBlank { e.tipo.etiqueta }), e.categoria, e.alias.joinToString()).filter { it.isNotBlank() }.joinToString(" · "), style = Tipo.pequeno, color = p.tenue, maxLines = 1)
        }
        Tecla(Iconos.buscar, t("Otra ficha"), true) { alAbrir(LISTA_FICHAS) }
        Tecla(Iconos.cerrar, t("Cerrar"), true) { alAbrir("") }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DatosDeFicha(pr, e)
        val vinculos = pr.relacionesDe(e.id).mapNotNull { r -> pr.entidad(if (r.a == e.id) r.b else r.a)?.let { r to it } }
        if (vinculos.isNotEmpty()) {
            Text("Relaciones", style = Tipo.pestana, color = p.texto, modifier = Modifier.padding(top = 4.dp))
            FilaDeChips(espacio = 6.dp) {
                vinculos.forEach { (r, o) -> Chip(if (r.a == e.id) t(r.tipo) + (if (r.tipo.endsWith(" de") || r.tipo.endsWith(" a")) " " else ": ") + o.nombre else "${o.nombre}: ${t(r.tipo).lowercase()}") { alAbrir(o.id) } }
            }
        }
        Spacer(Modifier.height(2.dp))
        Boton("Abrir la ficha completa", pequeno = true, icono = Iconos.derecha) { alCompleta(e.id) }
    }
}

/** Lo que dice una ficha, en corto: descripción, datos, reglas y lo que ya contaste de ella. */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.DatosDeFicha(pr: Proyecto, e: Entidad) {
    val p = nord
    if (e.descripcion.isNotBlank()) TextoPropio(e.descripcion, style = Tipo.cuerpo, color = p.texto2)
    val datos = buildList {
        pr.entidad(e.padreId)?.let { add(t(if (e.tipo == com.saerling.codice.datos.TipoEntidad.PERSONAJE) "Vive en" else "Forma parte de") to it.nombre) }
        pr.entidad(e.duenoId)?.let { add(t("Lo tiene") to it.nombre) }
        if (e.estatura > 0) add(t("Estatura (cm)") to "${e.estatura.toInt()}")
        e.secciones.filter { it.titulo != "Frases" }.flatMap { it.campos }.filter { it.valor.isNotBlank() }.forEach { add(t(it.etiqueta) to it.valor) }
    }
    datos.forEach { (k, v) ->
        Row(Modifier.fillMaxWidth()) {
            TextoPropio(k, style = Tipo.pequeno, color = p.tenue, modifier = Modifier.width(104.dp))
            TextoPropio(v, style = Tipo.pequeno, color = p.texto, modifier = Modifier.weight(1f))
        }
    }
    e.reglas.filter { it.isNotBlank() }.forEach { TextoPropio("· $it", style = Tipo.pequeno, color = p.texto2) }
    val hechos = pr.hechos.filter { it.entidadId == e.id && it.estado != EstadoHecho.DESCARTADO }
    if (hechos.isNotEmpty()) {
        Text("Lo que ya contaste", style = Tipo.pestana, color = p.texto, modifier = Modifier.padding(top = 4.dp))
        hechos.takeLast(8).forEach { TextoPropio("· ${it.texto}", style = Tipo.pequeno, color = p.texto2) }
    }
}
