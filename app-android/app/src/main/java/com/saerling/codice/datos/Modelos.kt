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
    FACCION("Grupo", "Grupos"),
    OBJETO("Objeto", "Objetos"),
    TERMINO("Término", "Glosario"),
    ESPECIE("Especie", "Especies"),
    PODER("Poder", "Poderes"),
    DOCUMENTO("Documento", "Documentos"),
    NOTA("Nota", "Notas e ideas"),
    PROPIO("Ficha", "Fichas propias");

    companion object {
        fun desde(s: String): TipoEntidad = when (Texto.normalizar(s).trim()) {
            "personaje", "personajes" -> PERSONAJE
            "lugar", "lugares" -> LUGAR
            "sistema", "sistemas", "magia" -> SISTEMA
            "faccion", "facciones", "grupo", "grupos" -> FACCION
            "objeto", "objetos" -> OBJETO
            "especie", "especies", "criatura", "planta" -> ESPECIE
            "poder", "poderes", "habilidad" -> PODER
            "documento", "documentos" -> DOCUMENTO
            "nota", "notas", "idea", "ideas" -> NOTA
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
    /** Quién dice cada diálogo, cuando el autor lo corrige a mano (huella de la línea → id de personaje). */
    val dialogos: Map<String, String> = emptyMap(),
    val notas: List<NotaMargen> = emptyList(),
) {
    val notasAbiertas: List<NotaMargen> get() = notas.filter { !it.borrada && !it.hecha }
}

/** Un comentario tuyo junto a un trozo de la escena. No sale al exportar. */
data class NotaMargen(
    val id: String,
    val texto: String,
    /** El trozo al que va pegada y dónde estaba, para encontrarlo después de cambios. */
    val cita: String = "",
    val pos: Int = 0,
    val creada: Long = 0,
    val cambiada: Long = 0,
    val hecha: Boolean = false,
    /** Se queda la marca, sin el texto, para que al sincronizar no vuelva del otro equipo. */
    val borrada: Boolean = false,
) {
    /** Dónde está ahora en [t]: la aparición de la cita más cercana a donde estaba. Null si ese trozo ya no existe. */
    fun sitio(t: String): IntRange? {
        if (cita.isEmpty()) return null
        if (t.startsWith(cita, pos)) return pos until pos + cita.length
        // Un trozo de una o dos letras está en cualquier parte: solo vale donde estaba.
        if (cita.length < 3) return null
        var mejor = -1
        var i = t.indexOf(cita)
        while (i >= 0) { if (mejor < 0 || kotlin.math.abs(i - pos) < kotlin.math.abs(mejor - pos)) mejor = i; i = t.indexOf(cita, i + 1) }
        return if (mejor < 0) null else mejor until mejor + cita.length
    }

    companion object {
        /** Las de los dos lados; si una está en ambos, la que se cambió después. */
        fun unir(a: List<NotaMargen>, b: List<NotaMargen>): List<NotaMargen> {
            val m = LinkedHashMap<String, NotaMargen>()
            for (n in a + b) { val o = m[n.id]; if (o == null || n.cambiada > o.cambiada) m[n.id] = n }
            return m.values.sortedBy { it.creada }
        }

        /** Dónde queda la nota tras un cambio. Si fue grande (reemplazar, volver a una versión), manda encontrar su trozo tal cual. */
        fun seguir(n: NotaMargen?, r: IntRange, c: com.saerling.codice.util.Cambio, nuevo: String): IntRange? {
            val corrido = correr(r, c)
            if (n == null || c.quitado.length + c.puesto.length <= 40) return corrido
            return n.copy(pos = corrido?.first ?: r.first).sitio(nuevo) ?: corrido
        }

        /** Dónde queda un tramo pegado a una nota después de un cambio: crece o se encoge con él. Null si se borró entero. */
        fun correr(r: IntRange, c: com.saerling.codice.util.Cambio): IntRange? {
            val ini = r.first; val fin = r.last + 1
            val q = c.pos + c.quitado.length; val d = c.puesto.length - c.quitado.length
            val (a, b) = when {
                c.pos >= fin -> ini to fin
                q <= ini -> ini + d to fin + d
                c.pos >= ini && q <= fin -> ini to fin + d
                c.pos < ini && q > fin -> return null
                c.pos < ini -> c.pos + c.puesto.length to fin + d
                else -> ini to c.pos
            }
            return if (a < b) a until b else null
        }
    }
}

data class Capitulo(
    val id: String,
    val titulo: String,
    val parte: String = "",
    val escenas: List<Escena> = emptyList(),
    val historiaId: String = "",
)

/** Una historia del proyecto: la canónica o un AU. Todas comparten el mismo mundo. */
data class Historia(
    val id: String,
    val titulo: String,
    val au: Boolean = false,
    val resumen: String = "",
    val portada: String = "",
    val canciones: List<Cancion> = emptyList(),
)

data class Cancion(val url: String, val titulo: String = "", val autor: String = "", val portada: String = "")

data class CampoFicha(val etiqueta: String, val valor: String = "", val cita: String = "", val escenaId: String = "")

data class Seccion(val titulo: String, val campos: List<CampoFicha> = emptyList())

data class Entidad(
    val id: String,
    val nombre: String,
    val tipo: TipoEntidad,
    val descripcion: String = "",
    val alias: List<String> = emptyList(),
    val reglas: List<String> = emptyList(),
    val propuesta: Boolean = false,
    val origen: String = "",
    val rol: String = "",
    /** ARGB; 0 = color automático a partir del nombre. */
    val color: Long = 0,
    val imagen: String = "",
    val galeria: List<String> = emptyList(),
    val secciones: List<Seccion> = emptyList(),
    /** Lugar dentro de otro lugar, subespecie, subgrupo… */
    val padreId: String = "",
    /** Para objetos: quién lo tiene. */
    val duenoId: String = "",
    /** Historias donde aparece; vacío = todas. */
    val historias: List<String> = emptyList(),
    val canciones: List<Cancion> = emptyList(),
    /** Estatura en centímetros (0 = sin dato). */
    val estatura: Double = 0.0,
    /** Bestiario, Herbario… o la categoría que quiera el autor. */
    val categoria: String = "",
    val tipoPropio: String = "",
    val modificada: Long = 0,
) {
    val nombres: List<String> get() = listOf(nombre) + alias
    fun visibleEn(historiaId: String): Boolean = historias.isEmpty() || historiaId.isBlank() || historiaId in historias
}

data class Relacion(
    val id: String, val a: String, val b: String, val tipo: String, val nota: String = "",
    /** El capítulo (su texto) y las palabras que provocaron el vínculo, si el autor las señaló. */
    val escena: String = "", val cita: String = "",
)

data class Sitio(val x: Float, val y: Float)

data class Plantilla(val id: String, val nombre: String, val tipo: TipoEntidad, val secciones: List<Seccion>)

data class TipoPropio(val id: String, val nombre: String, val plural: String)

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
    /** Fecha opcional AAAA-MM-DD para la vista de calendario. */
    val fecha: String = "",
    val entidades: List<String> = emptyList(),
    val descripcion: String = "",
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
) {
    /** El «E1.1» que escribió la Musa. */
    val codigoCitado: String? get() = citas.map { it.trim('[', ']', ' ').substringBefore(' ') }.firstOrNull { it.startsWith("E") }
}

