package com.saerling.codice.ia

import com.saerling.codice.datos.Aviso
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.EstadoEscena
import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.Evento
import com.saerling.codice.datos.Hecho
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.formato.FichaImportada
import com.saerling.codice.formato.MundoImportado
import com.saerling.codice.formato.Organizador
import com.saerling.codice.util.Json
import com.saerling.codice.util.Texto
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import com.saerling.codice.util.textos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Lo único que la Musa necesita del motor: texto de entrada, texto de salida. */
interface GeneradorTexto {
    val listo: Boolean
    suspend fun generar(sistema: String, prompt: String, temperatura: Double = 0.2, alAvanzar: ((String) -> Unit)? = null): String
}

/** Plantillas de assets/prompts con huecos {{nombre}}. Son las mismas con las que se entrena el modelo. */
class Prompts(private val leer: (String) -> String) {
    private val cache = HashMap<String, String>()
    private fun plantilla(nombre: String) = cache.getOrPut(nombre) { leer("$nombre.txt") }
    val sistema: String get() = plantilla("sistema")
    fun llenar(nombre: String, valores: Map<String, String>): String {
        var t = plantilla(nombre)
        valores.forEach { (k, v) -> t = t.replace("{{$k}}", v) }
        return t
    }
}

data class MensajeChat(
    val deAutor: Boolean,
    val texto: String,
    val citas: List<String> = emptyList(),
    val soloEnFichas: List<String> = emptyList(),
    val herramientas: List<String> = emptyList(),
    val fuentes: List<String> = emptyList(),
)

data class ResultadoRevision(val sinopsis: String, val nuevas: Int, val hechos: Int, val avisos: Int)

