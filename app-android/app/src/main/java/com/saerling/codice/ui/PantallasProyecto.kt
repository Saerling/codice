package com.saerling.codice.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.saerling.codice.datos.ResumenProyecto
import com.saerling.codice.trabajo.CopiaNube
import com.saerling.codice.trabajo.Respaldos
import com.saerling.codice.trabajo.TrabajoRespaldo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private fun fecha(ms: Long) = if (ms <= 0) "—" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

// =====================================================================
// Biblioteca: proyectos e historias
// =====================================================================

@Composable
fun PantallaBiblioteca(nav: Navegador) {
    val a = app()
    val p = nord
    val alcance = rememberCoroutineScope()
    val version by a.biblioteca.version.collectAsState()
    val pr by a.repo.proyecto.collectAsState()
    val proyectos = remember(version, pr.titulo, pr.palabrasTotales) { a.biblioteca.lista() }
    var nuevo by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf<ResumenProyecto?>(null) }
    var respaldoDe by remember { mutableStateOf("") }
    var moverHistoria by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var renombrarHistoria by remember { mutableStateOf<String?>(null) }
    var borrarHistoria by remember { mutableStateOf<String?>(null) }
    var editar by remember { mutableStateOf<ResumenProyecto?>(null) }
    val crearRespaldo = rememberCrearArchivo("application/zip") { uri ->
        alcance.launch(Dispatchers.IO) {
            a.avisar(runCatching { (a.contentResolver.openOutputStream(uri) ?: error(t("no se pudo abrir el archivo"))).use { a.biblioteca.exportarRespaldo(respaldoDe, it) }; "Respaldo guardado." }.getOrElse { "No se pudo guardar el respaldo: ${it.message}" })
        }
    }
    val restaurar = rememberAbrirArchivo { uri ->
        alcance.launch(Dispatchers.IO) {
            try { a.contentResolver.openInputStream(uri)?.use { a.biblioteca.importarRespaldo(it) }; a.avisar(a.biblioteca.mensajeRestaurado()) }
            catch (e: Exception) { a.avisar("No se pudo restaurar: ${e.message}") }
        }
    }
    val portada = rememberElegirImagen { b -> a.repo.actualizar { it.copy(portada = a.repo.guardarImagen(b)) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t(if (ES_PC) "Mis novelas" else "Proyectos"), volver = { nav.atras() }, textoVolver = t("Escritorio")) {
            BotonIcono(Iconos.importar, t("Restaurar respaldo")) { restaurar() }
            BotonIcono(Iconos.mas, t(if (ES_PC) "Nueva novela" else "Proyecto nuevo")) { if (ES_PC) Pc.crear = "novela" else nuevo = true }
        }
        Text("Cada proyecto es un mundo. Dentro, la historia principal y sus AU comparten personajes, lugares y reglas.", style = Tipo.pequeno, color = p.tenue)
        Spacer(Modifier.height(12.dp))
        proyectos.forEach { r ->
            val abierto = r.id == a.repo.base.name
            val opciones = buildList {
                add(Opcion("Abrir", Iconos.libro) { a.biblioteca.abrir(r.id); nav.raiz(Ruta.Escritorio) })
                if (ES_PC && !r.ilegible) add(Opcion("Título y portada", Iconos.pluma) { editar = r })
                add(Opcion("Guardar respaldo (.codice)", Iconos.exportar) { respaldoDe = r.id; crearRespaldo("${r.titulo}.codice") })
                add(Opcion("Eliminar", Iconos.basura, peligro = true) { borrar = r })
            }
            ConMenu({ opciones }) { Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
                    .clickable { a.biblioteca.abrir(r.id); nav.raiz(Ruta.Escritorio) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PortadaMini(r)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 2, traducir = r.ilegible)
                    if (r.ilegible) Text("Ábrelo para ver cómo rescatarlo.", style = Tipo.diminuto, color = p.rojo)
                    else Text("${miles(r.palabras)} ${t("palabras")} · ${r.historias} ${if (r.historias == 1) t("historia") else t("historias")}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                        if (abierto) Chip(t("abierto"), TonoChip.ACENTO)
                        if (r.ejemplo) Chip(t("ejemplo"))
                    }
                }
                if (ES_PC) PuntosDe { opciones } else MenuPuntos(opciones.enPares())
            } }
        }

        // Historias del proyecto abierto
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Etiqueta("${t("Historias de")} «${pr.titulo}»", Modifier.weight(1f))
            Boton(t("Portada"), pequeno = true, icono = Iconos.imagen) { if (ES_PC) Pc.crear = "editar" else portada() }
        }
        Spacer(Modifier.height(6.dp))
        pr.historias.forEach { h ->
            val opciones = buildList {
                add(Opcion("Renombrar", Iconos.pluma) { renombrarHistoria = h.id })
                add(Opcion(if (h.au) "Marcar como principal" else "Marcar como AU", if (h.au) Iconos.libro else Iconos.hilo) { a.repo.editarHistoria(h.id) { it.copy(au = !it.au) } })
                if (proyectos.size > 1) {
                    add(Opcion("Mover a otro proyecto", Iconos.mover) { moverHistoria = h.id to false })
                    add(Opcion("Copiar a otro proyecto", Iconos.copiar) { moverHistoria = h.id to true })
                }
                if (pr.historias.size > 1) add(Opcion("Eliminar historia", Iconos.basura, peligro = true) { borrarHistoria = h.id })
            }
            ConMenu({ opciones }) { Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(20.dp)).background(if (h.id == pr.historia?.id) p.tarjeta else Color.Transparent).clickable { a.repo.elegirHistoria(h.id); nav.raiz(Ruta.Manuscrito) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (h.au) Iconos.hilo else Iconos.libro, null, tint = p.acento, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    TextoPropio(h.titulo, style = Tipo.fuerte, color = p.texto)
                    Text((if (h.au) "AU · " else "${t("Principal")} · ") + "${miles(pr.palabrasDe(h.id))} ${t("palabras")}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                }
                if (ES_PC) PuntosDe { opciones } else MenuPuntos(opciones.enPares())
            } }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton(t("Nuevo AU"), icono = Iconos.mas, pequeno = true) { if (ES_PC) Pc.crear = "historia" else { a.repo.nuevaHistoria(t("AU nuevo"), true); nav.raiz(Ruta.Manuscrito) } }
            Boton(t("Respaldos y sincronización"), icono = Iconos.sincronizar, pequeno = true) { nav.ir(Ruta.Respaldos) }
        }

        val papelera = remember(version) { a.biblioteca.papelera() }
        if (papelera.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Etiqueta(t("Proyectos borrados (30 días)"), Modifier.padding(bottom = 6.dp))
            papelera.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.basura, null, tint = p.tenue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        TextoPropio(r.titulo, style = Tipo.cuerpo, color = p.texto)
                        Text("${t("Borrado")} ${fecha(r.borrado)}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                    }
                    Boton(t("Recuperar"), pequeno = true, icono = Iconos.deshacer) { a.biblioteca.restaurarProyecto(r.id) }
                }
            }
        }
    }

    if (nuevo) DialogoTexto(t("Título del proyecto"), "", { nuevo = false }, marcador = t("Mi historia")) { titulo ->
        a.biblioteca.crear(titulo)
        nuevo = false
        nav.raiz(Ruta.Escritorio)
    }
    borrar?.let { r ->
        DialogoConfirmar(t("¿Eliminar «{}»?").replace("{}", r.titulo), t("El proyecto va a la papelera. Puedes recuperarlo durante 30 días; después se borra para siempre."), t("Eliminar"), { borrar = null }) {
            eliminarNovela(a, r)
        }
    }
    editar?.let { DialogoNovela(it) { editar = null } }
    borrarHistoria?.let { hid ->
        val h = pr.historias.firstOrNull { it.id == hid }
        val caps = pr.capitulosDe(hid).size
        DialogoConfirmar(t("¿Eliminar «{}»?").replace("{}", h?.titulo.orEmpty()), (if (caps == 1) t("Va a la papelera con su capítulo. Puedes recuperarla durante 30 días.") else t("Va a la papelera con sus {} capítulos. Puedes recuperarla durante 30 días.").replace("{}", "$caps")), t("Eliminar"), { borrarHistoria = null }) {
            val repo = a.repo
            val antes = repo.actual.historiaActual
            repo.eliminarHistoria(hid)?.let { el -> if (ES_PC) avisarConBoton(a, t("Historia eliminada")) { repo.restaurar(el); repo.elegirHistoria(antes) } else a.avisarYa("Historia en la papelera (30 días).") }
        }
    }
    moverHistoria?.let { (hid, copiar) ->
        DialogoElegir(if (copiar) t("¿A qué proyecto la copio?") else t("¿A qué proyecto la muevo?"), proyectos.filter { it.id != a.repo.base.name && !it.ilegible }, { it.titulo }, { moverHistoria = null }) { destino ->
            moverHistoria = null
            alcance.launch(Dispatchers.IO) {
                a.biblioteca.moverHistoria(hid, destino.id, copiar)
                a.avisar(if (copiar) "Historia copiada a «${destino.titulo}»." else "Historia movida a «${destino.titulo}».")
            }
        }
    }
    renombrarHistoria?.let { hid ->
        DialogoTexto(t("Título de la historia"), pr.historias.firstOrNull { it.id == hid }?.titulo.orEmpty(), { renombrarHistoria = null }) { titulo ->
            a.repo.editarHistoria(hid) { it.copy(titulo = titulo) }
            renombrarHistoria = null
        }
    }
}

