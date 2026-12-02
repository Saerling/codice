package com.saerling.codice.datos

import com.saerling.codice.estilo.AnalizadorEstilo
import com.saerling.codice.util.Texto
import com.saerling.codice.util.decimal
import com.saerling.codice.util.entero
import com.saerling.codice.util.largo
import com.saerling.codice.util.logico
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import com.saerling.codice.util.textos
import java.time.LocalDate

enum class EstadoEscena(val etiqueta: String) {
    IDEA("Idea"), BORRADOR("Borrador"), REVISION("Revisión"), FINAL("Final");

    fun siguiente(): EstadoEscena = entries[(ordinal + 1) % entries.size]
}

enum class TipoEntidad(val etiqueta: String, val plural: String) {
    PERSONAJE("Personaje", "Personajes"),
    LUGAR("Lugar", "Lugares"),
    SISTEMA("Sistema", "Sistemas"),
    FACCION("Facción", "Facciones"),
    OBJETO("Objeto", "Objetos"),
    TERMINO("Término", "Glosario");

    companion object {
        fun desde(s: String): TipoEntidad = when (Texto.normalizar(s).trim()) {
            "personaje", "personajes" -> PERSONAJE
            "lugar", "lugares" -> LUGAR
            "sistema", "sistemas", "magia" -> SISTEMA
            "faccion", "facciones" -> FACCION
            "objeto", "objetos" -> OBJETO
            else -> TERMINO
        }
    }
}

enum class EstadoHecho { PROPUESTO, CONFIRMADO, DESCARTADO, INTENCIONAL }

enum class TipoAviso(val etiqueta: String) {
    CONTRADICCION("Contradicción"),
    DUDA("Continuidad"),
    HUECO("Reglas del mundo"),
    REALISMO("Lógica y ciencia"),
    LECTOR("Lector beta"),
}

data class Escena(
    val id: String,
    val titulo: String,
    val estado: EstadoEscena = EstadoEscena.BORRADOR,
    val pov: String = "",
    val sinopsis: String = "",
    val sinopsisMusa: Boolean = false,
    val palabras: Int = 0,
    val modificada: Long = 0,
    val analizada: Long = 0,
)

data class Capitulo(val id: String, val titulo: String, val parte: String = "", val escenas: List<Escena> = emptyList())

data class Entidad(
    val id: String,
    val nombre: String,
    val tipo: TipoEntidad,
    val descripcion: String = "",
    val alias: List<String> = emptyList(),
    val reglas: List<String> = emptyList(),
    val propuesta: Boolean = false,
    val origen: String = "",
) {
    val nombres: List<String> get() = listOf(nombre) + alias
}

data class Hecho(
    val id: String,
    val entidadId: String,
    val texto: String,
    val cita: String = "",
    val escenaId: String = "",
    val estado: EstadoHecho = EstadoHecho.PROPUESTO,
    val deMusa: Boolean = true,
)

data class Evento(
    val id: String,
    val titulo: String,
    val momento: String = "",
    val orden: Double = 0.0,
    val escenaId: String = "",
    val deMusa: Boolean = false,
)

data class Aviso(
    val id: String,
    val tipo: TipoAviso,
    val escenaId: String,
    val mensaje: String,
    val pregunta: String = "",
    val citas: List<String> = emptyList(),
    val hecho: String = "",
    val resuelto: Boolean = false,
    val creado: Long = 0,
)

data class Ajustes(
    val metaDiaria: Int = 750,
    val metaProyecto: Int = 90000,
    val temaClaro: Boolean = false,
    val muletillas: List<String> = AnalizadorEstilo.MULETILLAS_POR_DEFECTO,
    val internet: Boolean = true,
    val modoTaller: Boolean = false,
    val gpu: Boolean = true,
    val maxTokens: Int = 8192,
)