data class Reto(
    val id: String,
    val nombre: String,
    val inicio: String,
    val fin: String,
    val meta: Int,
    val palabraDelDia: Boolean = false,
) {
    fun palabras(p: Proyecto): Int = p.palabrasPorDia.filterKeys { it >= inicio && it <= fin }.values.sum()
    fun activo(hoy: LocalDate = LocalDate.now()): Boolean = hoy.toString() in inicio..fin
    /** Lo que toca cada día, hoy incluido, para llegar a la meta. */
    fun porDia(hechas: Int, deHoy: Int = 0, hoy: LocalDate = LocalDate.now()): Int {
        val d = runCatching { java.time.temporal.ChronoUnit.DAYS.between(hoy, LocalDate.parse(fin)) + 1 }.getOrDefault(1L).coerceAtLeast(1).toInt()
        return ((meta - hechas + deHoy.coerceAtLeast(0)).coerceAtLeast(0) + d - 1) / d
    }
}

/** Algo borrado que se puede recuperar durante 30 días. */
data class ElementoPapelera(val id: String, val tipo: String, val titulo: String, val datos: Map<String, Any?>, val borrado: Long) {
    /** Solo le dice a la sincronización que esa parte ya no va: su texto está en el manuscrito y no hay nada que recuperar. */
    val rastro: Boolean get() = datos["rastro"] == true
}