@Composable
private fun PortadaMini(r: ResumenProyecto) {
    val p = nord
    if (ES_PC && !r.ilegible) { Libro(r, 50.dp, 70.dp, inicial = true); return }
    Box(Modifier.size(width = 52.dp, height = 72.dp).clip(RoundedCornerShape(12.dp))) {
        if (r.portada != null) ImagenArchivo(r.portada, Modifier.fillMaxSize(), lado = 200)
        else {
            Box(Modifier.fillMaxSize().luz(0f))
            TextoPropio(r.titulo.take(1).uppercase(), style = Tipo.subtitulo, color = p.texto, modifier = Modifier.align(Alignment.Center))
        }
    }
}

// =====================================================================
// Papelera del proyecto
// =====================================================================

@Composable
fun PantallaPapelera(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var vaciar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf<com.saerling.codice.datos.ElementoPapelera?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp)) {
        Encabezado(t("Papelera"), volver = { nav.atras() }) {
            if (pr.enPapelera.isNotEmpty()) Boton(t("Vaciar"), pequeno = true) { vaciar = true }
        }
        Text("Lo borrado se guarda 30 días. Recupéralo con un toque.", style = Tipo.pequeno, color = p.tenue)
        Spacer(Modifier.height(10.dp))
        if (pr.enPapelera.isEmpty()) Vacio("La papelera está vacía.")
        pr.enPapelera.sortedByDescending { it.borrado }.forEach { el ->
            val dias = 30 - ((System.currentTimeMillis() - el.borrado) / 86_400_000L).toInt()
            val tipo = mapOf("escena" to (if (ES_PC) "Parte de un capítulo" else "Escena"), "capitulo" to "Capítulo", "historia" to "Historia", "entidad" to "Ficha", "evento" to "Evento")[el.tipo] ?: el.tipo
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TextoPropio(el.titulo, style = Tipo.fuerte, color = p.texto)
                    Text("${t(tipo)} · ${(if (dias == 1) t("se borra en 1 día") else t("se borra en {} días").replace("{}", "$dias"))}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                }
                Boton(t("Recuperar"), pequeno = true, principal = true, icono = Iconos.deshacer) { a.repo.restaurar(el.id) }
                Spacer(Modifier.width(if (ES_PC) 12.dp else 0.dp))
                Pista("Borrar para siempre") { Icon(Iconos.basura, t("Borrar para siempre"), tint = p.rojo, modifier = Modifier.size(30.dp).clip(CircleShape).clickable { borrar = el }.padding(6.dp)) }
            }
        }
    }
    borrar?.let { el -> DialogoConfirmar(t("¿Borrar «{}» para siempre?").replace("{}", el.titulo), t("No se puede deshacer."), t("Borrar"), { borrar = null }) { a.repo.eliminarDefinitivo(el.id) } }
    if (vaciar) DialogoConfirmar(t("¿Vaciar la papelera?"), t("Todo lo que hay aquí se borra para siempre."), t("Vaciar"), { vaciar = false }) { a.repo.vaciarPapelera() }
}

