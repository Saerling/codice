package com.saerling.codice.datos

import com.saerling.codice.util.Json
import com.saerling.codice.util.Texto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/**
 * Guarda el proyecto como archivos legibles:
 *   proyecto.json      estructura, mundo, hechos, avisos, metas
 *   escenas/<id>.md    el texto de cada escena
 * No depende de Android (se puede probar en la JVM).
 */
class Repositorio(private val base: File, private val alcance: CoroutineScope) {

    private val archivo = File(base, "proyecto.json")
    private val carpetaEscenas = File(base, "escenas")
    private var guardado: Job? = null
    private val cerrojo = Any()

    // Va después de los campos de arriba: cargar() los usa.
    private val _proyecto = MutableStateFlow(cargar())
    val proyecto: StateFlow<Proyecto> = _proyecto.asStateFlow()
    val actual: Proyecto get() = _proyecto.value

    private fun cargar(): Proyecto {
        base.mkdirs()
        carpetaEscenas.mkdirs()
        if (archivo.exists()) {
            runCatching {
                @Suppress("UNCHECKED_CAST")
                return Serializacion.desdeMapa(Json.parse(archivo.readText()) as Map<String, Any?>)
            }
            // Si el archivo está dañado, se conserva una copia y se empieza de nuevo.
            archivo.copyTo(File(base, "proyecto.dañado.${System.currentTimeMillis()}.json"), overwrite = true)
        }
        val (p, textos) = Demo.crear()
        textos.forEach { (id, t) -> File(carpetaEscenas, "$id.md").writeText(t) }
        escribir(p)
        return p
    }

    fun actualizar(cambio: (Proyecto) -> Proyecto) {
        _proyecto.update(cambio)
        guardarPronto()
    }

    private fun guardarPronto() {
        guardado?.cancel()
        guardado = alcance.launch(Dispatchers.IO) {
            delay(400)
            escribir(_proyecto.value)
        }
    }

    fun guardarAhora() {
        guardado?.cancel()
        escribir(_proyecto.value)
    }

    private fun escribir(p: Proyecto) = synchronized(cerrojo) {
        val tmp = File(base, "proyecto.json.tmp")
        tmp.writeText(Json.stringify(Serializacion.aMapa(p), bonito = true))
        if (!tmp.renameTo(archivo)) {
            archivo.writeText(tmp.readText())
            tmp.delete()
        }
    }

    // ---------------- Texto de escenas ----------------

    fun texto(escenaId: String): String = File(carpetaEscenas, "$escenaId.md").let { if (it.exists()) it.readText() else "" }

    /** Guarda el texto y suma al día de hoy las palabras nuevas (solo las netas positivas). */
    fun guardarTexto(escenaId: String, texto: String, hoy: LocalDate = LocalDate.now()) {
        val f = File(carpetaEscenas, "$escenaId.md")
        val anterior = if (f.exists()) f.readText() else ""
        if (anterior == texto) return
        f.writeText(texto)
        val nuevas = Texto.contarPalabras(texto)
        val delta = nuevas - Texto.contarPalabras(anterior)
        actualizar { p ->
            val dia = hoy.toString()
            p.copy(
                ultimaEscenaId = escenaId,
                palabrasPorDia = if (delta > 0) p.palabrasPorDia + (dia to ((p.palabrasPorDia[dia] ?: 0) + delta)) else p.palabrasPorDia,
                capitulos = p.capitulos.map { c ->
                    c.copy(escenas = c.escenas.map { e -> if (e.id == escenaId) e.copy(palabras = nuevas, modificada = System.currentTimeMillis()) else e })
                },
            )
        }
    }

    fun abrirEscena(escenaId: String) = actualizar { it.copy(ultimaEscenaId = escenaId) }

    // ---------------- Manuscrito ----------------

    fun nuevoCapitulo(titulo: String = "Capítulo nuevo"): String {
        val id = Texto.nuevoId()
        val parte = actual.capitulos.lastOrNull()?.parte ?: ""
        actualizar { it.copy(capitulos = it.capitulos + Capitulo(id, titulo, parte)) }
        return id
    }

    fun nuevaEscena(capituloId: String, titulo: String = "Escena nueva"): String {
        val id = Texto.nuevoId()
        actualizar { p ->
            p.copy(capitulos = p.capitulos.map { c -> if (c.id == capituloId) c.copy(escenas = c.escenas + Escena(id, titulo, EstadoEscena.IDEA)) else c })
        }
        File(carpetaEscenas, "$id.md").writeText("")
        return id
    }

    fun editarEscena(escenaId: String, cambio: (Escena) -> Escena) = actualizar { p ->
        p.copy(capitulos = p.capitulos.map { c -> c.copy(escenas = c.escenas.map { if (it.id == escenaId) cambio(it) else it }) })
    }

    fun renombrarCapitulo(capituloId: String, titulo: String) = actualizar { p ->
        p.copy(capitulos = p.capitulos.map { if (it.id == capituloId) it.copy(titulo = titulo) else it })
    }

    /** Mueve una escena arriba (-1) o abajo (+1); puede saltar al capítulo vecino. */
    fun moverEscena(escenaId: String, delta: Int) = actualizar { p ->
        val plano = p.capitulos.flatMap { c -> c.escenas.map { c.id to it } }.toMutableList()
        val i = plano.indexOfFirst { it.second.id == escenaId }
        val j = i + delta
        if (i < 0) return@actualizar p
        if (j < 0 || j >= plano.size) return@actualizar p
        val (capI, escI) = plano[i]
        val (capJ, escJ) = plano[j]
        if (capI == capJ) {
            plano[i] = capI to escJ
            plano[j] = capJ to escI
        } else {
            plano[i] = capJ to escI // cambia de capítulo, conserva el orden
        }
        p.copy(capitulos = p.capitulos.map { c -> c.copy(escenas = plano.filter { it.first == c.id }.map { it.second }) })
    }

