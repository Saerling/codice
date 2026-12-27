package com.saerling.codice.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.formato.Documentos
import com.saerling.codice.formato.LectorPdf
import com.saerling.codice.formato.Organizador
import com.saerling.codice.util.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Clase(val etiqueta: String) { CAPITULOS("Capítulos"), FICHA("Ficha"), MUNDO("Mundo y contexto"), FOTO("Foto"), PROYECTO("Proyecto"), OTRO("Otro") }

data class Subido(val uri: Uri, val nombre: String, val clase: Clase, val tipo: TipoEntidad = TipoEntidad.PERSONAJE, val de: String = "") {
    val base: String get() = nombre.substringBeforeLast('.')
}

/** Lo elegido para subir. Vive fuera de la pantalla: cambiar de novela la recompone entera. */
object Subida {
    var abierta by mutableStateOf(false)
    var archivos by mutableStateOf<List<Subido>>(emptyList())
    var avance by mutableStateOf<String?>(null)
    var resumen by mutableStateOf<String?>(null)
    /** Pedido de dejar de leer con la Musa; lo ya guardado se queda. */
    var parar by mutableStateOf(false)

    fun abrir(app: CodiceApp, uris: List<Uri> = emptyList()) {
        if (avance == null) { if (!abierta || resumen != null) archivos = emptyList(); resumen = null; anadir(app, uris) }
        abierta = true
    }

    fun anadir(app: CodiceApp, uris: List<Uri>) {
        val nuevos = uris.filter { u -> archivos.none { it.uri == u } }.map { u ->
            val n = nombreDe(app, u)
            val ext = Documentos.extension(n)
            val s = Texto.normalizar(n)
            val clase = when {
                ext == "codice" -> Clase.PROYECTO
                ext in Documentos.imagenes -> Clase.FOTO
                ext.isNotEmpty() && ext != "pdf" && ext != "text" && ext !in Documentos.extensiones -> Clase.OTRO
                nombreDeCapitulo.containsMatchIn(s) || ext == "html" || ext == "htm" -> Clase.CAPITULOS
                Regex("ficha|personaje").containsMatchIn(s) -> Clase.FICHA
                else -> Clase.MUNDO
            }
            Subido(u, n, clase)
        }
        archivos = archivos + nuevos
        // El nombre no lo dice todo: si el texto empieza con «Capítulo…», es un capítulo. Lo que ya cambiaste a mano se respeta.
        nuevos.filter { it.clase == Clase.MUNDO }.forEach { s ->
            app.alcance.launch(Dispatchers.IO) {
                val primera = runCatching { textoDe(app, s) }.getOrNull()?.lineSequence()?.firstOrNull { it.isNotBlank() } ?: return@launch
                if (lineaDeCapitulo.containsMatchIn(Texto.normalizar(primera))) withContext(Dispatchers.Main) { archivos = archivos.map { if (it == s) it.copy(clase = Clase.CAPITULOS) else it } }
            }
        }
    }
}

/** «cap5», «cap_5», «Capítulo 3», «ch 2», «prólogo»… (ya sin tildes ni mayúsculas). */
private val nombreDeCapitulo = Regex("capit|chapter|prologo|epilogo|interludio|(^|[^a-z])(cap|ch)([ _.\\-]*\\d|[ _.\\-]|$)")
private val lineaDeCapitulo = Regex("^[#*_ ]*(capitulo|chapter|cap\\.|prologo|epilogo|interludio|prologue|epilogue)(?![a-z])")

private val tiposSubibles = listOf(TipoEntidad.PERSONAJE, TipoEntidad.LUGAR, TipoEntidad.SISTEMA, TipoEntidad.FACCION, TipoEntidad.OBJETO, TipoEntidad.ESPECIE, TipoEntidad.PODER)

private fun leer(a: CodiceApp, s: Subido): ByteArray = a.contentResolver.openInputStream(s.uri)?.use { it.readBytes() }
    ?.also { require(it.size <= 40_000_000) { "pesa más de 40 MB" } } ?: error("no se pudo leer")