// =====================================================================
// Versiones de una escena
// =====================================================================

@Composable
fun PantallaVersiones(nav: Navegador, escenaId: String) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    var refrescar by remember { mutableStateOf(0) }
    val versiones = remember(refrescar) { a.repo.versiones(escenaId) }
    var elegida by remember { mutableStateOf<Long?>(null) }
    var nota by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 60.dp)) {
        Encabezado(t("Versiones"), volver = { nav.atras() })
        TextoPropio(tituloHoja(pr, escenaId), style = Tipo.pequeno, color = p.tenue)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Campo(nota, { nota = it }, t("Nota (antes de reescribir el final…)"), Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Boton(t("Guardar"), principal = true, pequeno = true) { a.repo.guardarVersion(escenaId, nota); nota = ""; refrescar++ }
        }
        Text("Códice guarda sola una versión cada 30 minutos de trabajo.", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.padding(vertical = 8.dp))
        if (versiones.isEmpty()) Vacio("Todavía no hay versiones de esta escena.")
        versiones.forEach { v ->
            val abierta = elegida == v.momento
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta).clickable { elegida = if (abierta) null else v.momento }.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.version, null, tint = p.acento, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(fecha(v.momento), style = Tipo.fuerte, color = p.texto, traducir = false)
                        Text("${miles(v.palabras)} ${t("palabras")}" + if (v.nota.isNotBlank()) " · ${v.nota}" else "", style = Tipo.diminuto, color = p.tenue, traducir = false)
                    }
                    if (abierta) Boton(t("Restaurar"), pequeno = true, principal = true) { a.repo.restaurarVersion(escenaId, v.momento); refrescar++; nav.atras() }
                }
                if (abierta) Diferencias(a.repo.textoVersion(escenaId, v.momento), a.repo.texto(escenaId))
            }
        }
    }
}