    fun eliminarEscena(escenaId: String) {
        actualizar { p ->
            p.copy(
                capitulos = p.capitulos.map { c -> c.copy(escenas = c.escenas.filter { it.id != escenaId }) },
                avisos = p.avisos.filter { it.escenaId != escenaId },
            )
        }
        File(carpetaEscenas, "$escenaId.md").delete()
    }

    // ---------------- Mundo ----------------

    fun guardarEntidad(e: Entidad) = actualizar { p ->
        if (p.entidades.any { it.id == e.id }) p.copy(entidades = p.entidades.map { if (it.id == e.id) e else it })
        else p.copy(entidades = p.entidades + e)
    }

    fun eliminarEntidad(id: String) = actualizar { p ->
        p.copy(entidades = p.entidades.filter { it.id != id }, hechos = p.hechos.filter { it.entidadId != id })
    }

    fun aceptarPropuesta(id: String) = actualizar { p ->
        p.copy(entidades = p.entidades.map { if (it.id == id) it.copy(propuesta = false) else it })
    }

    fun estadoHecho(id: String, estado: EstadoHecho) = actualizar { p ->
        p.copy(hechos = p.hechos.map { if (it.id == id) it.copy(estado = estado) else it })
    }

    fun nuevoHecho(entidadId: String, texto: String) = actualizar { p ->
        p.copy(hechos = p.hechos + Hecho(Texto.nuevoId(), entidadId, texto, estado = EstadoHecho.CONFIRMADO, deMusa = false))
    }

    fun nuevoEvento(titulo: String, momento: String, escenaId: String = "") = actualizar { p ->
        val orden = (p.eventos.maxOfOrNull { it.orden } ?: 0.0) + 1
        p.copy(eventos = p.eventos + Evento(Texto.nuevoId(), titulo, momento, orden, escenaId))
    }

    fun moverEvento(id: String, delta: Int) = actualizar { p ->
        val l = p.eventos.sortedBy { it.orden }.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= l.size) return@actualizar p
        val a = l[i]; val b = l[j]
        l[i] = a.copy(orden = b.orden); l[j] = b.copy(orden = a.orden)
        p.copy(eventos = l)
    }

    fun eliminarEvento(id: String) = actualizar { p -> p.copy(eventos = p.eventos.filter { it.id != id }) }

    // ---------------- Avisos ----------------

    fun resolverAviso(id: String) = actualizar { p -> p.copy(avisos = p.avisos.map { if (it.id == id) it.copy(resuelto = true) else it }) }

    /** "Es intencional": el hecho nuevo pasa al canon y no se vuelve a avisar. */
    fun avisoIntencional(id: String) = actualizar { p ->
        val a = p.avisos.firstOrNull { it.id == id } ?: return@actualizar p
        val hecho = p.hechos.firstOrNull { it.escenaId == a.escenaId && a.hecho.isNotBlank() && Texto.normalizar(it.texto) == Texto.normalizar(a.hecho) }
        p.copy(
            avisos = p.avisos.map { if (it.id == id) it.copy(resuelto = true) else it },
            hechos = if (hecho != null) p.hechos.map { if (it.id == hecho.id) it.copy(estado = EstadoHecho.INTENCIONAL) else it } else p.hechos,
        )
    }

    // ---------------- Ajustes y proyecto ----------------

    fun ajustes(cambio: (Ajustes) -> Ajustes) = actualizar { it.copy(ajustes = cambio(it.ajustes)) }

    fun datosProyecto(titulo: String, genero: String, resumen: String) =
        actualizar { it.copy(titulo = titulo, genero = genero, resumen = resumen) }

    /** Borra el ejemplo y deja un proyecto vacío con un capítulo y una escena. */
    fun empezarDeCero(titulo: String) {
        carpetaEscenas.listFiles()?.forEach { it.delete() }
        val escena = Escena(Texto.nuevoId(), "Escena 1", EstadoEscena.BORRADOR)
        val p = Proyecto(
            id = Texto.nuevoId(), titulo = titulo,
            capitulos = listOf(Capitulo(Texto.nuevoId(), "Capítulo 1", "Parte I", listOf(escena))),
            ultimaEscenaId = escena.id, ajustes = actual.ajustes,
        )
        File(carpetaEscenas, "${escena.id}.md").writeText("")
        _proyecto.value = p
        guardarAhora()
    }

    /** Exporta todo el manuscrito como un solo Markdown. */
    fun exportarMarkdown(): String = buildString {
        val p = actual
        append("# ").append(p.titulo).append("\n\n")
        var parte = ""
        p.capitulos.forEachIndexed { i, c ->
            if (c.parte.isNotBlank() && c.parte != parte) {
                parte = c.parte
                append("## ").append(parte).append("\n\n")
            }
            append("### ").append(i + 1).append(". ").append(c.titulo).append("\n\n")
            c.escenas.forEachIndexed { j, e ->
                if (j > 0) append("\n* * *\n\n")
                append(texto(e.id).trim()).append("\n")
            }
            append("\n")
        }
    }
}