private fun textoDe(a: CodiceApp, s: Subido): String =
    (if (Documentos.extension(s.nombre) == "pdf") Documentos.unirRenglones(LectorPdf.texto(a, leer(a, s))) else Documentos.texto(s.nombre, leer(a, s)))
        .also {
            require(it.isNotBlank()) { "no tiene texto" }
            // El texto queda dentro del proyecto: uno enorme lo volvería lento de guardar y abrir.
            require(it.length <= 1_000_000) { "tiene demasiado texto; súbelo en partes" }
        }

private suspend fun subir(a: CodiceApp, lista: List<Subido>): String = withContext(Dispatchers.IO) {
    val repo = a.repo
    val partes = ArrayList<String>()
    val fallos = ArrayList<String>()
    var nuevas = 0
    var completadas = 0
    var fotos = 0
    var guardados = 0
    val sinFichas = ArrayList<String>()
    var sinMusa = false
    fun intento(s: Subido, hacer: () -> Unit) {
        try { hacer() } catch (e: Exception) { fallos.add("${s.nombre} (${e.message ?: "formato no reconocido"})") } catch (e: OutOfMemoryError) { fallos.add("${s.nombre} (demasiado grande)") }
    }
    lista.filter { it.clase == Clase.CAPITULOS || it.clase == Clase.PROYECTO }.takeIf { it.isNotEmpty() }?.let { l ->
        partes.add(Acciones.importar(a, l.map { it.uri }, repo.actual.historia?.id.orEmpty(), repo) { Subida.avance = it })
    }
    for (s in lista.filter { it.clase == Clase.FICHA || it.clase == Clase.MUNDO }) {
        Subida.avance = s.nombre
        try {
            val texto = textoDe(a, s)
            val mundo = s.clase == Clase.MUNDO
            // Primero se guarda el texto y lo que dicen sus títulos; la Musa completa después.
            repo.guardarDocumento(s.base, texto)
            guardados++
            val antes = nuevas + completadas
            val (n, c) = repo.importarMundo(Organizador.organizar(texto, if (mundo) null else s.base to s.tipo), propuesta = mundo, archivo = s.nombre)
            nuevas += n; completadas += c
            repo.guardarAhora()
            if (mundo) {
                val conMusa = !Subida.parar && !repo.actual.ajustes.iaApagada && a.repo === repo && runCatching { a.asegurarMotor() }.getOrDefault(false)
                if (conMusa) {
                    Subida.avance = "${s.nombre} · la Musa está leyendo"
                    runCatching {
                        val leidas = a.musa.organizar(texto, s.nombre, { !Subida.parar && a.repo === repo }) {
                            nuevas += repo.importarMundo(it, propuesta = true, archivo = s.nombre, deMusa = true).first
                        }
                        if (leidas.isEmpty()) sinMusa = true
                    }.onFailure { sinMusa = true }
                } else sinMusa = true
            }
            if (nuevas + completadas == antes) sinFichas.add(s.nombre)
        } catch (e: Exception) {
            fallos.add("${s.nombre} (${e.message ?: "formato no reconocido"})")
        } catch (e: OutOfMemoryError) {
            fallos.add("${s.nombre} (demasiado grande)")
        }
    }
    lista.filter { it.clase == Clase.OTRO }.forEach { fallos.add("${it.nombre} (${t("no sé leer ese tipo de archivo")})") }
    // Las fotos van al final, para que encuentren también las fichas recién creadas.
    for (s in lista.filter { it.clase == Clase.FOTO }) intento(s) {
        Subida.avance = s.nombre
        val bytes = prepararImagen(a, s.uri) ?: error("este equipo no abre ese tipo de imagen")
        val destino = repo.actual.entidad(s.de)?.id ?: fichaDeFoto(repo.actual.entidades.filter { it.tipo != TipoEntidad.DOCUMENTO && it.tipo != TipoEntidad.NOTA }.map { it.id to it.nombres }, s.base)
        val id = destino ?: run {
            repo.importarMundo(com.saerling.codice.formato.MundoImportado(listOf(com.saerling.codice.formato.FichaImportada(s.base, TipoEntidad.PERSONAJE))), false, s.nombre)
            nuevas++
            repo.actual.entidades.firstOrNull { it.tipo != TipoEntidad.DOCUMENTO && it.tipo != TipoEntidad.NOTA && Texto.normalizar(it.nombre) == Texto.normalizar(s.base) }?.id ?: error("no se pudo crear la ficha")
        }
        repo.ponerFoto(id, bytes)
        fotos++
    }
    repo.guardarAhora()
    if (guardados > 0) partes.add(t(if (guardados == 1) "1 documento guardado en Mundo › Documentos" else "$guardados documentos guardados en Mundo › Documentos"))
    if (nuevas > 0) partes.add(t(if (nuevas == 1) "1 ficha nueva" else "$nuevas fichas nuevas"))
    if (completadas > 0) partes.add(t(if (completadas == 1) "1 ficha que ya tenías, completada en un apartado con el nombre del archivo" else "$completadas fichas que ya tenías, completadas en un apartado con el nombre del archivo"))
    if (fotos > 0) partes.add(t(if (fotos == 1) "1 foto" else "$fotos fotos"))
    if (nuevas > 0 && lista.any { it.clase == Clase.MUNDO }) partes.add(t("Lo nuevo del contexto te espera en Mundo para que lo apruebes"))
    if (sinFichas.isNotEmpty()) partes.add(t("No encontré fichas en ${sinFichas.joinToString()}: quedó solo como documento"))
    if (sinMusa) partes.add(t("Ordenado por los títulos del archivo, sin la Musa"))
    if (fallos.isNotEmpty()) partes.add(t("No se pudo:") + " " + fallos.joinToString())
    partes.joinToString("\n") { "· $it" }.ifBlank { t("No había nada que añadir.") }
}