data class Proyecto(
    val id: String,
    val titulo: String,
    val genero: String = "",
    val resumen: String = "",
    val capitulos: List<Capitulo> = emptyList(),
    val entidades: List<Entidad> = emptyList(),
    val hechos: List<Hecho> = emptyList(),
    val eventos: List<Evento> = emptyList(),
    val avisos: List<Aviso> = emptyList(),
    val palabrasPorDia: Map<String, Int> = emptyMap(),
    val ultimaEscenaId: String = "",
    val ajustes: Ajustes = Ajustes(),
    val ejemplo: Boolean = false,
) {
    /** Escenas en orden de lectura con su código E{capítulo}.{escena}. */
    fun escenasOrdenadas(): List<Triple<String, Capitulo, Escena>> =
        capitulos.flatMapIndexed { ci, c -> c.escenas.mapIndexed { ei, e -> Triple("E${ci + 1}.${ei + 1}", c, e) } }

    fun escena(id: String): Escena? = capitulos.firstNotNullOfOrNull { c -> c.escenas.firstOrNull { it.id == id } }
    fun capituloDe(escenaId: String): Capitulo? = capitulos.firstOrNull { c -> c.escenas.any { it.id == escenaId } }
    fun codigo(escenaId: String): String = escenasOrdenadas().firstOrNull { it.third.id == escenaId }?.first ?: "E?"
    fun escenaPorCodigo(codigo: String): Escena? = escenasOrdenadas().firstOrNull { it.first == codigo }?.third
    fun entidad(id: String): Entidad? = entidades.firstOrNull { it.id == id }
    fun entidadPorNombre(nombre: String): Entidad? {
        val n = Texto.normalizar(nombre).trim()
        if (n.isEmpty()) return null
        return entidades.firstOrNull { e -> e.nombres.any { Texto.normalizar(it).trim() == n } }
    }

    val palabrasTotales: Int get() = capitulos.sumOf { c -> c.escenas.sumOf { it.palabras } }
    val avisosAbiertos: List<Aviso> get() = avisos.filter { !it.resuelto }

    fun palabrasHoy(hoy: LocalDate = LocalDate.now()): Int = palabrasPorDia[hoy.toString()] ?: 0

    fun racha(hoy: LocalDate = LocalDate.now()): Int {
        var dia = if (palabrasHoy(hoy) > 0) hoy else hoy.minusDays(1)
        var n = 0
        while ((palabrasPorDia[dia.toString()] ?: 0) > 0) {
            n++
            dia = dia.minusDays(1)
        }
        return n
    }

    fun mejorRacha(): Int {
        val dias = palabrasPorDia.filterValues { it > 0 }.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sorted()
        var mejor = 0
        var actual = 0
        var anterior: LocalDate? = null
        for (d in dias) {
            actual = if (anterior != null && anterior.plusDays(1) == d) actual + 1 else 1
            mejor = maxOf(mejor, actual)
            anterior = d
        }
        return mejor
    }
}

// ---------------- Serialización (JSON propio, sin librerías) ----------------

object Serializacion {

    fun aMapa(p: Proyecto): Map<String, Any?> = mapOf(
        "version" to 1,
        "id" to p.id, "titulo" to p.titulo, "genero" to p.genero, "resumen" to p.resumen,
        "ultimaEscenaId" to p.ultimaEscenaId, "ejemplo" to p.ejemplo,
        "palabrasPorDia" to p.palabrasPorDia,
        "ajustes" to p.ajustes.let {
            mapOf(
                "metaDiaria" to it.metaDiaria, "metaProyecto" to it.metaProyecto, "temaClaro" to it.temaClaro,
                "muletillas" to it.muletillas, "internet" to it.internet, "modoTaller" to it.modoTaller,
                "gpu" to it.gpu, "maxTokens" to it.maxTokens,
            )
        },
        "capitulos" to p.capitulos.map { c ->
            mapOf(
                "id" to c.id, "titulo" to c.titulo, "parte" to c.parte,
                "escenas" to c.escenas.map { e ->
                    mapOf(
                        "id" to e.id, "titulo" to e.titulo, "estado" to e.estado.name, "pov" to e.pov,
                        "sinopsis" to e.sinopsis, "sinopsisMusa" to e.sinopsisMusa, "palabras" to e.palabras,
                        "modificada" to e.modificada, "analizada" to e.analizada,
                    )
                },
            )
        },
        "entidades" to p.entidades.map { e ->
            mapOf(
                "id" to e.id, "nombre" to e.nombre, "tipo" to e.tipo.name, "descripcion" to e.descripcion,
                "alias" to e.alias, "reglas" to e.reglas, "propuesta" to e.propuesta, "origen" to e.origen,
            )
        },
        "hechos" to p.hechos.map { h ->
            mapOf(
                "id" to h.id, "entidadId" to h.entidadId, "texto" to h.texto, "cita" to h.cita,
                "escenaId" to h.escenaId, "estado" to h.estado.name, "deMusa" to h.deMusa,
            )
        },
        "eventos" to p.eventos.map { v ->
            mapOf(
                "id" to v.id, "titulo" to v.titulo, "momento" to v.momento, "orden" to v.orden,
                "escenaId" to v.escenaId, "deMusa" to v.deMusa,
            )
        },
        "avisos" to p.avisos.map { a ->
            mapOf(
                "id" to a.id, "tipo" to a.tipo.name, "escenaId" to a.escenaId, "mensaje" to a.mensaje,
                "pregunta" to a.pregunta, "citas" to a.citas, "hecho" to a.hecho, "resuelto" to a.resuelto,
                "creado" to a.creado,
            )
        },
    )