/** Qué cambió entre una versión y el texto actual: rojo tachado lo que se quitó, verde lo nuevo. */
@Composable
private fun Diferencias(antes: String, ahora: String) {
    val p = nord
    val ops = remember(antes, ahora) { Diff.palabras(antes, ahora) }
    Text(
        buildAnnotatedString {
            ops.forEach { (tipo, txt) ->
                when (tipo) {
                    0 -> append(txt)
                    -1 -> withStyle(SpanStyle(color = p.rojo, textDecoration = TextDecoration.LineThrough, background = p.rojo.copy(alpha = 0.1f))) { append(txt) }
                    else -> withStyle(SpanStyle(color = p.verde, background = p.verde.copy(alpha = 0.12f))) { append(txt) }
                }
            }
        },
        style = Tipo.pequeno.copy(fontFamily = Literata), color = p.texto2, modifier = Modifier.padding(top = 10.dp),
    )
}

object Diff {
    /** Diferencias por párrafo y, dentro de los que cambiaron, por palabra. 0 igual, -1 quitado, 1 nuevo. */
    fun palabras(a: String, b: String): List<Pair<Int, String>> {
        val pa = a.split('\n'); val pb = b.split('\n')
        val res = ArrayList<Pair<Int, String>>()
        val ops = lcs(pa, pb)
        var i = 0
        while (i < ops.size) {
            val (t0, s0) = ops[i]
            if (t0 == -1 && i + 1 < ops.size && ops[i + 1].first == 1) {
                val wa = Regex("\\S+\\s*").findAll(s0).map { it.value }.toList()
                val wb = Regex("\\S+\\s*").findAll(ops[i + 1].second).map { it.value }.toList()
                if (wa.size * wb.size < 250_000) res.addAll(lcs(wa, wb)) else { res.add(-1 to s0); res.add(1 to ops[i + 1].second) }
                res.add(0 to "\n"); i += 2; continue
            }
            res.add(t0 to s0 + "\n"); i++
        }
        return res
    }

    private fun lcs(a: List<String>, b: List<String>): List<Pair<Int, String>> {
        if (a.size * b.size > 4_000_000) return a.map { -1 to it } + b.map { 1 to it }
        val n = a.size; val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val res = ArrayList<Pair<Int, String>>()
        var i = 0; var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> { res.add(0 to a[i]); i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> { res.add(-1 to a[i]); i++ }
                else -> { res.add(1 to b[j]); j++ }
            }
        }
        while (i < n) res.add(-1 to a[i++])
        while (j < m) res.add(1 to b[j++])
        return res
    }
}

// =====================================================================
// Respaldos, sincronización y privacidad
// =====================================================================

@Composable
fun PantallaRespaldos(nav: Navegador) {
    if (enPc()) { remember { AjustesPc.seccion = SeccionAjuste.COPIAS }; AjustesConSecciones(nav); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado(t("Respaldos y sincronización"), volver = { nav.atras() })
        CuerpoRespaldos()
    }
}