class Musa(
    private val proveedor: () -> Repositorio,
    private val generador: GeneradorTexto,
    private val prompts: Prompts,
    private val herramientas: Herramientas = Herramientas(),
) {
    constructor(repo: Repositorio, generador: GeneradorTexto, prompts: Prompts) : this({ repo }, generador, prompts)

    /** El proyecto abierto ahora (cambia al elegir otro en la biblioteca). */
    private val repo: Repositorio get() = proveedor()

    private val _tarea = MutableStateFlow<String?>(null)
    /** Qué está haciendo la Musa ahora (null = libre). */
    val tarea: StateFlow<String?> = _tarea.asStateFlow()

    private val _chat = MutableStateFlow<List<MensajeChat>>(emptyList())
    val chat: StateFlow<List<MensajeChat>> = _chat.asStateFlow()

    private val _parcial = MutableStateFlow("")
    /** Texto que el modelo va generando (para mostrar que está trabajando). */
    val parcial: StateFlow<String> = _parcial.asStateFlow()

    val disponible: Boolean get() = generador.listo

    private val p: Proyecto get() = repo.actual

    // =============================================================
    // Revisión completa de una escena: análisis + hechos + continuidad
    // =============================================================

    suspend fun revisarEscena(escenaId: String): ResultadoRevision = ocupada("Leyendo ${p.codigo(escenaId)}") {
        val escena = p.escena(escenaId) ?: error("No existe la escena")
        val codigo = p.codigo(escenaId)
        val texto = repo.texto(escenaId)
        if (Texto.contarPalabras(texto) < 20) return@ocupada ResultadoRevision("", 0, 0, 0)
        val partes = Texto.partes(texto)

        // 1) Análisis: sinopsis, POV, eventos y entidades nuevas. Una escena larga se lee entera, por partes.
        val analisis = juntar(porPartes(codigo, partes) { parte -> pedirJson(
            "analizar_escena",
            mapOf(
                "proyecto" to contextoProyecto(),
                "existentes" to p.entidades.joinToString("; ") { e -> e.nombres.joinToString(" / ") + " (${e.tipo.etiqueta})" },
                "id" to codigo,
                "escena" to parte,
            ),
        ) })
        var nuevas = 0
        var sinopsis = ""
        if (analisis != null) {
            sinopsis = analisis.texto("tarjeta")
            val pov = analisis.texto("pov")
            repo.editarEscena(escenaId) { e ->
                e.copy(
                    sinopsis = if (!e.sinopsisMusa && e.sinopsis.isNotBlank()) e.sinopsis else sinopsis.ifBlank { e.sinopsis },
                    sinopsisMusa = if (!e.sinopsisMusa && e.sinopsis.isNotBlank()) false else sinopsis.isNotBlank(),
                    pov = e.pov.ifBlank { pov },
                )
            }
            val propuestas = analisis.objetos("nuevas").mapNotNull { n ->
                val nombre = n.texto("nombre").trim()
                if (nombre.isBlank() || p.entidadPorNombre(nombre) != null) null
                else Entidad(Texto.nuevoId(), nombre, TipoEntidad.desde(n.texto("tipo")), n.texto("descripcion"), propuesta = true, origen = escenaId)
            }.distinctBy { Texto.normalizar(it.nombre) }
            nuevas = propuestas.size
            val eventos = analisis.objetos("eventos").mapNotNull { v ->
                val t = v.texto("titulo").trim()
                if (t.isBlank() || p.eventos.any { Texto.normalizar(it.titulo) == Texto.normalizar(t) }) null
                else Evento(Texto.nuevoId(), t, v.texto("momento"), 0.0, escenaId, deMusa = true)
            }
            repo.actualizar { pr ->
                val base = pr.eventos.filter { it.escenaId == escenaId }.maxOfOrNull { it.orden }
                    ?: ordenSegunManuscrito(pr, escenaId)
                pr.copy(
                    entidades = pr.entidades + propuestas,
                    eventos = pr.eventos + eventos.mapIndexed { i, ev -> ev.copy(orden = base + (i + 1) * 0.01) },
                )
            }
        }

        // 2) Hechos explícitos de la escena.
        val mencionadas = entidadesEn(texto)
        val hechosJson = porPartes(codigo, partes) { parte -> pedirJson("extraer_hechos", mapOf("fichas" to fichas(entidadesEn(parte)), "id" to codigo, "escena" to parte)) }
        val confirmarSolo = escena.estado == EstadoEscena.FINAL
        val nuevosHechos = hechosJson.flatMap { it.objetos("hechos") }.distinctBy { Texto.normalizar(it.texto("entidad") + "|" + it.texto("texto")) }.mapNotNull { h ->
            val ent = p.entidadPorNombre(h.texto("entidad")) ?: return@mapNotNull null
            val t = h.texto("texto").trim()
            if (t.isBlank()) return@mapNotNull null
            if (p.hechos.any { it.entidadId == ent.id && Texto.normalizar(it.texto) == Texto.normalizar(t) }) return@mapNotNull null
            Hecho(Texto.nuevoId(), ent.id, t, h.texto("cita"), escenaId, if (confirmarSolo) EstadoHecho.CONFIRMADO else EstadoHecho.PROPUESTO)
        }
        if (nuevosHechos.isNotEmpty()) repo.actualizar { it.copy(hechos = it.hechos + nuevosHechos) }

        // 3) Continuidad contra el canon y las reglas.
        val idsMencionadas = mencionadas.map { it.id }.toSet()
        val canon = p.hechos.filter {
            it.entidadId in idsMencionadas && it.escenaId != escenaId &&
                (it.estado == EstadoHecho.CONFIRMADO || it.estado == EstadoHecho.INTENCIONAL)
        }
        val sistemas = p.entidades.filter { it.tipo == TipoEntidad.SISTEMA && !it.propuesta }
        var avisos = 0
        if (nuevosHechos.isNotEmpty() && (canon.isNotEmpty() || sistemas.isNotEmpty())) {
            val cont = pedirJson(
                "continuidad",
                mapOf(
                    "canon" to canon.joinToString("\n") { h -> "- [F:${p.entidad(h.entidadId)?.nombre}] ${h.texto} (${if (h.escenaId.isBlank()) "ficha" else p.codigo(h.escenaId)})" },
                    "reglas" to reglas(sistemas),
                    "id" to codigo,
                    "nuevos" to nuevosHechos.joinToString("\n") { h -> "- [F:${p.entidad(h.entidadId)?.nombre}] ${h.texto} — «${h.cita}»" },
                ),
            )
            val lista = cont?.objetos("avisos").orEmpty().mapNotNull { a ->
                val tipo = when (Texto.normalizar(a.texto("veredicto"))) {
                    "contradiccion" -> TipoAviso.CONTRADICCION
                    "duda" -> TipoAviso.DUDA
                    "hueco" -> TipoAviso.HUECO
                    else -> return@mapNotNull null
                }
                val msg = a.texto("mensaje").trim()
                if (msg.isBlank() || p.avisos.any { it.escenaId == escenaId && Texto.normalizar(it.mensaje) == Texto.normalizar(msg) }) null
                else Aviso(Texto.nuevoId(), tipo, escenaId, msg, a.texto("pregunta"), a.textos("citas"), a.texto("hecho"), creado = System.currentTimeMillis())
            }
            avisos = lista.size
            if (lista.isNotEmpty()) repo.actualizar { it.copy(avisos = it.avisos + lista) }
        }

        repo.editarEscena(escenaId) { it.copy(analizada = System.currentTimeMillis()) }
        ResultadoRevision(sinopsis, nuevas, nuevosHechos.size, avisos)
    }

    /** Revisa en segundo plano las escenas cambiadas desde su último análisis. */
    suspend fun revisarPendientes(limite: Int = 5): Int {
        if (!generador.listo) return 0
        val pendientes = p.escenasOrdenadas().map { it.third }
            .filter { it.modificada > it.analizada && it.palabras >= 20 }
            .take(limite)
        pendientes.forEach { runCatching { revisarEscena(it.id) } }
        return pendientes.size
    }

    /** Ordena apuntes del autor en fichas. Lo que no sepa contestar se salta. */
    suspend fun organizar(texto: String, archivo: String, seguir: () -> Boolean = { true }, alLeer: (MundoImportado) -> Unit) = ocupada("Ordenando $archivo") {
        porPartes(archivo, Texto.partes(texto)) { parte ->
            if (!seguir()) return@porPartes null
            // Cada parte se guarda al salir: si una falla o se corta, lo anterior ya está.
            val r = runCatching { pedirJson(
                "organizar",
                mapOf("proyecto" to contextoProyecto(), "existentes" to p.entidades.filter { it.tipo != TipoEntidad.DOCUMENTO }.joinToString("; ") { it.nombre }.take(2000), "texto" to parte),
            ) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() ?: return@porPartes null
            alLeer(Organizador.juntar(MundoImportado(
                r.objetos("fichas").mapNotNull { f ->
                    val nombre = f.texto("nombre").trim()
                    if (nombre.isBlank() || nombre.length > 80) null
                    else FichaImportada(
                        nombre, TipoEntidad.desde(f.texto("tipo")), f.texto("descripcion").trim(),
                        f.objetos("campos").map { it.texto("campo").trim() to it.texto("valor").trim() }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() },
                        f.textos("reglas").filter { it.isNotBlank() },
                    )
                },
                r.objetos("eventos").map { it.texto("titulo").trim() to it.texto("momento").trim() },
            )))
            r
        }
    }

    // =============================================================
    // Lector beta y realismo
    // =============================================================

    /**
     * Diálogos que las reglas no pudieron atribuir: la Musa propone quién los dice.
     * Solo marca al hablante (no toca el texto). Devuelve cuántos asignó.
     */
    suspend fun atribuirDialogos(escenaId: String): Int = ocupada("Viendo quién habla") {
        val texto = repo.texto(escenaId)
        val personajes = p.personajes()
        val escena = p.escena(escenaId) ?: return@ocupada 0
        val dudosas = com.saerling.codice.estilo.Dialogos.analizar(texto, personajes, escena.dialogos).filter { it.hablanteId == null }
        if (dudosas.isEmpty() || personajes.isEmpty()) return@ocupada 0
        val hechas = HashSet<String>()
        var n = 0
        // En una escena larga, cada parte lleva sus propias líneas.
        porPartes(p.codigo(escenaId), Texto.partes(texto)) { parte ->
        val desde = texto.indexOf(parte)
        val aqui = dudosas.filter { it.inicio >= desde && it.fin <= desde + parte.length && it.huella !in hechas }.take(40)
        if (aqui.isEmpty()) return@porPartes null
        aqui.forEach { hechas.add(it.huella) }
        val r = pedirJson(
            "dialogos",
            mapOf(
                "personajes" to personajes.joinToString("\n") { "- ${it.nombre}" + if (it.alias.isNotEmpty()) " (también: ${it.alias.joinToString()})" else "" },
                "escena" to parte,
                "lineas" to aqui.mapIndexed { i, l -> "${i + 1}. ${texto.substring(l.inicio, l.fin).take(200)}" }.joinToString("\n"),
            ),
        ) ?: return@porPartes null
        r.objetos("lineas").forEach { o ->
            val i = (o["n"] as? Number)?.toInt()?.minus(1) ?: return@forEach
            val l = aqui.getOrNull(i) ?: return@forEach
            val e = p.entidadPorNombre(o.texto("habla")) ?: return@forEach
            repo.asignarDialogo(escenaId, l.huella, e.id)
            n++
        }
        r
        }
        n
    }

    suspend fun lectorBeta(escenaId: String): Int = ocupada("Leyendo como lector") {
        val codigo = p.codigo(escenaId)
        val cap = p.capituloDe(escenaId)
        val antes = cap?.escenas?.takeWhile { it.id != escenaId }?.joinToString(" ") { it.sinopsis }.orEmpty()
        val partes = Texto.partes(repo.texto(escenaId))
        val leidas = porPartes(codigo, partes) { parte ->
            val i = partes.indexOf(parte)
            val hilo = if (i == 0) antes.ifBlank { "(es la primera escena del capítulo)" } else "$antes (sigue la misma escena; antes: …${partes[i - 1].takeLast(600)})"
            pedirJson("lector_beta", mapOf("antes" to hilo, "id" to codigo, "escena" to parte), temperatura = 0.5)
        }
        if (leidas.isEmpty()) return@ocupada 0
        val obs = leidas.flatMap { r -> r.objetos("observaciones").map { it.texto("texto") } }.filter { it.isNotBlank() }.distinctBy { Texto.normalizar(it) } +
            listOfNotNull(leidas.last().texto("pregunta_del_lector").takeIf { it.isNotBlank() }?.let { "Pregunta del lector: $it" })
        repo.actualizar { pr ->
            pr.copy(
                avisos = pr.avisos.filterNot { it.escenaId == escenaId && it.tipo == TipoAviso.LECTOR } +
                    obs.map { Aviso(Texto.nuevoId(), TipoAviso.LECTOR, escenaId, it, creado = System.currentTimeMillis()) },
            )
        }
        obs.size
    }

    suspend fun realismo(escenaId: String): Int = ocupada("Revisando lógica y ciencia") {
        val codigo = p.codigo(escenaId)
        val leidas = porPartes(codigo, Texto.partes(repo.texto(escenaId))) { parte ->
            val prompt = prompts.llenar(
                "realismo",
                mapOf("mundo" to contextoProyecto() + "\n" + reglas(p.entidades.filter { it.tipo == TipoEntidad.SISTEMA }), "id" to codigo, "escena" to parte),
            )
            Json.objeto(conHerramientas(prompt, ArrayList(), 0.2))
        }
        if (leidas.isEmpty()) return@ocupada 0
        val obs = leidas.flatMap { it.objetos("observaciones") }.filter { it.texto("texto").isNotBlank() }.distinctBy { Texto.normalizar(it.texto("texto")) }
        repo.actualizar { pr ->
            pr.copy(
                avisos = pr.avisos.filterNot { it.escenaId == escenaId && it.tipo == TipoAviso.REALISMO } +
                    obs.map {
                        Aviso(
                            Texto.nuevoId(), TipoAviso.REALISMO, escenaId, it.texto("texto"),
                            citas = listOfNotNull(it.texto("fuente").takeIf { f -> f.isNotBlank() }), creado = System.currentTimeMillis(),
                        )
                    },
            )
        }
        obs.size
    }

    // =============================================================
    // Chat: preguntar al mundo (con herramientas)
    // =============================================================

    suspend fun preguntar(pregunta: String) {
        _chat.update { it + MensajeChat(true, pregunta) }
        val respuesta = try {
            ocupada("Pensando") { responder(pregunta) }
        } catch (e: Exception) {
            MensajeChat(false, "No pude responder: ${e.message}")
        }
        _chat.update { it + respuesta }
    }

    fun limpiarChat() = _chat.update { emptyList() }

    private suspend fun responder(pregunta: String): MensajeChat {
        val rec = RecuperadorPalabras().apply {
            indexar(
                p.escenasOrdenadas().flatMap { (cod, _, e) ->
                    Texto.parrafos(repo.texto(e.id)).mapIndexed { i, (_, t) -> Fragmento("$cod ¶${i + 1}", t) }
                },
            )
        }
        val pasajes = rec.buscar(pregunta, 8).joinToString("\n") { (f, _) -> "[${f.id}] ${f.texto}" }
        val ents = (entidadesEn(pregunta) + entidadesEn(pasajes)).distinctBy { it.id }.take(6)
        val historial = _chat.value.dropLast(1).takeLast(6).joinToString("\n") { m -> (if (m.deAutor) "Autor: " else "Musa: ") + Texto.recortar(m.texto, 300) }
        val taller = p.ajustes.modoTaller
        val prompt = prompts.llenar(
            "preguntar",
            mapOf(
                "proyecto" to contextoProyecto(),
                "fichas" to fichas(ents),
                "pasajes" to pasajes.ifBlank { "(no encontré pasajes relacionados)" },
                "historial" to historial,
                "pregunta" to pregunta,
                "modo" to if (taller) "Modo Taller: puedes proponer ideas, nombres o alternativas, marcadas como sugerencias."
                else "Modo Lector: no propongas texto para el libro.",
            ),
        )
        val registro = ArrayList<String>()
        val fuentes = ArrayList<String>()
        val salida = conHerramientas(prompt, registro, if (taller) 0.8 else 0.3, fuentes)
        val m = Json.objeto(salida)
        return if (m != null && m.containsKey("respuesta")) {
            MensajeChat(false, m.texto("respuesta"), m.textos("citas"), m.textos("solo_en_fichas"), registro, fuentes)
        } else {
            MensajeChat(false, salida.trim(), herramientas = registro, fuentes = fuentes)
        }
    }

    /** Bucle de herramientas: el modelo puede pedir hasta 3 antes de responder. */
    private suspend fun conHerramientas(
        promptInicial: String,
        registro: MutableList<String>,
        temperatura: Double,
        fuentes: MutableList<String> = ArrayList(),
        maxRondas: Int = 3,
    ): String {
        var prompt = promptInicial
        repeat(maxRondas) {
            val salida = generar(prompt, temperatura)
            val llamada = ProtocoloHerramientas.detectar(salida) ?: return salida
            val res = herramientas.ejecutar(llamada, p.ajustes.internet)
            registro.add("${llamada.nombre}: ${llamada.args.texto(if (llamada.nombre == "calcular") "expresion" else "consulta").ifBlank { llamada.comoJson() }}")
            res.fuente?.let { fuentes.add(it) }
            prompt += "\n<llamada>${llamada.comoJson()}</llamada>\n<resultado>${res.texto}</resultado>"
        }
        return generar("$prompt\nYa no hay más herramientas: responde ahora con el JSON final.", temperatura)
    }

    // =============================================================
    // Utilidades
    // =============================================================

    private suspend fun generar(prompt: String, temperatura: Double): String {
        check(generador.listo) { "La Musa no está cargada. Ve a Musa › Modelo." }
        _parcial.value = ""
        return generador.generar(prompts.sistema, prompt, temperatura) { _parcial.value = it }
    }

    private suspend fun pedirJson(plantilla: String, valores: Map<String, String>, temperatura: Double = 0.2): Map<String, Any?>? {
        val prompt = prompts.llenar(plantilla, valores)
        val salida = generar(prompt, temperatura)
        return Json.objeto(salida) ?: Json.objeto(generar("$prompt\nTu respuesta anterior no era JSON válido. Responde SOLO con el JSON.", 0.0))
    }

    /** Pasa cada parte de la escena por [leer] y dice por cuál va. Las que el modelo no supo contestar se saltan. */
    private suspend fun porPartes(codigo: String, partes: List<String>, leer: suspend (String) -> Map<String, Any?>?): List<Map<String, Any?>> {
        val que = _tarea.value
        return partes.mapIndexedNotNull { i, parte ->
            if (partes.size > 1) _tarea.value = "$que · parte ${i + 1} de ${partes.size}"
            leer(parte)
        }.also { _tarea.value = que }
    }

    /** Un solo análisis con lo de todas las partes: las sinopsis seguidas, y lo nuevo sin repetir. */
    private fun juntar(partes: List<Map<String, Any?>>): Map<String, Any?>? = when (partes.size) {
        0 -> null
        1 -> partes.first()
        else -> partes.first() + mapOf(
            "tarjeta" to partes.map { it.texto("tarjeta").trim() }.filter { it.isNotBlank() }.joinToString(" "),
            "pov" to partes.map { it.texto("pov") }.firstOrNull { it.isNotBlank() }.orEmpty(),
            "nuevas" to partes.flatMap { it.objetos("nuevas") },
            "eventos" to partes.flatMap { it.objetos("eventos") }.distinctBy { Texto.normalizar(it.texto("titulo")) },
        )
    }

    private suspend fun <T> ocupada(que: String, bloque: suspend () -> T): T {
        _tarea.value = que
        return try {
            bloque()
        } finally {
            _tarea.value = null
            _parcial.value = ""
        }
    }

    private fun contextoProyecto(): String = "${p.titulo} · ${p.genero}. ${p.resumen}".trim()

    private fun entidadesEn(texto: String): List<Entidad> {
        val norm = Texto.normalizar(texto)
        return p.entidades.filter { e -> !e.propuesta && e.tipo != TipoEntidad.DOCUMENTO && e.nombres.any { n -> n.length > 2 && norm.contains(Texto.normalizar(n)) } }
    }

    private fun fichas(entidades: List<Entidad>): String = entidades.joinToString("\n") { e ->
        val hechos = p.hechos.filter { it.entidadId == e.id && it.estado != EstadoHecho.DESCARTADO }
            .joinToString("; ") { it.texto }
        "[F:${e.nombre}] (${e.tipo.etiqueta}) ${e.descripcion}" +
            (if (e.reglas.isNotEmpty()) " Reglas: " + e.reglas.joinToString(" ") else "") +
            (if (hechos.isNotBlank()) " Hechos: $hechos" else "")
    }.ifBlank { "(sin fichas relacionadas)" }

    private fun reglas(sistemas: List<Entidad>): String = sistemas.joinToString("\n") { s ->
        s.reglas.mapIndexed { i, r -> "[R:${s.nombre}#${i + 1}] $r" }.joinToString("\n").ifBlank { "[R:${s.nombre}] ${s.descripcion}" }
    }.ifBlank { "(sin reglas)" }

    private fun ordenSegunManuscrito(pr: Proyecto, escenaId: String): Double {
        val orden = pr.escenasOrdenadas().map { it.third.id }
        val idx = orden.indexOf(escenaId)
        val previos = pr.eventos.filter { ev -> orden.indexOf(ev.escenaId) in 0 until idx }
        return previos.maxOfOrNull { it.orden } ?: 0.0
    }
}
