package com.saerling.codice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.Posiciones
import com.saerling.codice.util.Busqueda
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El último cambio en todo el libro, para deshacerlo aunque salgas de la pantalla o gires el teléfono. */
private object UltimoCambio {
    var proyecto by mutableStateOf("")
    /** Escena → lo que había y lo que quedó. */
    var escenas by mutableStateOf<Map<String, Pair<String, String>>>(emptyMap())
}

private class Hallado(val escenaId: String, val codigo: String, val titulo: String, val texto: String, val rangos: List<IntRange>)

/** Buscar y reemplazar en todas las escenas. Antes de cambiar, cada escena guarda una versión. */
@Composable
fun PantallaBuscar(nav: Navegador, inicial: String) {
    val a = app()
    val repo = a.repo
    val p = nord
    val pr by repo.proyecto.collectAsState()
    val alcance = rememberCoroutineScope()
    var consulta by rememberSaveable { mutableStateOf(inicial) }
    var nuevo by rememberSaveable { mutableStateOf("") }
    var op by remember { mutableStateOf(Busqueda.Opciones()) }
    var todas by rememberSaveable { mutableStateOf(false) }
    var hallados by remember { mutableStateOf<List<Hallado>?>(null) }
    var confirmar by remember { mutableStateOf(false) }
    var trabajando by remember { mutableStateOf(false) }
    /** Con qué se buscó lo que está en pantalla: solo se cambia lo que se ve. */
    var buscado by remember { mutableStateOf<Any?>(null) }
    val antes = if (UltimoCambio.proyecto == repo.base.name) UltimoCambio.escenas else emptyMap()
    var vuelta by remember { mutableStateOf(0) }
    val hid = pr.historia?.id.orEmpty()
    val foco = remember { FocusRequester() }

    LaunchedEffect(Unit) { if (consulta.isEmpty()) runCatching { foco.requestFocus() } }
    LaunchedEffect(consulta, op, todas, hid, vuelta) {
        if (consulta.isEmpty()) { hallados = null; return@LaunchedEffect }
        delay(220)
        EditorAbierto.guardarTodo()
        hallados = withContext(Dispatchers.IO) {
            (if (todas) pr.escenasOrdenadas() else pr.escenasDe(hid)).mapNotNull { (cod, _, e) ->
                val txt = repo.texto(e.id)
                Busqueda.buscar(txt, consulta, op, Int.MAX_VALUE).takeIf { it.isNotEmpty() }?.let { Hallado(e.id, if (ES_PC) "" else cod, tituloHoja(pr, e.id), txt, it) }
            }
        }
        buscado = listOf(consulta, op, todas, hid)
    }
    val lista = hallados.orEmpty()
    val alDia = !trabajando && buscado == listOf(consulta, op, todas, hid)
    val total = lista.sumOf { it.rangos.size }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t("Buscar en el libro"), volver = { nav.atras() })
        Campo(consulta, { consulta = it }, t("Una palabra, un nombre, una frase"), Modifier.fillMaxWidth(), icono = Iconos.buscar, foco = foco, alTerminar = {})
        Spacer(Modifier.height(8.dp))
        Campo(nuevo, { nuevo = it }, t("Cambiar por"), Modifier.fillMaxWidth(), icono = Iconos.pluma)
        FilaDeChips(Modifier.padding(vertical = 10.dp), 6.dp) {
            OpcionesBusqueda(op) { op = it }
            if (pr.historias.size > 1) Chip(t("También los AU"), elegido(todas)) { todas = !todas }
        }
        if (antes.isNotEmpty()) Tarjeta(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text((if (antes.size == 1) "Cambiado en 1 escena." else "Cambiado en {} escenas.").conNumero(antes.size), style = Tipo.fuerte, color = p.texto, traducir = false)
            Text("Cada una guardó antes una versión, por si quieres volver después.", style = Tipo.pequeno, color = p.tenue)
            Spacer(Modifier.height(10.dp))
            Boton("Deshacer el cambio", pequeno = true, icono = Iconos.deshacer, habilitado = !trabajando) {
                if (trabajando) return@Boton
                trabajando = true
                EditorAbierto.guardarTodo()
                val previo = antes
                alcance.launch {
                    // Solo si la escena sigue como quedó: lo escrito después no se pisa.
                    val vueltas = withContext(Dispatchers.IO) { previo.count { (id, par) -> (repo.texto(id) == par.second).also { if (it) repo.cambiarTexto(id, par.first) } }.also { repo.guardarAhora() } }
                    UltimoCambio.escenas = emptyMap(); vuelta++; trabajando = false
                    a.avisar((if (vueltas == 1) "Volvió 1 escena a como estaba." else "Volvieron {} escenas a como estaban.").conNumero(vueltas))
                }
            }
        }
        if (hallados != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (total == 0) t("No aparece.") else if (total == 1) t("1 vez en 1 escena") else if (lista.size == 1) t("{} veces en 1 escena").replace("{}", "$total") else t("{} veces en {} escenas").replaceFirst("{}", "$total").replaceFirst("{}", "${lista.size}"), style = Tipo.fuerte, color = p.texto, traducir = false, modifier = Modifier.weight(1f))
                if (total > 0 && nuevo != consulta) Boton(if (nuevo.isEmpty()) "Quitar todo" else "Cambiar todo", principal = nuevo.isNotEmpty(), pequeno = true, habilitado = alDia) { confirmar = true }
            }
        } else Text("Toca un resultado para ir a ese punto de la escena.", style = Tipo.pequeno, color = p.tenue)
        lista.take(80).forEach { h ->
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (h.codigo.isNotEmpty()) {
                    Text(h.codigo, style = Tipo.diminuto, color = p.acento, traducir = false)
                    Spacer(Modifier.width(8.dp))
                }
                TextoPropio(h.titulo, style = Tipo.pestana, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
                Text("${h.rangos.size}", style = Tipo.diminuto, color = p.tenue, traducir = false)
            }
            h.rangos.take(12).forEach { r ->
                val (trozo, en) = remember(h, r) { Busqueda.trozo(h.texto, r) }
                Text(
                    buildAnnotatedString { append(trozo); if (en.last < trozo.length) addStyle(SpanStyle(background = p.lleno, color = p.sobreLleno), en.first, en.last + 1) },
                    style = Tipo.prosa.copy(lineHeight = Tipo.cuerpo.lineHeight), color = p.texto2, maxLines = 3,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        EditorAbierto.pedido = EditorAbierto.Pedido(h.escenaId, consulta, r.first, r.last + 1)
                        a.posiciones.poner("${repo.base.name}/${h.escenaId}", Posiciones.Lugar(r.first, r.last + 1, (r.first - 160).coerceAtLeast(0)))
                        nav.reemplazar(Ruta.Buscar(consulta)) // al volver, la misma búsqueda
                        nav.ir(Ruta.Editor(h.escenaId, consulta))
                    }.padding(vertical = 8.dp),
                )
            }
            if (h.rangos.size > 12) Text("Y {} más en esta escena.".conNumero(h.rangos.size - 12), style = Tipo.pequeno, color = p.tenue, traducir = false)
        }
        if (lista.size > 80) Text((if (lista.size == 81) "Y en 1 escena más." else "Y en {} escenas más.").conNumero(lista.size - 80), style = Tipo.pequeno, color = p.tenue, traducir = false, modifier = Modifier.padding(top = 12.dp))
    }

    if (confirmar && alDia) DialogoConfirmar(
        if (nuevo.isEmpty()) t("¿Quitar «{}»?").replace("{}", consulta) else "«$consulta» → «$nuevo»",
        (if (total == 1) t("Cambia 1 vez en 1 escena. Antes se guarda una versión y puedes deshacerlo aquí mismo.")
        else if (lista.size == 1) t("Cambia {} veces en 1 escena. Antes se guarda una versión y puedes deshacerlo aquí mismo.").replace("{}", "$total")
        else t("Cambia {} veces en {} escenas. Antes se guarda una versión de cada una y puedes deshacerlo aquí mismo.").replaceFirst("{}", "$total").replaceFirst("{}", "${lista.size}")),
        if (nuevo.isEmpty()) t("Quitar") else t("Cambiar"), { confirmar = false }, peligroso = nuevo.isEmpty(),
    ) {
        if (trabajando) return@DialogoConfirmar
        trabajando = true
        EditorAbierto.guardarTodo()
        val q = consulta; val n = nuevo; val o = op; val ids = lista.map { it.escenaId }
        alcance.launch {
            val hecho = withContext(Dispatchers.IO) {
                val m = LinkedHashMap<String, Pair<String, String>>()
                ids.forEach { id ->
                    val viejo = repo.texto(id)
                    val (cambiado, veces) = Busqueda.cambiarTodo(viejo, q, n, o)
                    if (veces > 0) { repo.guardarVersion(id, "antes de cambiar en todo el libro", viejo); repo.cambiarTexto(id, cambiado); m[id] = viejo to cambiado }
                }
                repo.guardarAhora()
                m
            }
            UltimoCambio.proyecto = repo.base.name; UltimoCambio.escenas = hecho
            vuelta++; trabajando = false
        }
    }
}

private fun String.conNumero(n: Int) = t(this).replace("{}", "$n")