/** Las tarjetas de respaldos: pantalla propia en el celular y sección «Copias» de Ajustes en el PC. */
@Composable
internal fun CuerpoRespaldos() {
    val a = app()
    val ctx = LocalContext.current
    val p = nord
    val alcance = rememberCoroutineScope()
    val prefs by a.preferencias.prefs.collectAsState()
    var trabajando by remember { mutableStateOf(false) }
    val crear = rememberCrearArchivo("application/zip") { uri ->
        alcance.launch(Dispatchers.IO) {
            a.avisar(runCatching { (a.contentResolver.openOutputStream(uri) ?: error(t("no se pudo abrir el archivo"))).use { a.biblioteca.exportarRespaldo(salida = it) }; if (ES_PC) { avisarGuardado(a, ctx, uri); return@launch }; "Respaldo guardado." }.getOrElse { "No se pudo guardar el respaldo: ${it.message}" })
        }
    }
    val restaurar = rememberAbrirArchivo { uri ->
        alcance.launch(Dispatchers.IO) {
            try { a.contentResolver.openInputStream(uri)?.use { a.biblioteca.importarRespaldo(it) }; a.avisar(a.biblioteca.mensajeRestaurado()) }
            catch (e: Exception) { a.avisar("No se pudo restaurar: ${e.message}") }
        }
    }
    val carpetaRespaldo = rememberElegirCarpeta { uri ->
        a.preferencias.cambiar { it.copy(carpetaRespaldo = uri.toString(), respaldoAuto = true) }
        TrabajoRespaldo.programar(a, true)
        alcance.launch { a.avisar("Respaldados ${Respaldos.respaldarTodo(a)} proyectos.") }
    }
    val carpetaSync = rememberElegirCarpeta { uri ->
        a.preferencias.cambiar { it.copy(carpetaSync = uri.toString()) }
        TrabajoRespaldo.programar(a, true)
        alcance.launch { a.avisar(Respaldos.sincronizar(a)) }
    }

    Tarjeta(Modifier.fillMaxWidth()) {
        Hallable("Respaldo con un toque") { Etiqueta(t("Respaldo con un toque"), Modifier.padding(bottom = 6.dp)) }
        Text("Un archivo .codice con todo el proyecto: textos, mundo, imágenes y versiones. Ábrelo en otro teléfono para seguir allí.", style = Tipo.pequeno, color = p.tenue)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton(t("Guardar respaldo"), principal = true, icono = Iconos.exportar) { crear("${a.repo.actual.titulo} ${java.time.LocalDate.now()}.codice") }
            Boton(t("Restaurar"), icono = Iconos.importar) { restaurar() }
        }
    }
    TarjetaNube()
    Tarjeta(Modifier.fillMaxWidth()) {
        Hallable("Respaldo automático") { Etiqueta(t("Respaldo automático"), Modifier.padding(bottom = 4.dp)) }
        Text("Cada día, una copia de todos tus proyectos en la carpeta que elijas (del teléfono o de la tarjeta SD). Se guardan las 7 más recientes.", style = Tipo.pequeno, color = p.tenue)
        FilaInterruptor(t("Activado"), if (prefs.carpetaRespaldo.isBlank()) t("Sin carpeta") else t("Carpeta elegida"), Iconos.nube, prefs.respaldoAuto && prefs.carpetaRespaldo.isNotBlank()) { v ->
            if (v && prefs.carpetaRespaldo.isBlank()) carpetaRespaldo() else { a.preferencias.cambiar { it.copy(respaldoAuto = v) }; TrabajoRespaldo.programar(a, v || prefs.carpetaSync.isNotBlank() || prefs.archivoNube.isNotBlank()) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton(t("Elegir carpeta"), pequeno = true, icono = Iconos.carpeta) { carpetaRespaldo() }
            if (prefs.carpetaRespaldo.isNotBlank()) Boton(t("Respaldar ahora"), pequeno = true) { alcance.launch { a.avisar("Respaldados ${Respaldos.respaldarTodo(a)} proyectos.") } }
        }
    }
    Tarjeta(Modifier.fillMaxWidth()) {
        Hallable("Celular y tablet sin cuenta") { Etiqueta(t("Celular y tablet sin cuenta"), Modifier.padding(bottom = 4.dp)) }
        Text("Elige en los dos dispositivos una carpeta que se sincronice sola (Syncthing, FolderSync, Drive…). Códice deja ahí cada proyecto y, al abrir la app, trae lo que escribiste en el otro. Si escribiste la misma escena en los dos, la otra versión queda guardada en Versiones: nunca se pierde nada.", style = Tipo.pequeno, color = p.tenue)
        Spacer(Modifier.height(8.dp))
        Text("${t("Última sincronización")}: ${fecha(prefs.ultimaSync)}", style = Tipo.diminuto, color = p.tenue, traducir = false)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton(if (prefs.carpetaSync.isBlank()) t("Elegir carpeta") else t("Cambiar carpeta"), pequeno = true, icono = Iconos.carpeta) { carpetaSync() }
            if (prefs.carpetaSync.isNotBlank()) {
                Boton(if (trabajando) t("Sincronizando…") else t("Sincronizar ahora"), principal = true, pequeno = true, icono = Iconos.sincronizar) {
                    if (!trabajando) { trabajando = true; alcance.launch { a.avisar(Respaldos.sincronizar(a)); trabajando = false } }
                }
                Boton(t("Dejar de sincronizar"), pequeno = true) { a.preferencias.cambiar { it.copy(carpetaSync = "") } }
            }
        }
    }
    Tarjeta(Modifier.fillMaxWidth()) {
        Etiqueta(t("Privacidad"), Modifier.padding(bottom = 4.dp))
        Hallable("Cifrar mis textos") { FilaInterruptor(t("Cifrar mis textos"), t("AES-256 con una clave que nunca sale del teléfono. Los respaldos .codice van sin cifrar para que puedas abrirlos en otro dispositivo."), Iconos.candado, prefs.cifrado) { a.cambiarCifrado(it) } }
        Text("Sin cuentas, sin anuncios y sin rastreadores. Internet solo se usa si tú lo pides: descargar el modelo, Wikipedia, portadas de canciones, actualizaciones y la carpeta de sincronización.", style = Tipo.pequeno, color = p.tenue)
    }
}