data class Ajustes(
    val metaDiaria: Int = 750,
    val metaProyecto: Int = 90000,
    /** Solo para leer proyectos antiguos: el tema ahora es global. */
    val temaClaro: Boolean = false,
    val muletillas: List<String> = AnalizadorEstilo.MULETILLAS_POR_DEFECTO,
    val internet: Boolean = true,
    val modoTaller: Boolean = false,
    val gpu: Boolean = true,
    val maxTokens: Int = 8192,
    /** Nivel 0: sin IA. La Musa no lee nada y desaparece de la interfaz. */
    val iaApagada: Boolean = false,
    /** Para cuándo quieres tener el libro (AAAA-MM-DD), y qué días de la semana descansas (1 = lunes). */
    val fechaLimite: String = "",
    val descanso: List<Int> = emptyList(),
)

val TIPOS_VINCULO = listOf(
    "Padre o madre de", "Hijo o hija de", "Hermanos", "Pareja", "Expareja", "Amor no correspondido", "Prometidos",
    "Amigos", "Mejores amigos", "Rivales", "Enemigos", "Aliados", "Maestro de", "Discípulo de",
    "Adoptó a", "Juramento", "Alter de", "Sirve a", "Creó a", "Otro",
)
/** Los que no son iguales mirados desde el otro lado, y cómo se llaman desde allí (si tienen nombre). */
val VINCULOS_AL_REVES = mapOf("Padre o madre de" to "Hijo o hija de", "Hijo o hija de" to "Padre o madre de", "Maestro de" to "Discípulo de", "Discípulo de" to "Maestro de")
private val VINCULOS_IGUALES = setOf("Hermanos", "Pareja", "Expareja", "Prometidos", "Amigos", "Mejores amigos", "Rivales", "Enemigos", "Aliados", "Juramento", "Otro", "Primos", "Vecinos", "Compañeros", "Colegas", "Socios", "Gemelos", "Hermanastros")
/** Los que inventas («Odia», «Protege») van de una ficha a la otra: solo los conocidos son iguales por los dos lados. */
fun vinculoConSentido(tipo: String): Boolean = tipo !in VINCULOS_IGUALES

val VINCULOS_FAMILIA = setOf("Padre o madre de", "Hijo o hija de", "Hermanos", "Pareja", "Adoptó a", "Prometidos", "Expareja")
val VINCULOS_ROMANCE = setOf("Pareja", "Expareja", "Amor no correspondido", "Prometidos")