    fun desdeMapa(m: Map<String, Any?>): Proyecto {
        val aj = (m["ajustes"] as? Map<*, *>)?.let { mapaTexto(it) } ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val dias = (m["palabrasPorDia"] as? Map<String, Any?>)?.mapValues { (it.value as? Number)?.toInt() ?: 0 } ?: emptyMap()
        return Proyecto(
            id = m.texto("id", Texto.nuevoId()),
            titulo = m.texto("titulo", "Sin título"),
            genero = m.texto("genero"),
            resumen = m.texto("resumen"),
            ultimaEscenaId = m.texto("ultimaEscenaId"),
            ejemplo = m.logico("ejemplo"),
            palabrasPorDia = dias,
            ajustes = Ajustes(
                metaDiaria = aj.entero("metaDiaria", 750),
                metaProyecto = aj.entero("metaProyecto", 90000),
                temaClaro = aj.logico("temaClaro"),
                muletillas = aj.textos("muletillas").ifEmpty { AnalizadorEstilo.MULETILLAS_POR_DEFECTO },
                internet = aj.logico("internet", true),
                modoTaller = aj.logico("modoTaller"),
                gpu = aj.logico("gpu", true),
                maxTokens = aj.entero("maxTokens", 8192),
            ),
            capitulos = m.objetos("capitulos").map { c ->
                Capitulo(
                    id = c.texto("id"), titulo = c.texto("titulo"), parte = c.texto("parte"),
                    escenas = c.objetos("escenas").map { e ->
                        Escena(
                            id = e.texto("id"), titulo = e.texto("titulo"),
                            estado = enumDe(e.texto("estado"), EstadoEscena.BORRADOR),
                            pov = e.texto("pov"), sinopsis = e.texto("sinopsis"), sinopsisMusa = e.logico("sinopsisMusa"),
                            palabras = e.entero("palabras"), modificada = e.largo("modificada"), analizada = e.largo("analizada"),
                        )
                    },
                )
            },
            entidades = m.objetos("entidades").map { e ->
                Entidad(
                    id = e.texto("id"), nombre = e.texto("nombre"), tipo = enumDe(e.texto("tipo"), TipoEntidad.TERMINO),
                    descripcion = e.texto("descripcion"), alias = e.textos("alias"), reglas = e.textos("reglas"),
                    propuesta = e.logico("propuesta"), origen = e.texto("origen"),
                )
            },
            hechos = m.objetos("hechos").map { h ->
                Hecho(
                    id = h.texto("id"), entidadId = h.texto("entidadId"), texto = h.texto("texto"), cita = h.texto("cita"),
                    escenaId = h.texto("escenaId"), estado = enumDe(h.texto("estado"), EstadoHecho.PROPUESTO), deMusa = h.logico("deMusa", true),
                )
            },
            eventos = m.objetos("eventos").map { v ->
                Evento(
                    id = v.texto("id"), titulo = v.texto("titulo"), momento = v.texto("momento"), orden = v.decimal("orden"),
                    escenaId = v.texto("escenaId"), deMusa = v.logico("deMusa"),
                )
            },
            avisos = m.objetos("avisos").map { a ->
                Aviso(
                    id = a.texto("id"), tipo = enumDe(a.texto("tipo"), TipoAviso.DUDA), escenaId = a.texto("escenaId"),
                    mensaje = a.texto("mensaje"), pregunta = a.texto("pregunta"), citas = a.textos("citas"),
                    hecho = a.texto("hecho"), resuelto = a.logico("resuelto"), creado = a.largo("creado"),
                )
            },
        )
    }

    private fun mapaTexto(m: Map<*, *>): Map<String, Any?> = m.entries.associate { it.key.toString() to it.value }

    private inline fun <reified T : Enum<T>> enumDe(nombre: String, def: T): T =
        enumValues<T>().firstOrNull { it.name == nombre } ?: def
}