/** La copia que vive en tu Google Drive: se elige una vez y se reescribe sola. */
@Composable
private fun TarjetaNube() {
    val a = app()
    val p = nord
    val alcance = rememberCoroutineScope()
    val prefs by a.preferencias.prefs.collectAsState()
    var trabajando by remember { mutableStateOf(false) }
    fun copiar() { if (!trabajando) { trabajando = true; alcance.launch { a.avisar(CopiaNube.archivo(a)); trabajando = false } } }
    val elegir = rememberCrearArchivoFijo { uri ->
        a.preferencias.cambiar { it.copy(archivoNube = uri.toString(), ultimaNube = 0, falloNube = "", nubeAMedias = false) }
        TrabajoRespaldo.programar(a, true)
        copiar()
    }
    Tarjeta(Modifier.fillMaxWidth()) {
        Hallable("En tu Google Drive") { Etiqueta(t("En tu Google Drive"), Modifier.padding(bottom = 4.dp)) }
        if (prefs.archivoNube.isBlank()) {
            Text("Una copia de todos tus proyectos en tu Drive, sin crear otra cuenta. Se abre el selector del teléfono: toca el menú de arriba a la izquierda, elige Drive y guarda. Desde ahí se actualiza sola cuando escribes. Va sin cifrar, para que puedas abrirla en otro equipo: la protege tu cuenta de Google.", style = Tipo.pequeno, color = p.tenue)
            Spacer(Modifier.height(10.dp))
            Boton(t("Elegir dónde en Drive"), principal = true, icono = Iconos.nube) { elegir("Codice - copia.codice") }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val bien = prefs.ultimaNube > 0 && prefs.falloNube.isEmpty()
                Icon(if (bien) Iconos.ok else Iconos.reloj, null, tint = if (bien) p.verde else p.tenue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (prefs.ultimaNube > 0) "${t("Última copia")}: ${fecha(prefs.ultimaNube)}" else t("Todavía sin copiar"), style = Tipo.cuerpo, color = p.texto, traducir = false)
            }
            if (prefs.falloNube.isNotEmpty()) Text(prefs.falloNube, style = Tipo.pequeno, color = p.rojo, modifier = Modifier.padding(top = 4.dp))
            Text("Se reescribe sola al salir de la app o cada pocas horas, si cambiaste algo. Para recuperarla en otro teléfono, usa Restaurar y ábrela desde Drive.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton(if (trabajando) t("Copiando…") else t("Copiar ahora"), principal = true, pequeno = true, icono = Iconos.nube, habilitado = !trabajando) { copiar() }
                Boton(t("Cambiar de sitio"), pequeno = true, habilitado = !trabajando) { elegir("Codice - copia.codice") }
                Boton(t("Dejar de copiar"), pequeno = true) { a.preferencias.cambiar { it.copy(archivoNube = "", ultimaNube = 0, falloNube = "", nubeAMedias = false) } }
            }
        }
    }
}