data class Proyecto(
    val id: String,
    val titulo: String,
    val genero: String = "",
    val resumen: String = "",
    val autor: String = "",
    val portada: String = "",
    val historias: List<Historia> = emptyList(),
    val capitulos: List<Capitulo> = emptyList(),
    val entidades: List<Entidad> = emptyList(),
    val relaciones: List<Relacion> = emptyList(),
    val plantillas: List<Plantilla> = emptyList(),
    val tiposPropios: List<TipoPropio> = emptyList(),
    val tiposVinculo: List<String> = emptyList(),
    /** Dónde quedó cada ficha en el mapa de relaciones, medido desde el centro. Las que no están van en círculo. */
    val mapa: Map<String, Sitio> = emptyMap(),
    val hechos: List<Hecho> = emptyList(),
    val eventos: List<Evento> = emptyList(),
    val avisos: List<Aviso> = emptyList(),
    val retos: List<Reto> = emptyList(),
    val papelera: List<ElementoPapelera> = emptyList(),
    val palabrasPorDia: Map<String, Int> = emptyMap(),
    val palabrasImportadas: Int = 0,
    /** Palabras pegadas desde fuera de Códice, y desde cuándo se cuentan (0 = nunca se han contado). */
    val palabrasPegadas: Int = 0,
    val pegadasDesde: Long = 0,
    val ultimaEscenaId: String = "",
    val historiaActual: String = "",
    val ajustes: Ajustes = Ajustes(),
    /** El de muestra. Se quita con el primer cambio: desde ahí es tuyo y nada lo borra por su cuenta. */
    val ejemplo: Boolean = false,
    /** Rehecho con los textos sueltos: al sincronizar, manda el orden del otro equipo. */
    val rescatado: Boolean = false,
    val creado: Long = 0,
    val modificado: Long = 0,
    /** Color del libro sin foto: 1 en adelante; 0 = el que le toque por su id. */
    val colorPortada: Int = 0,
) {
    /** Lo que se puede recuperar. */
    val enPapelera: List<ElementoPapelera> get() = papelera.filter { !it.rastro }

    /** Historia abierta ahora (la primera si no hay ninguna elegida). */
    val historia: Historia? get() = historias.firstOrNull { it.id == historiaActual } ?: historias.firstOrNull()

    fun capitulosDe(historiaId: String): List<Capitulo> {
        val primera = historias.firstOrNull()?.id.orEmpty()
        return capitulos.filter { (it.historiaId.ifBlank { primera }) == historiaId }
    }

    /** Capítulos en orden de historias (canon primero, luego los AU en su orden). */
    private val capitulosOrdenados: List<Capitulo>
        get() = if (historias.size <= 1) capitulos else historias.flatMap { capitulosDe(it.id) }

    /** Escenas en orden de lectura con su código E{capítulo}.{escena}. */
    fun escenasOrdenadas(): List<Triple<String, Capitulo, Escena>> =
        capitulosOrdenados.flatMapIndexed { ci, c -> c.escenas.mapIndexed { ei, e -> Triple("E${ci + 1}.${ei + 1}", c, e) } }

    fun escenasDe(historiaId: String): List<Triple<String, Capitulo, Escena>> {
        val ids = capitulosDe(historiaId).map { it.id }.toSet()
        return escenasOrdenadas().filter { it.second.id in ids }
    }

    fun escena(id: String): Escena? = capitulos.firstNotNullOfOrNull { c -> c.escenas.firstOrNull { it.id == id } }
    fun capituloDe(escenaId: String): Capitulo? = capitulos.firstOrNull { c -> c.escenas.any { it.id == escenaId } }
    fun historiaDe(escenaId: String): Historia? {
        val c = capituloDe(escenaId) ?: return null
        return historias.firstOrNull { it.id == c.historiaId } ?: historias.firstOrNull()
    }
    fun codigo(escenaId: String): String = escenasOrdenadas().firstOrNull { it.third.id == escenaId }?.first ?: "E?"
    fun escenaPorCodigo(codigo: String): Escena? = escenasOrdenadas().firstOrNull { it.first == codigo }?.third
    /** La escena que cita un aviso: la que era al crearlo, aunque después cambie de puesto. */
    fun escenaCitada(a: Aviso): Escena? = a.citas.firstOrNull { it.startsWith("@") }?.let { escena(it.drop(1)) } ?: a.codigoCitado?.let { escenaPorCodigo(it) }
    /** Los avisos citan «E1.1», que cambia al mover capítulos: se anota al lado de qué escena hablaban. */
    fun conCitasFijas(): Proyecto {
        fun falta(a: Aviso) = a.codigoCitado != null && a.citas.none { it.startsWith("@") }
        if (avisos.none { falta(it) }) return this
        return copy(avisos = avisos.map { a -> if (falta(a)) escenaPorCodigo(a.codigoCitado!!)?.let { a.copy(citas = a.citas + "@${it.id}") } ?: a else a })
    }
    fun entidad(id: String): Entidad? = entidades.firstOrNull { it.id == id }
    fun entidadPorNombre(nombre: String): Entidad? {
        val n = Texto.normalizar(nombre).trim()
        if (n.isEmpty()) return null
        // Un documento o una nota que se llame igual no es la cosa nombrada.
        return entidades.firstOrNull { e -> e.tipo != TipoEntidad.DOCUMENTO && e.tipo != TipoEntidad.NOTA && e.nombres.any { Texto.normalizar(it).trim() == n } }
    }
    fun personajes(): List<Entidad> = entidades.filter { it.tipo == TipoEntidad.PERSONAJE && !it.propuesta }
    fun relacionesDe(id: String): List<Relacion> = relaciones.filter { it.a == id || it.b == id }
    fun hijosDe(id: String): List<Entidad> = entidades.filter { it.padreId == id }
    fun tiposDeVinculo(): List<String> = (TIPOS_VINCULO.dropLast(1) + tiposVinculo + "Otro").distinct()

    val palabrasTotales: Int get() = capitulos.sumOf { c -> c.escenas.sumOf { it.palabras } }
    fun palabrasDe(historiaId: String): Int = capitulosDe(historiaId).sumOf { c -> c.escenas.sumOf { it.palabras } }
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

/** Plantillas que vienen de serie (el autor puede crear las suyas y conservan el orden). */
object PlantillasBase {
    fun para(t: TipoEntidad): List<Seccion> = when (t) {
        TipoEntidad.PERSONAJE -> listOf(
            Seccion("Básico", listOf(CampoFicha("Edad"), CampoFicha("Pronombres"), CampoFicha("Cumpleaños"), CampoFicha("Ocupación"))),
            Seccion("Apariencia", listOf(CampoFicha("Ojos"), CampoFicha("Cabello"), CampoFicha("Rasgos distintivos"))),
            Seccion("Personalidad", listOf(CampoFicha("Rasgos"), CampoFicha("Le gusta"), CampoFicha("No soporta"), CampoFicha("Miedos"), CampoFicha("Deseo"))),
            Seccion("Frases", emptyList()),
            Seccion("Historia", listOf(CampoFicha("Pasado"))),
        )
        TipoEntidad.LUGAR -> listOf(Seccion("Lugar", listOf(CampoFicha("Clima"), CampoFicha("Quién vive aquí"), CampoFicha("Olores y sonidos"))))
        TipoEntidad.ESPECIE -> listOf(Seccion("Especie", listOf(CampoFicha("Hábitat"), CampoFicha("Dieta"), CampoFicha("Tamaño"), CampoFicha("Peligro"))))
        TipoEntidad.PODER -> listOf(Seccion("Poder", listOf(CampoFicha("Cómo se activa"), CampoFicha("Costo"), CampoFicha("Límites"))))
        TipoEntidad.FACCION -> listOf(Seccion("Grupo", listOf(CampoFicha("Líder"), CampoFicha("Objetivo"), CampoFicha("Símbolo"))))
        TipoEntidad.OBJETO -> listOf(Seccion("Objeto", listOf(CampoFicha("Origen"), CampoFicha("Qué hace"))))
        else -> emptyList()
    }

    val ROLES = listOf("Protagonista", "Coprotagonista", "Interés romántico", "Antagonista", "Rival", "Mentor", "Secundario", "Mencionado")
    val CATEGORIAS_ESPECIE = listOf("Bestiario", "Herbario")
}

// ---------------- Serialización (JSON propio, sin librerías) ----------------

object Serializacion {

    fun aMapa(p: Proyecto): Map<String, Any?> = mapOf(
        "version" to 2,
        "id" to p.id, "titulo" to p.titulo, "genero" to p.genero, "resumen" to p.resumen, "autor" to p.autor, "portada" to p.portada, "colorPortada" to p.colorPortada,
        "ultimaEscenaId" to p.ultimaEscenaId, "historiaActual" to p.historiaActual, "ejemplo" to p.ejemplo, "rescatado" to p.rescatado,
        "creado" to p.creado, "modificado" to p.modificado, "palabrasImportadas" to p.palabrasImportadas, "palabrasPegadas" to p.palabrasPegadas, "pegadasDesde" to p.pegadasDesde,
        "palabrasPorDia" to p.palabrasPorDia,
        "ajustes" to p.ajustes.let {
            mapOf(
                "metaDiaria" to it.metaDiaria, "metaProyecto" to it.metaProyecto, "temaClaro" to it.temaClaro,
                "muletillas" to it.muletillas, "internet" to it.internet, "modoTaller" to it.modoTaller,
                "gpu" to it.gpu, "maxTokens" to it.maxTokens, "iaApagada" to it.iaApagada, "fechaLimite" to it.fechaLimite, "descanso" to it.descanso,
            )
        },
        "historias" to p.historias.map { historia(it) },
        "capitulos" to p.capitulos.map { capitulo(it) },
        "entidades" to p.entidades.map { entidad(it) },
        "relaciones" to p.relaciones.map { mapOf("id" to it.id, "a" to it.a, "b" to it.b, "tipo" to it.tipo, "nota" to it.nota, "escena" to it.escena, "cita" to it.cita) },
        "plantillas" to p.plantillas.map { mapOf("id" to it.id, "nombre" to it.nombre, "tipo" to it.tipo.name, "secciones" to it.secciones.map { s -> seccion(s) }) },
        "tiposPropios" to p.tiposPropios.map { mapOf("id" to it.id, "nombre" to it.nombre, "plural" to it.plural) },
        "tiposVinculo" to p.tiposVinculo,
        "mapa" to p.mapa.mapValues { (_, s) -> listOf(s.x, s.y) },
        "hechos" to p.hechos.map { h ->
            mapOf(
                "id" to h.id, "entidadId" to h.entidadId, "texto" to h.texto, "cita" to h.cita,
                "escenaId" to h.escenaId, "estado" to h.estado.name, "deMusa" to h.deMusa,
            )
        },
        "eventos" to p.eventos.map { evento(it) },
        "avisos" to p.avisos.map { a ->
            mapOf(
                "id" to a.id, "tipo" to a.tipo.name, "escenaId" to a.escenaId, "mensaje" to a.mensaje,
                "pregunta" to a.pregunta, "citas" to a.citas, "hecho" to a.hecho, "resuelto" to a.resuelto,
                "creado" to a.creado,
            )
        },
        "retos" to p.retos.map { mapOf("id" to it.id, "nombre" to it.nombre, "inicio" to it.inicio, "fin" to it.fin, "meta" to it.meta, "palabraDelDia" to it.palabraDelDia) },
        "papelera" to p.papelera.map { mapOf("id" to it.id, "tipo" to it.tipo, "titulo" to it.titulo, "datos" to it.datos, "borrado" to it.borrado) },
    )

    fun historia(h: Historia): Map<String, Any?> = mapOf(
        "id" to h.id, "titulo" to h.titulo, "au" to h.au, "resumen" to h.resumen, "portada" to h.portada,
        "canciones" to h.canciones.map { cancion(it) },
    )

    fun capitulo(c: Capitulo): Map<String, Any?> = mapOf(
        "id" to c.id, "titulo" to c.titulo, "parte" to c.parte, "historiaId" to c.historiaId,
        "escenas" to c.escenas.map { escena(it) },
    )

    fun escena(e: Escena): Map<String, Any?> = mapOf(
        "id" to e.id, "titulo" to e.titulo, "estado" to e.estado.name, "pov" to e.pov,
        "sinopsis" to e.sinopsis, "sinopsisMusa" to e.sinopsisMusa, "palabras" to e.palabras,
        "modificada" to e.modificada, "analizada" to e.analizada, "dialogos" to e.dialogos,
        "notas" to e.notas.map { mapOf("id" to it.id, "texto" to it.texto, "cita" to it.cita, "pos" to it.pos, "creada" to it.creada, "cambiada" to it.cambiada, "hecha" to it.hecha, "borrada" to it.borrada) },
    )

    fun entidad(e: Entidad): Map<String, Any?> = mapOf(
        "id" to e.id, "nombre" to e.nombre, "tipo" to e.tipo.name, "descripcion" to e.descripcion,
        "alias" to e.alias, "reglas" to e.reglas, "propuesta" to e.propuesta, "origen" to e.origen,
        "rol" to e.rol, "color" to e.color, "imagen" to e.imagen, "galeria" to e.galeria,
        "secciones" to e.secciones.map { seccion(it) }, "padreId" to e.padreId, "duenoId" to e.duenoId,
        "historias" to e.historias, "canciones" to e.canciones.map { cancion(it) }, "estatura" to e.estatura,
        "categoria" to e.categoria, "tipoPropio" to e.tipoPropio, "modificada" to e.modificada,
    )

    fun evento(v: Evento): Map<String, Any?> = mapOf(
        "id" to v.id, "titulo" to v.titulo, "momento" to v.momento, "orden" to v.orden,
        "escenaId" to v.escenaId, "deMusa" to v.deMusa, "fecha" to v.fecha, "entidades" to v.entidades, "descripcion" to v.descripcion,
    )

    private fun seccion(s: Seccion): Map<String, Any?> = mapOf(
        "titulo" to s.titulo,
        "campos" to s.campos.map { mapOf("etiqueta" to it.etiqueta, "valor" to it.valor, "cita" to it.cita, "escenaId" to it.escenaId) },
    )

    private fun cancion(c: Cancion): Map<String, Any?> = mapOf("url" to c.url, "titulo" to c.titulo, "autor" to c.autor, "portada" to c.portada)

    fun desdeMapa(m: Map<String, Any?>): Proyecto {
        val aj = (m["ajustes"] as? Map<*, *>)?.let { mapaTexto(it) } ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val dias = (m["palabrasPorDia"] as? Map<String, Any?>)?.mapValues { (it.value as? Number)?.toInt() ?: 0 } ?: emptyMap()
        val p = Proyecto(
            id = m.texto("id", Texto.nuevoId()),
            titulo = m.texto("titulo", "Sin título"),
            genero = m.texto("genero"),
            resumen = m.texto("resumen"),
            autor = m.texto("autor"),
            portada = m.texto("portada"), colorPortada = m.entero("colorPortada"),
            ultimaEscenaId = m.texto("ultimaEscenaId"),
            historiaActual = m.texto("historiaActual"),
            ejemplo = m.logico("ejemplo"), rescatado = m.logico("rescatado"),
            creado = m.largo("creado"),
            modificado = m.largo("modificado"),
            palabrasImportadas = m.entero("palabrasImportadas"), palabrasPegadas = m.entero("palabrasPegadas"), pegadasDesde = m.largo("pegadasDesde"),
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
                iaApagada = aj.logico("iaApagada"), fechaLimite = aj.texto("fechaLimite"), descanso = (aj["descanso"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() },
            ),
            historias = m.objetos("historias").map { historiaDe(it) },
            capitulos = m.objetos("capitulos").map { capituloDe(it) },
            entidades = m.objetos("entidades").map { entidadDe(it) },
            relaciones = m.objetos("relaciones").map { Relacion(it.texto("id"), it.texto("a"), it.texto("b"), it.texto("tipo"), it.texto("nota"), it.texto("escena"), it.texto("cita")) },
            plantillas = m.objetos("plantillas").map {
                Plantilla(it.texto("id"), it.texto("nombre"), enumDe(it.texto("tipo"), TipoEntidad.PERSONAJE), it.objetos("secciones").map { s -> seccionDe(s) })
            },
            tiposPropios = m.objetos("tiposPropios").map { TipoPropio(it.texto("id"), it.texto("nombre"), it.texto("plural")) },
            tiposVinculo = m.textos("tiposVinculo"),
            mapa = (m["mapa"] as? Map<*, *>).orEmpty().mapNotNull { (id, v) ->
                val xy = (v as? List<*>)?.mapNotNull { (it as? Number)?.toFloat()?.takeIf { n -> n.isFinite() } }
                if (id is String && xy?.size == 2) id to Sitio(xy[0], xy[1]) else null
            }.toMap(),
            hechos = m.objetos("hechos").map { h ->
                Hecho(
                    id = h.texto("id"), entidadId = h.texto("entidadId"), texto = h.texto("texto"), cita = h.texto("cita"),
                    escenaId = h.texto("escenaId"), estado = enumDe(h.texto("estado"), EstadoHecho.PROPUESTO), deMusa = h.logico("deMusa", true),
                )
            },
            eventos = m.objetos("eventos").map { eventoDe(it) },
            avisos = m.objetos("avisos").map { a ->
                Aviso(
                    id = a.texto("id"), tipo = enumDe(a.texto("tipo"), TipoAviso.DUDA), escenaId = a.texto("escenaId"),
                    mensaje = a.texto("mensaje"), pregunta = a.texto("pregunta"), citas = a.textos("citas"),
                    hecho = a.texto("hecho"), resuelto = a.logico("resuelto"), creado = a.largo("creado"),
                )
            },
            retos = m.objetos("retos").map { Reto(it.texto("id"), it.texto("nombre"), it.texto("inicio"), it.texto("fin"), it.entero("meta"), it.logico("palabraDelDia")) },
            papelera = m.objetos("papelera").map {
                @Suppress("UNCHECKED_CAST")
                ElementoPapelera(it.texto("id"), it.texto("tipo"), it.texto("titulo"), (it["datos"] as? Map<String, Any?>) ?: emptyMap(), it.largo("borrado"))
            },
        )
        return migrar(p)
    }

    /** Proyectos de la v0.1: crea la historia canónica y le asigna los capítulos sueltos. */
    fun migrar(p: Proyecto): Proyecto {
        if (p.historias.isNotEmpty()) {
            val primera = p.historias.first().id
            return if (p.capitulos.any { it.historiaId.isBlank() }) p.copy(capitulos = p.capitulos.map { if (it.historiaId.isBlank()) it.copy(historiaId = primera) else it }) else p
        }
        val h = Historia(Texto.nuevoId(), p.titulo)
        return p.copy(historias = listOf(h), historiaActual = h.id, capitulos = p.capitulos.map { it.copy(historiaId = h.id) })
    }

    fun historiaDe(h: Map<String, Any?>) = Historia(
        h.texto("id"), h.texto("titulo"), h.logico("au"), h.texto("resumen"), h.texto("portada"), h.objetos("canciones").map { cancionDe(it) },
    )

    fun capituloDe(c: Map<String, Any?>) = Capitulo(
        id = c.texto("id"), titulo = c.texto("titulo"), parte = c.texto("parte"), historiaId = c.texto("historiaId"),
        escenas = c.objetos("escenas").map { escenaDe(it) },
    )

    fun escenaDe(e: Map<String, Any?>): Escena {
        @Suppress("UNCHECKED_CAST")
        val dialogos = (e["dialogos"] as? Map<String, Any?>)?.mapValues { it.value?.toString().orEmpty() } ?: emptyMap()
        return Escena(
            id = e.texto("id"), titulo = e.texto("titulo"),
            estado = enumDe(e.texto("estado"), EstadoEscena.BORRADOR),
            pov = e.texto("pov"), sinopsis = e.texto("sinopsis"), sinopsisMusa = e.logico("sinopsisMusa"),
            palabras = e.entero("palabras"), modificada = e.largo("modificada"), analizada = e.largo("analizada"),
            dialogos = dialogos,
            notas = e.objetos("notas").map { NotaMargen(it.texto("id"), it.texto("texto"), it.texto("cita"), it.entero("pos"), it.largo("creada"), it.largo("cambiada"), it.logico("hecha"), it.logico("borrada")) },
        )
    }

    fun entidadDe(e: Map<String, Any?>) = Entidad(
        id = e.texto("id"), nombre = e.texto("nombre"), tipo = enumDe(e.texto("tipo"), TipoEntidad.TERMINO),
        descripcion = e.texto("descripcion"), alias = e.textos("alias"), reglas = e.textos("reglas"),
        propuesta = e.logico("propuesta"), origen = e.texto("origen"),
        rol = e.texto("rol"), color = e.largo("color"), imagen = e.texto("imagen"), galeria = e.textos("galeria"),
        secciones = e.objetos("secciones").map { seccionDe(it) }, padreId = e.texto("padreId"), duenoId = e.texto("duenoId"),
        historias = e.textos("historias"), canciones = e.objetos("canciones").map { cancionDe(it) },
        estatura = e.decimal("estatura"), categoria = e.texto("categoria"), tipoPropio = e.texto("tipoPropio"),
        modificada = e.largo("modificada"),
    )

    fun eventoDe(v: Map<String, Any?>) = Evento(
        id = v.texto("id"), titulo = v.texto("titulo"), momento = v.texto("momento"), orden = v.decimal("orden"),
        escenaId = v.texto("escenaId"), deMusa = v.logico("deMusa"), fecha = v.texto("fecha"),
        entidades = v.textos("entidades"), descripcion = v.texto("descripcion"),
    )

    private fun seccionDe(s: Map<String, Any?>) = Seccion(
        s.texto("titulo"),
        s.objetos("campos").map { CampoFicha(it.texto("etiqueta"), it.texto("valor"), it.texto("cita"), it.texto("escenaId")) },
    )

    private fun cancionDe(c: Map<String, Any?>) = Cancion(c.texto("url"), c.texto("titulo"), c.texto("autor"), c.texto("portada"))

    private fun mapaTexto(m: Map<*, *>): Map<String, Any?> = m.entries.associate { it.key.toString() to it.value }

    inline fun <reified T : Enum<T>> enumDe(nombre: String, def: T): T =
        enumValues<T>().firstOrNull { it.name == nombre } ?: def
}