/** La ficha cuyo nombre aparece en el nombre del archivo («kaelen-retrato.png»). */
private fun fichaDeFoto(fichas: List<Pair<String, List<String>>>, archivo: String): String? {
    fun limpio(s: String) = " " + Texto.normalizar(s).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim() + " "
    val a = limpio(archivo)
    return fichas.flatMap { (id, nombres) -> nombres.map { id to limpio(it) } }
        .filter { it.second.length > 3 && a.contains(it.second) }.maxByOrNull { it.second.length }?.first
}

/** Elegir archivos, decir qué es cada uno y a qué novela van. */
@Composable
fun DialogoSubir() {
    if (!Subida.abierta) return
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val elegir = rememberAbrirArchivos { Subida.anadir(a, it) }
    val ocupada = Subida.avance != null
    fun cambiar(s: Subido, n: Subido) { Subida.archivos = Subida.archivos.map { if (it.uri == s.uri) n else it } }
    AlertDialog(
        onDismissRequest = { if (!ocupada) Subida.abierta = false },
        containerColor = p.solido, shape = RoundedCornerShape(28.dp),
        title = { Text("Subir archivos", style = Tipo.subtitulo, color = p.texto) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val resumen = Subida.resumen
                if (resumen != null) Text(resumen, style = Tipo.cuerpo, color = p.texto, traducir = false)
                else if (ocupada) {
                    Text(Subida.avance.orEmpty(), style = Tipo.cuerpo, color = p.texto, traducir = false)
                    val musa by a.musa.tarea.collectAsState()
                    musa?.let {
                        Text(it, style = Tipo.pequeno, color = p.tenue, traducir = false)
                        Spacer(Modifier.height(8.dp))
                        if (Subida.parar) Text("Se detiene al terminar esta parte.", style = Tipo.pequeno, color = p.tenue)
                        else Boton("Detener la Musa") { Subida.parar = true }
                    }
                }
                else {
                    Text("Word, PDF, texto, Markdown, ODT, RTF, AO3 (HTML), imágenes y proyectos .codice.", style = Tipo.pequeno, color = p.tenue)
                    Spacer(Modifier.height(10.dp))
                    Etiqueta("Novela", Modifier.padding(bottom = 4.dp))
                    Fila {
                        remember(a.biblioteca.aperturas) { a.biblioteca.lista().filter { !it.ilegible } }.forEach { n ->
                            Chip(n.titulo, elegido(n.id == a.repo.base.name), traducir = false) {
                                Subida.archivos = Subida.archivos.map { it.copy(de = "") }
                                a.biblioteca.abrir(n.id)
                            }
                        }
                    }
                    if (pr.historias.size > 1 && Subida.archivos.any { it.clase == Clase.CAPITULOS }) {
                        Etiqueta("Historia", Modifier.padding(top = 10.dp, bottom = 4.dp))
                        Fila { pr.historias.forEach { h -> Chip((if (h.au) "AU · " else "") + h.titulo, elegido(h.id == pr.historia?.id), traducir = false) { a.repo.elegirHistoria(h.id) } } }
                    }
                    Subida.archivos.forEach { s ->
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text(s.nombre, style = Tipo.fuerte, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f), traducir = false)
                            Text("Quitar", style = Tipo.pequeno, color = p.acento, modifier = Modifier.toque { Subida.archivos = Subida.archivos.filter { it.uri != s.uri } }.padding(start = 8.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        when (s.clase) {
                            Clase.OTRO -> Text("No sé leer ese tipo de archivo: no se subirá.", style = Tipo.pequeno, color = p.naranja)
                            Clase.PROYECTO -> Text("Proyecto de Códice: se añade a tus novelas.", style = Tipo.diminuto, color = p.tenue)
                            Clase.FOTO -> Fila {
                                val auto = fichaDeFoto(pr.entidades.filter { it.tipo != TipoEntidad.DOCUMENTO && it.tipo != TipoEntidad.NOTA }.map { it.id to it.nombres }, s.base)
                                Chip(if (auto == null) "Automático: ficha nueva «${s.base}»" else "Automático: ${pr.entidad(auto)?.nombre}", elegido(s.de.isEmpty()), traducir = false) { cambiar(s, s.copy(de = "")) }
                                pr.entidades.filter { !it.propuesta && it.tipo != TipoEntidad.DOCUMENTO && it.tipo != TipoEntidad.NOTA }.forEach { e ->
                                    Chip(e.nombre, elegido(s.de == e.id), traducir = false) { cambiar(s, s.copy(de = e.id)) }
                                }
                            }
                            else -> {
                                Fila { listOf(Clase.CAPITULOS, Clase.FICHA, Clase.MUNDO).forEach { c -> Chip(c.etiqueta, elegido(s.clase == c)) { cambiar(s, s.copy(clase = c)) } } }
                                if (s.clase == Clase.FICHA) Fila { tiposSubibles.forEach { t -> Chip(t.etiqueta, elegido(s.tipo == t)) { cambiar(s, s.copy(tipo = t)) } } }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val foco = androidx.compose.ui.platform.LocalFocusManager.current
                    // Suelta el foco: con los archivos ya puestos, Enter es «Subir», no volver a elegir.
                    Boton(if (Subida.archivos.isEmpty()) "Elegir archivos" else "Añadir más", icono = Iconos.importar) { foco.clearFocus(); elegir() }
                }
            }
        },
        confirmButton = {
            if (Subida.resumen != null) Confirmar("Listo") { Subida.abierta = false }
            else if (!ocupada && Subida.archivos.any { it.clase != Clase.OTRO }) Confirmar("Subir") {
                val lista = Subida.archivos
                Subida.avance = "Leyendo…"
                Subida.parar = false
                a.alcance.launch {
                    val r = runCatching { subir(a, lista) }.getOrElse { "No se pudo: ${it.message}" }
                    withContext(Dispatchers.Main) { Subida.archivos = emptyList(); Subida.resumen = r; Subida.avance = null }
                }
            }
        },
        dismissButton = { if (!ocupada && Subida.resumen == null) TextButton(onClick = { Subida.abierta = false }) { Text("Cancelar", color = p.tenue) } },
    )
}

@Composable
private fun Fila(contenido: @Composable () -> Unit) = FilaDeChips(Modifier.padding(bottom = 4.dp), 6.dp, contenido)