// =====================================================================
// Bienvenida
// =====================================================================

private fun terminar(a: com.saerling.codice.CodiceApp) = a.preferencias.cambiar { it.copy(bienvenidaVista = true, bienvenidaRepetida = false) }

@Composable
fun PantallaBienvenida() {
    val a = app()
    val p = nord
    val alcance = rememberCoroutineScope()
    val prefs by a.preferencias.prefs.collectAsState()
    val pr by a.repo.proyecto.collectAsState()
    var paso by remember { mutableStateOf(0) }
    var titulo by remember { mutableStateOf("") }
    var nivel by remember { mutableStateOf(if (pr.ajustes.iaApagada) 0 else if (pr.ajustes.modoTaller) 2 else 1) }
    // Si la abriste otra vez desde Ajustes, ya hay cosas tuyas: no se borra ningún proyecto y se puede cerrar.
    val repetida = prefs.bienvenidaRepetida
    fun empezar(nombre: String) {
        val viejo = a.repo.base.name
        val ejemplo = a.repo.actual.ejemplo && !repetida
        a.biblioteca.crear(nombre)
        if (ejemplo) a.biblioteca.eliminar(viejo)
    }
    androidx.activity.compose.BackHandler(enabled = paso > 0 || repetida) { if (paso > 0) paso-- else terminar(a) }
    fun terminar() = terminar(a)
    fun aplicarIa() = a.repo.ajustes { it.copy(iaApagada = nivel == 0, modoTaller = nivel == 2) }
    val restaurar = rememberAbrirArchivo { uri ->
        alcance.launch(Dispatchers.IO) {
            try {
                a.contentResolver.openInputStream(uri)?.use { a.biblioteca.importarRespaldo(it) }
                withContext(Dispatchers.Main) { aplicarIa(); terminar() }
            } catch (e: Exception) { a.avisar("No se pudo restaurar: ${e.message}") }
        }
    }
    val importar = rememberAbrirArchivos { uris ->
        alcance.launch {
            empezar(titulo.ifBlank { nombreDe(a, uris.first()).substringBeforeLast('.') })
            val hid = a.repo.actual.historia?.id.orEmpty()
            a.repo.actual.capitulos.firstOrNull()?.let { a.repo.eliminarCapitulo(it.id); a.repo.vaciarPapelera() }
            aplicarIa()
            a.avisar(Acciones.importar(a, uris, hid))
            terminar()
        }
    }

    fun nuevo() { empezar(titulo.trim().ifBlank { t("Mi historia") }); aplicarIa(); terminar() }

    val idiomas: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.End) {
            com.saerling.codice.util.Idioma.disponibles.forEach { (c, n) ->
                Chip(n, elegido(prefs.idioma == c)) {
                    com.saerling.codice.util.Idioma.cargar(a, c); a.preferencias.cambiar { it.copy(idioma = c) }
                }
                Spacer(Modifier.width(4.dp))
            }
        }
    }
    // En tablet y PC la columna no se estira: queda centrada, con los idiomas en la esquina de la ventana.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancha = maxWidth >= 600.dp
        // En el PC el botón que sigue va fijo abajo: en una ventana baja nunca queda fuera.
        val alto = if (ES_PC) maxHeight - 96.dp else maxHeight
        Box(Modifier.fillMaxWidth().height(alto).verticalScroll(rememberScrollState()).heightIn(min = alto), contentAlignment = if (ancha) Alignment.Center else Alignment.TopCenter) {
            if (ancha) idiomas(Modifier.align(Alignment.TopEnd).padding(horizontal = 26.dp, vertical = 20.dp))
            Column(Modifier.widthIn(max = 660.dp).fillMaxWidth().padding(horizontal = 26.dp, vertical = if (ancha) 64.dp else 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!ancha) { idiomas(Modifier.fillMaxWidth()); Spacer(Modifier.height(30.dp)) }
                Signo(112.dp, despierto = paso == 0)
                Spacer(Modifier.height(16.dp))
                when (paso) {
                    0 -> {
                        Text("Códice", style = Tipo.titulo.copy(fontSize = Tipo.titulo.fontSize * 1.3f), color = p.texto)
                        Text("Tu cuarto para escribir: novela, fanfic y AU, con todo tu mundo al lado.", style = Tipo.cuerpo, color = p.texto2, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                        listOf(
                            Iconos.candado to "Todo se queda en tu teléfono, cifrado. Sin cuenta, sin anuncios.",
                            Iconos.mundo to "Personajes, lugares, especies, relaciones, árbol familiar y cronología.",
                            Iconos.exportar to "Importa de Word o AO3; exporta a AO3, Word, PDF y EPUB.",
                            Iconos.sincronizar to "Respaldos con un toque y sincronización sin cuenta entre celular y tablet.",
                        ).forEach { (i, tx) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CuadroIcono(i, p.acento, 32.dp); Spacer(Modifier.width(12.dp)); Text(tx, style = Tipo.cuerpo, color = p.texto)
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        if (!ES_PC) Boton("Empezar", Modifier.fillMaxWidth(), principal = true) { paso = 1 }
                    }
                    1 -> {
                        Text("¿Quieres ayuda de IA?", style = Tipo.titulo, color = p.texto)
                        Text("Puedes cambiarlo cuando quieras en Ajustes. La IA de Códice corre en tu teléfono y nunca escribe tu historia.", style = Tipo.pequeno, color = p.tenue, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                        listOf(
                            Triple("Sin IA", "Nada lee tu texto. Solo herramientas: contadores, marcas de estilo, corrector.", 0),
                            Triple("Musa lectora (recomendado)", "Lee y comenta: continuidad, hechos de tu mundo, lector beta. No escribe.", 1),
                            Triple("Musa + Taller", "Además propone ideas y nombres aparte, siempre marcados. Nunca en tu texto.", 2),
                        ).forEach { (titulo0, detalle, n) ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp)).background(if (nivel == n) p.lleno else p.tarjeta)
                                .clickable { nivel = n }.padding(14.dp)) {
                                Text(titulo0, style = Tipo.fuerte, color = if (nivel == n) p.sobreLleno else p.texto)
                                Text(detalle, style = Tipo.pequeno, color = if (nivel == n) p.sobreLleno else p.tenue)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        if (!ES_PC) Boton("Seguir", Modifier.fillMaxWidth(), principal = true) { aplicarIa(); paso = 2 }
                    }
                    2 -> {
                        Text("Elige cómo se ve", style = Tipo.titulo, color = p.texto)
                        Spacer(Modifier.height(12.dp))
                        SelectorTema(prefs.tema) { c -> a.preferencias.cambiar { it.copy(tema = c) } }
                        Spacer(Modifier.height(16.dp))
                        if (!ES_PC) Boton("Seguir", Modifier.fillMaxWidth(), principal = true) { paso = 3 }
                    }
                    else -> {
                        Text("¿Cómo empiezas?", style = Tipo.titulo, color = p.texto)
                        Spacer(Modifier.height(10.dp))
                        Campo(titulo, { titulo = it }, t("Título de tu historia"), Modifier.fillMaxWidth(), alEntrar = ES_PC, alEnter = if (ES_PC) ({ nuevo() }) else null)
                        Spacer(Modifier.height(8.dp))
                        Boton("Proyecto nuevo", Modifier.fillMaxWidth(), principal = true, icono = Iconos.mas) { nuevo() }
                        Spacer(Modifier.height(8.dp))
                        Boton("Importar mis capítulos (Word, AO3, Markdown…)", Modifier.fillMaxWidth(), icono = Iconos.importar) { importar() }
                        Spacer(Modifier.height(8.dp))
                        Boton("Restaurar un respaldo .codice", Modifier.fillMaxWidth(), icono = Iconos.deshacer) { restaurar() }
                        Spacer(Modifier.height(8.dp))
                        if (pr.ejemplo) Boton("Ver el proyecto de ejemplo", Modifier.fillMaxWidth(), icono = Iconos.libro) { terminar() }
                        else Boton("${t("Seguir con")} «${pr.titulo}»", Modifier.fillMaxWidth(), icono = Iconos.libro) { terminar() }
                    }
                }
            }
        }
        if (ES_PC) {
            Row(Modifier.align(Alignment.TopStart).padding(20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (paso > 0) BotonIcono(Iconos.atras, t("Volver")) { paso-- }
                if (repetida) BotonIcono(Iconos.cerrar, t("Cerrar")) { terminar() }
            }
            if (paso < 3) Boton(if (paso == 0) "Empezar" else "Seguir", Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).width(608.dp), principal = true) {
                if (paso == 1) aplicarIa()
                paso++
            }
        }
    }
}

