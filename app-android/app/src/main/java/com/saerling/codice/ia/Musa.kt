package com.saerling.codice.ia

import com.saerling.codice.datos.Aviso
import com.saerling.codice.datos.Capitulo
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.Escena
import com.saerling.codice.datos.EstadoEscena
import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.Evento
import com.saerling.codice.datos.Hecho
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.datos.VINCULOS_AL_REVES
import com.saerling.codice.datos.vinculoConSentido
import com.saerling.codice.formato.FichaImportada
import com.saerling.codice.formato.MundoImportado
import com.saerling.codice.formato.Organizador
import com.saerling.codice.util.Json
import com.saerling.codice.util.Texto
import com.saerling.codice.util.lista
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

    /** Igual, pero el modelo piensa antes de contestar, si sabe hacerlo. Tarda más: para cuentas y lógica. */
    suspend fun razonar(sistema: String, prompt: String, temperatura: Double = 0.2, alAvanzar: ((String) -> Unit)? = null): String =
        generar(sistema, prompt, temperatura, alAvanzar)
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
        val partes = partesDe(texto)

        // 1) Análisis: sinopsis, POV, eventos y entidades nuevas. Una escena larga se lee entera, por partes.
        val analisis = juntar(porPartes(codigo, partes) { parte -> pedirJson(
            "analizar_escena",
            mapOf(
                "proyecto" to contextoProyecto(),
                "existentes" to Texto.recortar(
                    // Primero las que salen en esta parte: si no caben todas, que falten las otras.
                    entidadesEn(parte).let { aqui -> aqui + p.entidades.filter { it !in aqui } }.joinToString("; ") { e -> e.nombres.joinToString(" / ") + " (${e.tipo.etiqueta})" },
                    cupo(1200) - parte.length,
                ),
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
        val hechosJson = porPartes(codigo, partes) { parte -> pedirJson("extraer_hechos", mapOf("fichas" to fichas(entidadesEn(parte), cupo(1800) - parte.length), "id" to codigo, "escena" to parte)) }
        val confirmarSolo = escena.estado == EstadoEscena.FINAL
        val nuevosHechos = hechosJson.flatMap { it.objetos("hechos") }.distinctBy { Texto.normalizar(it.texto("entidad") + "|" + it.texto("texto")) }.mapNotNull { h ->
            val ent = p.entidadPorNombre(h.texto("entidad")) ?: return@mapNotNull null
            val t = h.texto("texto").trim()
            // Un hecho nuevo sale de la escena: sin una frase suya que lo sostenga, es la ficha repetida o un invento.
            if (t.isBlank() || !estaEn(h.texto("cita"), texto)) return@mapNotNull null
            if (p.hechos.any { it.entidadId == ent.id && Texto.normalizar(it.texto) == Texto.normalizar(t) }) return@mapNotNull null
            Hecho(Texto.nuevoId(), ent.id, t, h.texto("cita"), escenaId, if (confirmarSolo) EstadoHecho.CONFIRMADO else EstadoHecho.PROPUESTO)
        }
        if (nuevosHechos.isNotEmpty()) repo.actualizar { it.copy(hechos = it.hechos + nuevosHechos) }

        // 3) Continuidad contra el canon y las reglas. El canon son los hechos confirmados y lo que dicen las fichas;
        // la Musa los compara con el texto mismo, no solo con los hechos que alcanzó a sacar de él.
        // Cada línea del canon y cada regla lleva su número y de dónde salió, para revisarlas una por una. Las que no
        // caben de una vez van en otra pasada: ninguna se queda sin mirar por ser la número treinta y uno.
        val sistemas = p.entidades.filter { it.tipo == TipoEntidad.SISTEMA && !it.propuesta }
        val deReglas = sistemas.flatMap { s -> s.reglas.mapIndexed { i, r -> trozos(r).map { Linea("${s.nombre}: $it", "R:${s.nombre}#${i + 1}", true) } }.flatten().ifEmpty { trozos(s.descripcion).map { Linea("${s.nombre}: $it", "F:${s.nombre}", true) } } }
        val leidas = ArrayList<Pair<List<Linea>, Map<String, Any?>>>()
        porPartes(codigo, partes) { parte ->
            val aqui = entidadesEn(parte)
            val ids = aqui.map { it.id }.toSet()
            val canon = p.hechos.filter { it.entidadId in ids && it.escenaId != escenaId && (it.estado == EstadoHecho.CONFIRMADO || it.estado == EstadoHecho.INTENCIONAL) }
                .flatMap { h -> trozos(h.texto).map { Linea("${p.entidad(h.entidadId)?.nombre}: $it", if (h.escenaId.isBlank()) "F:${p.entidad(h.entidadId)?.nombre}" else p.codigo(h.escenaId)) } }
            val deFichas = aqui.filter { it.tipo != TipoEntidad.SISTEMA }.flatMap { e -> datos(e, conRol = false).map { Linea("${e.nombre}: $it", "F:${e.nombre}") } }
            for (grupo in pasadas(canon + deFichas + deReglas, cupo(300) - parte.length)) {
                fun numeradas(reglas: Boolean) = grupo.withIndex().filter { it.value.regla == reglas }.joinToString("\n") { (i, l) -> "${i + 1}. ${l.texto}" }
                pedirJson(
                    "continuidad",
                    mapOf(
                        "canon" to numeradas(false).ifBlank { "(sin hechos confirmados)" },
                        "reglas" to numeradas(true).ifBlank { "(sin reglas)" },
                        "id" to codigo,
                        "escena" to parte,
                    ),
                )?.let { leidas.add(grupo to it) }
            }
            null
        }
        var avisos = 0
        if (leidas.isNotEmpty()) {
            val hechosDeAqui = p.hechos.filter { it.escenaId == escenaId && it.cita.isNotBlank() }
            val lista = leidas.flatMap { (grupo, r) -> (r.objetos("lineas") + r.objetos("reglas") + huecos(r)).map { grupo to it } }.mapNotNull { (grupo, a) ->
                val hueco = Texto.normalizar(a.texto("choca")).trim() == "hueco"
                // A veces pone en «huecos» lo que va contra una regla, y dice cuál.
                val n = (a["n"] as? Number)?.toInt() ?: Regex("regla (\\d+)").find(Texto.normalizar(a.texto("mensaje")))?.groupValues?.get(1)?.toIntOrNull()
                val linea = n?.let { grupo.getOrNull(it - 1) }
                val tipo = when (Texto.normalizar(a.texto("choca")).trim()) {
                    "si", "true" -> TipoAviso.CONTRADICCION
                    "quiza", "duda" -> TipoAviso.DUDA
                    "hueco" -> if (linea != null) TipoAviso.CONTRADICCION else TipoAviso.HUECO
                    else -> return@mapNotNull null
                }
                if (linea == null && !hueco) return@mapNotNull null
                val dice = a.texto("dice")
                val msg = a.texto("mensaje").trim().replace(Regex("^(Contradicci[oó]n|Choque|Duda)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\(?[Rr]egla (\\d+)\\)?")) { m -> m.groupValues[1].toIntOrNull()?.let { grupo.getOrNull(it - 1) }?.let { "regla «${it.texto.substringAfter(": ").trim('.')}»" } ?: "regla" }
                    .trim().ifBlank { linea?.let { "${it.texto}. Aquí dice: «${Texto.recortar(dice.trim('«', '»', '"', ' '), 160)}»" }.orEmpty() }
                // Un choque señala una frase de la escena, y no «avisa» de que algo coincide o de que no se menciona.
                val sostenido = if (dice.isBlank()) a.texto("mensaje").isNotBlank() && (linea != null || propias(msg).count { it in Texto.normalizar(texto) } >= 2) else estaEn(dice, texto) || (hueco && linea != null)
                if (!sostenido || msg.isBlank() || SIN_CHOQUE.containsMatchIn(Texto.normalizar(msg))) return@mapNotNull null
                // El hecho de esta escena del que habla. Si ya dijiste que es a propósito, no se vuelve a avisar.
                val suyos = if (dice.isBlank()) emptyList() else Texto.normalizar(dice).let { d -> hechosDeAqui.filter { h -> Texto.normalizar(h.cita).let { it in d || d in it } } }
                val citas = listOfNotNull(linea?.cita, codigo)
                val aProposito = suyos.filter { it.estado == EstadoHecho.INTENCIONAL }
                // Con varios datos en la misma frase, solo calla lo que habla del que marcaste.
                val callado = aProposito.isNotEmpty() && ((propias(msg) + propias(linea?.texto.orEmpty())).let { de -> aProposito.any { h -> propias(h.texto).any { it in de } } } ||
                    p.avisos.any { v -> v.escenaId == escenaId && v.resuelto && v.citas.firstOrNull() == linea?.cita && aProposito.any { it.texto == v.hecho } })
                if (callado || p.avisos.any { it.escenaId == escenaId && yaDicho(it, msg, citas) }) null
                else Aviso(Texto.nuevoId(), tipo, escenaId, msg, a.texto("pregunta"), citas, suyos.firstOrNull { it.estado != EstadoHecho.DESCARTADO }?.texto.orEmpty(), creado = System.currentTimeMillis())
            }.distinctBy { Texto.normalizar(it.mensaje) }
            avisos = lista.size
            if (lista.isNotEmpty()) repo.actualizar { it.copy(avisos = it.avisos + lista) }
        }

        repo.editarEscena(escenaId) { it.copy(analizada = System.currentTimeMillis()) }
        ResultadoRevision(sinopsis, nuevas, nuevosHechos.size, avisos)
    }

    /** Revisa en segundo plano las escenas cambiadas desde su último análisis. Una que falle no deja sin turno a las demás. */
    suspend fun revisarPendientes(limite: Int = 5): Int {
        if (!generador.listo) return 0
        var bien = 0
        var fallos = 0
        for (e in p.escenasOrdenadas().map { it.third }.filter { it.modificada > it.analizada && it.palabras >= 20 }) {
            if (bien >= limite || fallos >= limite + 10) break
            try { revisarEscena(e.id); bien++ } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Throwable) { fallos++ }
        }
        return bien
    }

    /** Una regla larguísima se revisa entera, en varias líneas. */
    private fun trozos(t: String): List<String> = if (t.isBlank()) emptyList() else Texto.partes(t.trim(), 400, 0).map { it.trim() }.filter { it.isNotEmpty() }

    /** El prompt no le dice al modelo qué lleva un hueco (con más explicación, el modelo pequeño se pierde): se lee como venga. */
    private fun huecos(r: Map<String, Any?>): List<Map<String, Any?>> = r.lista("huecos").mapNotNull { h ->
        val m = (h as? Map<*, *>)?.entries?.associate { "${it.key}" to it.value } ?: (h as? String)?.takeIf { it.isNotBlank() }?.let { mapOf("mensaje" to it) } ?: return@mapNotNull null
        val msg = m.texto("mensaje").ifBlank { listOf("hueco", "texto", "descripcion", "pregunta").firstNotNullOfOrNull { k -> m.texto(k).takeIf { it.isNotBlank() } }.orEmpty() }
        m + mapOf("mensaje" to msg, "choca" to "hueco")
    }

    private class Linea(val texto: String, val cita: String, val regla: Boolean = false)

    /** Reparte las líneas en pasadas que caben en [cupo] letras, contando lo que la Musa escribe de vuelta por cada una. */
    private fun pasadas(lineas: List<Linea>, cupo: Int): List<List<Linea>> {
        val res = ArrayList<ArrayList<Linea>>()
        var gasto = 0
        for (l in lineas) {
            val cuesta = l.texto.length * 2 + 200
            if (res.isEmpty() || res.last().size >= MAX_LINEAS || gasto + cuesta > cupo) { res.add(ArrayList()); gasto = 0 }
            res.last().add(l); gasto += cuesta
        }
        return res
    }

    /** Las palabras con contenido de una frase, sin los nombres de las fichas. */
    private fun propias(s: String): Set<String> {
        val nombres = p.entidades.flatMap { it.nombres }.flatMap { Texto.normalizar(it).split(' ') }.toSet()
        return Texto.palabra.findAll(Texto.normalizar(s)).map { it.value }.filter { it.length > 3 && it !in nombres && it !in SIN_PESO }.toSet()
    }

    /** ¿Ese aviso ya salió, aunque ahora venga con otras palabras? */
    private fun yaDicho(viejo: Aviso, msg: String, citas: List<String>): Boolean {
        if (Texto.normalizar(viejo.mensaje) == Texto.normalizar(msg)) return true
        if (viejo.citas.firstOrNull() != citas.firstOrNull()) return false
        // «Tiene 16 años y aquí 20» no es «tiene 3 hermanos y aquí 2», por mucho que se parezcan.
        fun cifras(s: String) = Regex("\\d+").findAll(s).map { it.value }.toSet()
        if (cifras(viejo.mensaje) != cifras(msg)) return false
        val a = propias(viejo.mensaje); val b = propias(msg)
        return a.isNotEmpty() && (a intersect b).size * 4 >= (a union b).size * 3
    }

    /** Ordena apuntes del autor en fichas. Lo que no sepa contestar se salta. */
    suspend fun organizar(texto: String, archivo: String, seguir: () -> Boolean = { true }, alLeer: (MundoImportado) -> Unit) = ocupada("Ordenando $archivo") {
        porPartes(archivo, partesDe(texto)) { parte ->
            if (!seguir()) return@porPartes null
            // Cada parte se guarda al salir: si una falla o se corta, lo anterior ya está.
            val r = runCatching { pedirJson(
                "organizar",
                mapOf("proyecto" to contextoProyecto(), "existentes" to p.entidades.filter { e -> e.tipo != TipoEntidad.DOCUMENTO && e.nombres.any { nombrada(it, parte) } }.joinToString("; ") { it.nombre }.take(2000).ifBlank { "(ninguna)" }, "texto" to parte),
            ) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() ?: return@porPartes null
            alLeer(Organizador.juntar(MundoImportado(
                r.objetos("fichas").mapNotNull { f ->
                    val nombre = f.texto("nombre").trim()
                    // Una ficha sale de los apuntes: las que ya existen y aquí nadie nombra no se repiten.
                    if (nombre.isBlank() || nombre.length > 80 || !nombrada(nombre, parte)) null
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
        porPartes(p.codigo(escenaId), partesDe(texto)) { parte ->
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
        val antes = cap?.escenas?.takeWhile { it.id != escenaId }?.joinToString(" ") { it.sinopsis }.orEmpty().takeLast(cupo(2500) / 3)
        val partes = partesDe(repo.texto(escenaId))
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
        val leidas = porPartes(codigo, partesDe(repo.texto(escenaId))) { parte ->
            val prompt = prompts.llenar(
                "realismo",
                mapOf("mundo" to contextoProyecto() + "\n" + Texto.recortar(reglas(p.entidades.filter { it.tipo == TipoEntidad.SISTEMA }), (cupo(2000) - parte.length).coerceAtLeast(600)), "id" to codigo, "escena" to parte),
            )
            Json.deModelo(conHerramientas(prompt, ArrayList(), 0.2, razonando = true))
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
        paraCorregir(pregunta)?.let { (pedido, suyo) -> corregir(pregunta, pedido, suyo)?.let { return it } }
        // «¿Y qué esconde?» solo se entiende con la pregunta de antes.
        val previa = if (pregunta.length < 60) _chat.value.dropLast(1).lastOrNull { it.deAutor }?.texto.orEmpty() else ""
        val saludo = SALUDO.containsMatchIn(Texto.normalizar(pregunta).trim(' ', '¿', '¡'))
        // Lo que cabe se reparte: primero tu pregunta, y del resto casi la mitad para el libro.
        val dicho = Texto.recortar(pregunta, cupo(900) * 3 / 5)
        val queda = cupo(900) - dicho.length
        val pasajes = if (saludo) "" else pasajesPara(pregunta, previa, (queda * 45 / 100).coerceAtMost(9000))
        val ents = (entidadesEn(pregunta) + entidadesEn(previa) + entidadesEn(pasajes)).distinctBy { it.id }.take(8)
        val otras = p.entidades.filter { !it.propuesta && it.tipo != TipoEntidad.DOCUMENTO && it !in ents }
            .joinToString("; ") { "${it.nombre} (${it.tipo.etiqueta})" }
        val historial = _chat.value.dropLast(1).takeLast(6).joinToString("\n") { m -> (if (m.deAutor) "Autor: " else "Musa: ") + Texto.recortar(m.texto, (queda / 33).coerceIn(120, 600)) }
        val taller = p.ajustes.modoTaller
        val prompt = prompts.llenar(
            "preguntar",
            mapOf(
                "proyecto" to contextoProyecto(),
                "fichas" to fichas(ents, queda * 3 / 10) + if (otras.isBlank()) "" else "\nOtras fichas del autor: ${Texto.recortar(otras, (queda / 25).coerceAtMost(800))}",
                "pasajes" to pasajes.ifBlank { "(no encontré pasajes relacionados)" },
                "historial" to historial,
                "pregunta" to dicho,
                "modo" to if (taller) "Modo Taller: puedes proponer ideas, nombres o alternativas, y corregir el texto que el autor te pase. Son sugerencias: el autor decide. Que nazcan de lo que ya pasó en su historia, con nombres y detalles suyos, no ideas que sirvan para cualquier libro."
                else "Modo Lector: no propongas texto para el libro.",
            ),
        )
        val registro = ArrayList<String>()
        val fuentes = ArrayList<String>()
        val salida = conHerramientas(prompt, registro, if (taller) 0.8 else 0.3, fuentes)
        val m = Json.deModelo(salida)
        val aviso = if (dicho.length < pregunta.length) "\n\nOjo: tu mensaje era muy largo y solo leí el comienzo. Pásame el resto aparte." else ""
        return if (m != null && m["respuesta"] != null) {
            val (t, enMedio) = sinCodigos(enTexto(m["respuesta"]))
            MensajeChat(false, t + aviso, (codigos(m, "citas") + enMedio).distinct(), frases(m, "solo_en_fichas"), registro, fuentes)
        } else {
            MensajeChat(false, salida.replace(Regex("```(json)?"), "").trim() + aviso, herramientas = registro, fuentes = fuentes)
        }
    }

    /**
     * Si te está pasando un texto para que lo corrijas, el pedido y el texto. Hace falta el texto pegado (entre comillas o
     * después de dos puntos) y que lo pida: «¿por qué la maestra corrige a Kaelen?» es una pregunta sobre el libro.
     */
    private fun paraCorregir(pregunta: String): Pair<String, String>? {
        fun pide(x: String) = Texto.normalizar(x).trim().let { it.length < 300 && CORREGIR.containsMatchIn(it) && !OPINAR.containsMatchIn(it) }
        val todo = pregunta.trim()
        // Entre comillas, si no son las de un diálogo de adentro.
        val citado = Regex("^([^«\"“]{0,300})[«\"“](.{40,})[»\"”]([^»\"”]{0,300})$", RegexOption.DOT_MATCHES_ALL).find(todo)?.destructured?.takeIf { (_, dentro, _) ->
            var abiertas = 1
            (todo.first { it in "«“\"" } != '"' || '"' !in dentro) && dentro.all { c -> if (c in "«“") abiertas++ else if (c in "»”") abiertas--; abiertas > 0 }
        }
        citado?.let { (antes, dentro, despues) ->
            val solas = antes.substringAfterLast('\n').substringAfterLast(':').isBlank() && (despues.none { it.isLetterOrDigit() } || Regex("^\\W*y (me |luego |despues )?(di|expli|cuent|señal|senal|muestr|mostr)\\w*").containsMatchIn(Texto.normalizar(despues)))
            if (solas && pide(antes) || antes.isBlank() && pide(despues)) return "$antes $despues".trim() to dentro.trim()
        }
        // El texto primero y el pedido en el último renglón.
        val fin = todo.lastIndexOf('\n')
        if (fin >= 40 && todo.length - fin < 120 && todo.substring(fin).trim().first() !in "—-–«“\"" && pide(todo.substring(fin))) return todo.substring(fin).trim() to todo.take(fin).trim()
        // Después de los dos puntos o en otro renglón, fuera de las comillas: el primer corte que deje delante el pedido.
        todo.take(300).withIndex().filter { it.value == ':' || it.value == '\n' }.forEach { (i, _) ->
            val texto = todo.substring(i + 1).trim()
            if (texto.length < 40 || todo.take(i).any { it in "«“\"" } || !pide(todo.take(i))) return@forEach
            // «Quiero corregir el capítulo 2: ¿por qué…?» habla del libro; no trae ningún texto.
            val senala = Regex("\\b(est[eao]|siguiente|parrafo|texto|frase|ortografia|tildes)\\b").containsMatchIn(Texto.normalizar(todo.take(i)))
            if (texto.length >= 300 || senala || !(texto.endsWith('?') || Regex("\\b(capitulo|libro|novela|final|escena)\\b").containsMatchIn(Texto.normalizar(todo.take(i))))) return todo.take(i).trim() to texto
        }
        // «¿Me corriges «…» y me dices qué cambió?»
        citado?.let { (antes, dentro, despues) -> if (antes.substringAfterLast('\n').substringAfterLast(':').length < 60 && pide("$antes $despues")) return "$antes $despues".trim() to dentro.trim() }
        return null
    }

    /** Corrige sin el libro al lado: con él delante, la Musa mete cosas del libro en tu párrafo. Uno largo va por partes. */
    private suspend fun corregir(pregunta: String, pedido: String, original: String): MensajeChat? {
        val trozos = Texto.partes(original, (cupo(300) * 2 / 5).coerceAtMost(8000), 0)
        val listos = ArrayList<String>()
        val cambios = ArrayList<String>()
        var sinCorregir = 0
        porPartes("", trozos) { trozo ->
            val m = pedirJson("corregir", mapOf(
                "pedido" to if (trozos.size == 1) pregunta else "${Texto.recortar(pedido, 300)}\n«${trozo.trim()}»",
                "modo" to if (p.ajustes.modoTaller) "Además de los errores, puedes aclarar una frase que se enrede, sin cambiarle el tono."
                else "Corrige solo errores: tildes, letras, puntuación, concordancia. No toques el estilo.",
            ), 0.1)
            val limpio = m?.let { pulir(enTexto(it["corregido"])) }.orEmpty()
            // Una respuesta que se cortó, se saltó un pedazo o lo repitió no es una corrección: ese trozo se queda como lo
            // escribiste, y se dice.
            val suyos = if (completo(trozo, limpio)) cambiosEntre(trozo, limpio) else null
            if (suyos == null) { listos.add(trozo.trim()); sinCorregir++ } else { listos.add(limpio); cambios.addAll(suyos) }
            null
        }
        if (sinCorregir == trozos.size) return if (trozos.size == 1 && original.length < 600) null else MensajeChat(false, "No pude corregirlo entero. Pásamelo en trozos más cortos.")
        // Las partes se unen como estaban: con el salto de línea o el espacio que las separaba.
        val corregido = listos.mapIndexed { i, x -> if (i == listos.lastIndex) x else x + (trozos[i].takeLastWhile { it.isWhitespace() } + trozos[i + 1].takeWhile { it.isWhitespace() }).ifEmpty { " " } }.joinToString("")
        val lista = cambios.distinct().let { if (it.size > 15) it.take(15) + "y ${it.size - 15} más" else it }
        return MensajeChat(
            false,
            corregido + (if (lista.isEmpty()) (if (sinCorregir == 0) "\n\nNo encontré nada que corregir." else "") else "\n\nQué cambié:\n" + lista.joinToString("\n") { "• $it" }) +
                (if (sinCorregir > 0) "\n\nOjo: $sinCorregir de ${trozos.size} partes quedaron sin revisar. Pásamelas aparte." else "") +
                // Si se tomó por pedido algo que era del texto, que se vea.
                if (pedido.length > 120 || trozos.size > 1) "\n\nEsto lo leí como tu pedido y no lo corregí: «${Texto.recortar(pedido, 200)}»" else "",
        )
    }

    /** ¿La corrección llega hasta el final y mide más o menos lo mismo? */
    private fun completo(antes: String, ahora: String): Boolean {
        fun palabras(s: String) = Texto.palabra.findAll(Texto.normalizar(s)).map { it.value }.toList()
        val a = palabras(antes); val b = palabras(ahora)
        if (b.isEmpty()) return false
        if (a.size > 25 && b.size * 100 !in a.size * 88..a.size * 120) return false
        val final = b.takeLast(5)
        return a.takeLast(3).let { f -> f.count { x -> final.any { it == x || (x.length > 3 && it.startsWith(x.take(3))) } } * 2 >= f.size }
    }

    /** Lo que a los modelos pequeños se les pasa siempre: «habían doce escalones», y los nombres de tus fichas sin tilde. */
    private fun pulir(t: String): String {
        var r = HABIAN.replace(t) { it.groupValues[1] + "abía" }
        p.entidades.filter { it.tipo == TipoEntidad.PERSONAJE || it.tipo == TipoEntidad.LUGAR }.flatMap { it.nombres }.flatMap { it.split(' ') }.distinct()
            .filter { it.length > 2 && it.first().isUpperCase() && Texto.normalizar(it) != it.lowercase() }
            .forEach { n -> r = Regex("(?<![\\p{L}])${Regex.escape(Texto.normalizar(n).replaceFirstChar { it.uppercase() })}(?![\\p{L}])").replace(r, Regex.escapeReplacement(n)) }
        return r
    }

    /**
     * Lo que la Musa lee del libro para contestar:
     *  - los capítulos que la pregunta nombra («el capítulo 2», «este capítulo», su título), enteros;
     *  - si pregunta por la historia en general, el recorrido de todos los capítulos y el último entero;
     *  - si no, los párrafos que hablan de eso, con el de antes y el de después para que se entiendan.
     * Un libro que apenas empieza cabe entero, y va entero: así no depende de que la pregunta use sus mismas palabras.
     */
    private fun pasajesPara(pregunta: String, previa: String, tope: Int): String {
        val todas = p.escenasOrdenadas().map { it to repo.texto(it.third.id) }.filter { it.second.isNotBlank() }
        val aqui = p.escenasDe(p.historia?.id.orEmpty()).map { it.third.id }.toSet()
        val escenas = todas.filter { it.first.third.id in aqui }.ifEmpty { todas }
        if (escenas.isEmpty()) return ""
        fun entera(x: Pair<Triple<String, Capitulo, Escena>, String>, max: Int): String =
            "[${x.first.first}] (${x.first.second.titulo})\n" + if (x.second.length <= max) x.second else {
                // De un capítulo que no cabe: de qué va, el comienzo, lo que toca la pregunta y el final.
                val de = x.first.third.sinopsis.takeIf { it.isNotBlank() }?.let { "Resumen: ${Texto.recortar(it, max / 5)}\n" }.orEmpty()
                val medio = parrafosSobre("$previa $pregunta", listOf(x), max / 4)
                val lado = ((max - de.length - medio.length) / 2).coerceAtLeast(0)
                de + x.second.take(lado).substringBeforeLast('\n') + "\n[…]\n" + (if (medio.isBlank()) "" else "$medio\n[…]\n") + x.second.takeLast(lado).substringAfter('\n')
            }
        val norm = Texto.normalizar(pregunta)
        val pedidos = capitulosPedidos(norm)
        if (pedidos.isNotEmpty()) {
            val suyas = escenas.filter { it.first.second.id in pedidos }
            if (suyas.isNotEmpty()) return if (tope / suyas.size >= 600) suyas.joinToString("\n\n") { entera(it, tope / suyas.size) } else recorrido(suyas, tope)
        }
        fun largo(l: List<Pair<Triple<String, Capitulo, Escena>, String>>) = l.sumOf { it.second.length + it.first.second.titulo.length + 12 }
        if (largo(todas) <= tope) return todas.joinToString("\n\n") { entera(it, tope) }
        // Las otras historias del proyecto (el canon, si estás en un AU) también cuentan, detrás de la que tienes abierta.
        val otras = todas.filter { it !in escenas }
        if (GENERAL.containsMatchIn(norm)) {
            if (largo(escenas) <= tope) return escenas.joinToString("\n\n") { entera(it, tope) }
            val ultima = escenas.last()
            val resto = escenas.dropLast(1)
            if (resto.isEmpty()) return entera(ultima, tope)
            return recorrido(resto, tope / 2) + "\n\n" + entera(ultima, tope / 2)
        }
        if (otras.isNotEmpty() && largo(escenas) <= tope / 2) return escenas.joinToString("\n\n") { entera(it, tope) } + "\n\n" + parrafosSobre("$previa $pregunta", otras, tope / 2)
        return parrafosSobre("$previa $pregunta", escenas + otras, tope * 2 / 3)
    }

    /** De qué va cada escena, en una línea y a partes iguales: así están todas, aunque sean muchas. */
    private fun recorrido(escenas: List<Pair<Triple<String, Capitulo, Escena>, String>>, max: Int): String {
        val cada = max / escenas.size
        return recortarLineas(escenas.map { (t, texto) ->
            val cabeza = "[${t.first}] (${Texto.recortar(t.second.titulo, 40)}) "
            cabeza + Texto.recortar(t.third.sinopsis.ifBlank { texto.take(1000) }.replace('\n', ' '), (cada - cabeza.length - 6).coerceIn(20, 900))
        }, max)
    }

    /** Los párrafos que hablan de eso, con el de antes y el de después para que se entiendan. */
    private fun parrafosSobre(de: String, escenas: List<Pair<Triple<String, Capitulo, Escena>, String>>, max: Int): String {
        val parrafos = escenas.flatMap { (t, texto) -> Texto.parrafos(texto).mapIndexed { i, (_, x) -> Fragmento("${t.first} ¶${i + 1}", x) } }
        val rec = RecuperadorPalabras().apply { indexar(parrafos) }
        val donde = parrafos.withIndex().associate { it.value.id to it.index }
        val elegidos = sortedMapOf<Int, String>()
        var largo = 0
        for ((f, _) in rec.buscar(de, 8)) {
            val i = donde[f.id] ?: continue
            for (j in listOf(i, i - 1, i + 1)) {
                val x = parrafos.getOrNull(j) ?: continue
                if (x.id.substringBefore(' ') != f.id.substringBefore(' ') || j in elegidos) continue
                // Un párrafo larguísimo entra recortado; si ni así cabe, se salta.
                val t = if (j == i) Texto.recortar(x.texto, max / 2) else x.texto
                if (largo + t.length > max) continue
                elegidos[j] = t; largo += t.length + 12
            }
        }
        return elegidos.entries.joinToString("\n") { (j, t) -> "[${parrafos[j].id}] $t" }
    }

    /** Los capítulos que nombra una pregunta: por número, por «este» o «el último», o por su título. */
    private fun capitulosPedidos(norm: String): Set<String> {
        val caps = p.capitulosDe(p.historia?.id.orEmpty())
        if (caps.isEmpty()) return emptySet()
        val res = LinkedHashSet<String>()
        fun poner(n: Int) { (caps.firstOrNull { Regex("capitulo $n\\b").containsMatchIn(Texto.normalizar(it.titulo)) } ?: caps.getOrNull(n - 1))?.let { res.add(it.id) } }
        Regex("\\bcap(?:itulos?|s?\\.)? *(\\d+(?:(?:, *| y | a | al )\\d+)*)").findAll(norm).forEach { m ->
            val ns = Regex("\\d+").findAll(m.groupValues[1]).map { it.value.toIntOrNull() ?: 0 }.toList()
            if (ns.size == 2 && Regex(" al? ").containsMatchIn(m.groupValues[1]) && ns[1] - ns[0] in 1..200) (ns[0]..ns[1]).forEach(::poner) else ns.forEach(::poner)
        }
        NUMEROS.forEachIndexed { i, (cardinal, ordinal) ->
            if (Regex("\\bcapitulo $cardinal\\b|\\b$ordinal capitulo\\b").containsMatchIn(norm)) poner(i + 1)
        }
        if (Regex("\\b(este|ese) capitulo\\b|\\besta escena\\b|\\bcapitulo actual\\b").containsMatchIn(norm)) p.capituloDe(p.ultimaEscenaId)?.let { res.add(it.id) }
        if (Regex("\\bultimo capitulo\\b").containsMatchIn(norm)) caps.lastOrNull { c -> c.escenas.any { it.palabras > 0 } }?.let { res.add(it.id) }
        // Un título solo cuenta si va detrás de «capítulo» o entre comillas: «el pozo» también es una palabra cualquiera.
        caps.forEach { c ->
            val t = Texto.normalizar(c.titulo).trim()
            if (t.length > 2 && Regex("(capitulo|escena)( de| llamado)? *[«\"“]?${Regex.escape(t)}(\\b|$)|[«\"“]${Regex.escape(t)}[»\"”]").containsMatchIn(norm)) res.add(c.id)
        }
        return res
    }

    /** A veces manda la respuesta como lista (tres opciones, cinco nombres): se lee como líneas, no como código. */
    private fun enTexto(v: Any?): String = when (v) {
        is List<*> -> if (v.all { it is String }) v.joinToString("\n") { "• $it" } else v.joinToString("\n\n") { enTexto(it) }
        is Map<*, *> -> v.values.joinToString(": ") { enTexto(it) }
        else -> v?.toString().orEmpty().trim()
    }

    /** «[E1.2]», «E1.2 ¶3] El pasaje entero…» o una lista dentro de otra: siempre queda el código, «E1.2 ¶3». */
    private fun codigos(m: Map<String, Any?>, k: String): List<String> =
        m.lista(k).flatMap { if (it is List<*>) it else listOf(it) }.map { it?.toString().orEmpty() }
            .flatMap { t -> CODIGO.findAll(t).map { it.value.trim() }.toList() }.distinct()

    /**
     * Quita los códigos de en medio de la frase y los devuelve aparte. Si la frase los necesita («al final de [E3.1]»,
     * «hablar con [F:Berta]»), pone lo que significan: el capítulo o el nombre.
     */
    private fun sinCodigos(t: String): Pair<String, List<String>> {
        val vistos = ArrayList<String>()
        val limpio = ENTRE_CORCHETES.replace(t) { m ->
            val (antes, espacio, grupo) = m.destructured
            val cs = CODIGO.findAll(grupo).map { it.value.trim() }.toList()
            vistos.addAll(cs)
            val palabra = Texto.normalizar(antes).trim('(', '«', '"', ',', ':')
            if (cs.isEmpty() || Regex("[.,;:)»\"!?]$").containsMatchIn(antes) || ANTES_DE_NOMBRE.none { Texto.normalizar(it) == palabra }) antes
            else antes + espacio + cs.map { c -> if (c.startsWith("E")) "el capítulo ${c.drop(1).substringBefore('.')}" else c.substringAfter(':').substringBefore('#') }.distinct().joinToString(" y ")
        }.replace(Regex("\\bde el (?=capítulo)"), "del ").replace(Regex("\\ba el (?=capítulo)"), "al ").replace(Regex(" ?\\(\\s*\\)"), "").replace(Regex(" +([.,;:])"), "$1")
        return limpio.trim() to vistos.distinct()
    }

    /** Lo que solo está en las fichas viene como código o como frase: la frase se deja, sin pasarse de larga. */
    private fun frases(m: Map<String, Any?>, k: String): List<String> =
        m.lista(k).flatMap { if (it is List<*>) it else listOf(it) }.map { Texto.recortar(it?.toString().orEmpty().trim().removePrefix("[").removeSuffix("]").trim(), 160) }.filter { it.isNotEmpty() }.distinct().take(4)

    /** Bucle de herramientas: el modelo puede pedir hasta 3 antes de responder. */
    private suspend fun conHerramientas(
        promptInicial: String,
        registro: MutableList<String>,
        temperatura: Double,
        fuentes: MutableList<String> = ArrayList(),
        maxRondas: Int = 3,
        razonando: Boolean = false,
    ): String {
        var prompt = promptInicial
        repeat(maxRondas) {
            val salida = generar(prompt, temperatura, razonando)
            val llamada = ProtocoloHerramientas.detectar(salida) ?: return salida
            val res = herramientas.ejecutar(llamada, p.ajustes.internet)
            registro.add("${llamada.nombre}: ${llamada.args.texto(if (llamada.nombre == "calcular") "expresion" else "consulta").ifBlank { llamada.comoJson() }}")
            res.fuente?.let { fuentes.add(it) }
            prompt += "\n<llamada>${llamada.comoJson()}</llamada>\n<resultado>${res.texto}</resultado>"
        }
        return generar("$prompt\nYa no hay más herramientas: responde ahora con el JSON final.", temperatura, razonando)
    }

    // =============================================================
    // Utilidades
    // =============================================================

    private suspend fun generar(prompt: String, temperatura: Double, razonando: Boolean = false): String {
        check(generador.listo) { "La Musa no está cargada. Ve a Musa › Modelo." }
        _parcial.value = ""
        return if (razonando) generador.razonar(prompts.sistema, prompt, temperatura) { _parcial.value = it }
        else generador.generar(prompts.sistema, prompt, temperatura) { _parcial.value = it }
    }

    private suspend fun pedirJson(plantilla: String, valores: Map<String, String>, temperatura: Double = 0.2): Map<String, Any?>? {
        val prompt = prompts.llenar(plantilla, valores)
        val salida = generar(prompt, temperatura)
        return Json.deModelo(salida) ?: Json.deModelo(generar("$prompt\nTu respuesta anterior no era JSON válido. Responde SOLO con el JSON.", 0.0))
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

    private fun contextoProyecto(): String = "${p.titulo} · ${p.genero}. ${Texto.recortar(p.resumen, 1200)}".trim()

    /**
     * Cuántas letras de tu novela caben en una pregunta a la Musa: su memoria (Musa › Modelo) menos las instrucciones y lo
     * que va a escribir, unas tres letras y pico por pedacito. Pasarse no la hace mejor: el motor falla y no contesta nada.
     */
    private fun cupo(salida: Int): Int = ((p.ajustes.maxTokens - 1200 - salida) * 3.2).toInt().coerceAtLeast(2000)

    private fun partesDe(texto: String): List<String> = Texto.partes(texto, (cupo(1200) / 2).coerceIn(1500, 9000))

    private fun entidadesEn(texto: String): List<Entidad> {
        val norm = Texto.normalizar(texto)
        return p.entidades.filter { e -> !e.propuesta && e.tipo != TipoEntidad.DOCUMENTO && e.nombres.any { n -> n.length > 2 && norm.contains(Texto.normalizar(n)) } }
    }

    /** Las fichas en no más de [max] letras: si no caben, se acorta la descripción y después cada una se queda con su parte. */
    private fun fichas(entidades: List<Entidad>, max: Int): String {
        fun escribir(descripcion: Int) = entidades.map { e ->
            val hechos = p.hechos.filter { it.entidadId == e.id && it.estado != EstadoHecho.DESCARTADO }
                .joinToString("; ") { it.texto }
            val datos = datos(e).joinToString("; ")
            "[F:${e.nombre}] (${e.tipo.etiqueta}) ${Texto.recortar(e.descripcion, descripcion)}" +
                (if (e.alias.isNotEmpty()) " También: ${e.alias.joinToString()}." else "") +
                (if (datos.isNotBlank()) " Datos: $datos." else "") +
                (if (e.reglas.isNotEmpty()) " Reglas: " + e.reglas.joinToString(" ") else "") +
                (if (hechos.isNotBlank()) " Hechos: $hechos" else "")
        }
        var todas = escribir(900)
        if (todas.sumOf { it.length + 1 } > max) todas = escribir(250)
        if (todas.sumOf { it.length + 1 } > max) {
            // Las cortas van enteras, y lo que les sobra es para las largas.
            var queda = max
            var faltan = todas.size
            val tope = IntArray(todas.size)
            todas.indices.sortedBy { todas[it].length }.forEach { i -> tope[i] = minOf(todas[i].length, (queda / faltan - 7).coerceAtLeast(0)); queda -= tope[i] + 7; faltan-- }
            todas = todas.mapIndexed { i, t -> Texto.recortar(t, tope[i]) }
        }
        return todas.joinToString("\n").ifBlank { "(sin fichas relacionadas)" }
    }

    /** Lo que la ficha dice en sus campos: edad, ojos, estatura, con quién se relaciona… */
    private fun datos(e: Entidad, conRol: Boolean = true): List<String> = buildList {
        if (conRol && e.rol.isNotBlank()) add("Rol: ${e.rol}")
        if (e.estatura > 0) add("Estatura: ${e.estatura.toInt()} cm")
        e.secciones.filter { it.titulo != "Frases" }.flatMap { it.campos }.filter { it.valor.isNotBlank() }
            .forEach { add((if (it.etiqueta.isBlank()) "" else "${it.etiqueta}: ") + Texto.recortar(it.valor.replace('\n', ' ').trim(), 240)) }
        p.entidad(e.padreId)?.let { add("Está en: ${it.nombre}") }
        p.entidad(e.duenoId)?.let { add("Lo tiene: ${it.nombre}") }
        p.relaciones.forEach { r ->
            // Para revisar basta con decir cada vínculo una vez, desde su primera ficha.
            if (!conRol && r.a != e.id) return@forEach
            val otra = p.entidad(if (r.a == e.id) r.b else if (r.b == e.id) r.a else return@forEach) ?: return@forEach
            add(if (r.a == e.id || !vinculoConSentido(r.tipo)) "${r.tipo} → ${otra.nombre}" else VINCULOS_AL_REVES[r.tipo]?.let { "$it → ${otra.nombre}" } ?: "${otra.nombre}: ${r.tipo} → ${e.nombre}")
        }
    }

    /** Los cambios de una corrección, palabra por palabra: «subio → subió». Null si se saltó o se inventó un pedazo entero. */
    private fun cambiosEntre(antes: String, ahora: String): List<String>? {
        val a = antes.trim().split(Regex("\\s+")); val b = ahora.trim().split(Regex("\\s+"))
        if (a.size > 2500 || b.size > 2500) return emptyList()
        val t = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) t[i][j] = if (a[i] == b[j]) t[i + 1][j + 1] + 1 else maxOf(t[i + 1][j], t[i][j + 1])
        val res = ArrayList<String>()
        var i = 0; var j = 0
        while (i < a.size || j < b.size) {
            if (i < a.size && j < b.size && a[i] == b[j]) { i++; j++; continue }
            val i0 = i; val j0 = j
            while ((i < a.size || j < b.size) && !(i < a.size && j < b.size && a[i] == b[j])) {
                if (j >= b.size || i < a.size && t[i + 1][j] >= t[i][j + 1]) i++ else j++
            }
            val quitado = a.subList(i0, i); val puesto = b.subList(j0, j)
            if (kotlin.math.abs(quitado.size - puesto.size) > 15) return null
            if (quitado.size == puesto.size) quitado.zip(puesto).forEach { (x, y) ->
                if (x == y) return@forEach
                // Sin la coma o el punto pegados, salvo que el cambio sea ese signo.
                val (x1, y1) = x.trim { !it.isLetterOrDigit() } to y.trim { !it.isLetterOrDigit() }
                res.add(if (x1 != y1 && x1.isNotEmpty() && y1.isNotEmpty()) "$x1 → $y1" else "$x → $y")
            }
            else if (quitado.isEmpty()) res.add("añadí «${puesto.joinToString(" ")}»")
            else if (puesto.isEmpty()) res.add("quité «${quitado.joinToString(" ")}»")
            else res.add("${quitado.joinToString(" ")} → ${puesto.joinToString(" ")}")
        }
        return res
    }

    /** ¿Aparece ese nombre, o alguna de sus palabras propias? */
    private fun nombrada(nombre: String, texto: String): Boolean {
        val t = Texto.palabra.findAll(Texto.normalizar(texto)).map { it.value }.toSet()
        return Texto.palabra.findAll(Texto.normalizar(nombre)).map { it.value }.filter { it.length > 3 || nombre.length <= 3 }.toList()
            .let { ps -> ps.isEmpty() || ps.any { it in t || (it.length > 4 && (it.dropLast(1) in t || "${it}s" in t)) } }
    }

    /** ¿Esa frase está en el texto? Tolera signos, tildes y alguna palabra cambiada; no una frase que nadie escribió. */
    private fun estaEn(cita: String, texto: String): Boolean {
        fun palabras(s: String) = Texto.palabra.findAll(Texto.normalizar(s)).map { it.value }.toList()
        val c = palabras(cita.replace(Regex("\\[[^\\]]*]"), " "))
        if (c.isEmpty()) return false
        val t = " " + palabras(texto).joinToString(" ") + " "
        if (" ${c.joinToString(" ")} " in t) return true
        val tramos = c.windowed(3)
        return tramos.isNotEmpty() && tramos.count { " ${it.joinToString(" ")} " in t } * 2 >= tramos.size
    }

    /** Las primeras líneas que caben en [max] letras. */
    private fun recortarLineas(lineas: List<String>, max: Int): String {
        var n = 0
        return lineas.takeWhile { n += it.length + 1; n <= max }.joinToString("\n")
    }

    private fun reglas(sistemas: List<Entidad>): String = sistemas.joinToString("\n") { s ->
        s.reglas.mapIndexed { i, r -> "[R:${s.nombre}#${i + 1}] $r" }.joinToString("\n").ifBlank { "[R:${s.nombre}] ${s.descripcion}" }
    }.ifBlank { "(sin reglas)" }

    private fun ordenSegunManuscrito(pr: Proyecto, escenaId: String): Double {
        val orden = pr.escenasOrdenadas().map { it.third.id }
        val idx = orden.indexOf(escenaId)
        val previos = pr.eventos.filter { ev -> orden.indexOf(ev.escenaId) in 0 until idx }
        return previos.maxOfOrNull { it.orden } ?: 0.0
    }

    private companion object {
        /** Va sobre el pedido sin el texto pegado, en minúsculas y sin tildes: lo que pide, no lo que cuenta. */
        val CORREGIR = Regex(
            "^[\\s¿¡]*((hola|oye|musa|bueno|ok|vale|ahora|por favor|porfa)[\\s,.!¡¿]+)*(me |nos )?(corrig(?!e a (?!partir|continuacion)|io)|corrij|corregi[rm]|correccion)" +
                "|\\b(me|nos) (lo |la |los |las )?(corrig|corrij|correg)|\\b(corrige(me|nos)?(lo|la|los|las)|corrige(me|nos)|corregir(me|lo|la|nos|melo|mela))\\b" +
                "|\\b(puedes|podrias|quiero|necesito|quisiera|ayudas?|ayudame|ayudarme|para|favor de)( que| a)?,? (me |lo |la )?(corregir|corrijas|corrige)( (est[aeo]s?|lo siguiente|el siguiente|la siguiente|un|una|las tildes|la ortografia|los errores|por favor|porfa)\\b|[\\s?!.,]*$)|\\bpor favor,? corrige\\b" +
                "|\\brevisa(me|r)? (la ortografia|este (texto|parrafo|trozo|fragmento)|esta frase|el siguiente)|ortografia",
        )
        /** Palabras que salen en cualquier aviso y no dicen de qué habla. */
        val SIN_PESO = setOf("tiene", "tenia", "lleva", "llevaba", "estaba", "puede", "aqui", "ficha", "escena", "segun", "dice", "contradice", "sobre", "desde", "entre", "cuando", "porque", "aunque", "donde", "pero", "como", "para", "esta", "este", "esto", "regla")
        val OPINAR = Regex("contradic|opin|te parece|dime si|equivoc|si estoy mal|sentido|logica|\\bcomo (hago|puedo|podria|se)\\b")
        val HABIAN = Regex("\\b([Hh])abían(?= (?:\\d|un[oa]s? |dos |tres |cuatro |cinco |seis |siete |ocho |nueve |diez |once |doce |veinte|treinta|cien|mil |much[oa]s |poc[oa]s |vari[oa]s |algun[oa]s |demasiad[oa]s ))")
        val SALUDO = Regex("^(hola|buenas|buenos dias|hey|gracias|muchas gracias|ok|listo|vale)\\b.{0,60}$|que (puedes|sabes) hacer|en que (me )?(puedes|ayudas)|como funcionas|quien eres")
        /** Cuántas líneas del canon y reglas se revisan en una pasada: más, y la Musa se pierde. */
        const val MAX_LINEAS = 30
        /** Los códigos que mete en medio de la frase: van en los chips, no en el texto. */
        private const val UN_CODIGO = "\\[(?:(?:E\\d+\\.\\d+(?: ¶\\d+)?|[FR]:[^\\],;]++|Proyecto|Texto)(?:[,;] ?| )?){1,40}+]"
        val ENTRE_CORCHETES = Regex("(\\S*)( ?)($UN_CODIGO(?:(?:,| y|, y)? ?$UN_CODIGO){0,20})", RegexOption.IGNORE_CASE)
        val ANTES_DE_NOMBRE = setOf("de", "en", "a", "con", "por", "según", "como", "desde", "hasta", "que", "sobre", "para", "ver", "y", "o", "entre", "tras", "del", "al")
        val CODIGO = Regex("\\bE\\d+\\.\\d+(?: ¶\\d+)?|\\b[FR]:[^\\]\",;#]+(?:#\\d+)?")
        val SIN_CHOQUE = Regex("no se menciona|no menciona|solo (se )?menciona|(?<!\\bno )(?<!\\bno se )(coincide|concuerda)|no especifica|no (hay|existe) (ningun[ao]? )?(contradiccion|choque|conflicto|problema)|no contradice|es coherente|es consistente")
        /** Preguntas por el libro entero, no por un detalle. Va sobre el texto sin tildes. */
        val GENERAL = Regex("resum|\\bhistoria\\b|\\btrama\\b|\\bhilos?\\b|novela|\\blibro\\b|argumento|hasta (ahora|aqui|el momento)|\\bseguir\\b|continuar|\\bfinal\\b|\\bcapitulos\\b|personajes|protagonista|opinas|te parece")
        val NUMEROS = listOf(
            "uno" to "primer", "dos" to "segundo", "tres" to "tercer", "cuatro" to "cuarto", "cinco" to "quinto",
            "seis" to "sexto", "siete" to "septimo", "ocho" to "octavo", "nueve" to "noveno", "diez" to "decimo",
        )
    }
}
