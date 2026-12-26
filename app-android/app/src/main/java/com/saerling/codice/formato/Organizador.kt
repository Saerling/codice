package com.saerling.codice.formato

import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.util.Texto

/** Lo que se encontró en un archivo sobre una cosa del mundo. */
data class FichaImportada(
    val nombre: String,
    val tipo: TipoEntidad,
    val descripcion: String = "",
    val campos: List<Pair<String, String>> = emptyList(),
    val reglas: List<String> = emptyList(),
)

data class MundoImportado(val fichas: List<FichaImportada> = emptyList(), val eventos: List<Pair<String, String>> = emptyList())

/**
 * Ordena un texto de worldbuilding sin modelo, por cómo está escrito: un título de categoría
 * («Personajes», «Lugares», «Magia»…), debajo un título o un «Nombre: …» por cada cosa, y líneas
 * «Campo: valor». Lo que no reconoce no se pierde: el texto entero se guarda aparte como documento.
 */
object Organizador {

    private val categorias: List<Pair<Regex, TipoEntidad?>> = listOf(
        "personajes?( principales| secundarios)?|characters?" to TipoEntidad.PERSONAJE,
        "lugares?|locaciones|geograf[ií]a|reinos|regiones|ciudades|places?|locations?" to TipoEntidad.LUGAR,
        "magia|sistemas?( de magia| m[aá]gico)?|reglas( de la magia)?|magic( system)?" to TipoEntidad.SISTEMA,
        "facciones|grupos|organizaciones|casas|clanes|factions?" to TipoEntidad.FACCION,
        "objetos|artefactos|armas|items?" to TipoEntidad.OBJETO,
        "glosario|t[eé]rminos|glossary" to TipoEntidad.TERMINO,
        "especies|razas|criaturas|bestiario|species" to TipoEntidad.ESPECIE,
        "poderes|habilidades|powers?" to TipoEntidad.PODER,
        "cronolog[ií]a|l[ií]nea (de|del) tiempo|timeline" to null,
    ).map { (r, t) -> Regex("^(?:los |las |el |la )?(?:$r)$", RegexOption.IGNORE_CASE) to t }

    private val campo = Regex("^([\\p{L}][\\p{L} /()']{0,28}):\\s*(\\S.*)?$")

    private class Borrador(var nombre: String, val tipo: TipoEntidad, val nivel: Int) {
        val descripcion = ArrayList<String>()
        val campos = ArrayList<Pair<String, String>>()
        val reglas = ArrayList<String>()
    }

    /** [unaSola]: el archivo es la ficha de una sola cosa de ese tipo, con ese nombre si no trae otro. */
    fun organizar(texto: String, unaSola: Pair<String, TipoEntidad>? = null): MundoImportado {
        if (unaSola != null) return MundoImportado(listOf(ficha(texto, unaSola.first, unaSola.second)))
        val fichas = ArrayList<Borrador>()
        val eventos = ArrayList<Pair<String, String>>()
        var enCategoria = false
        var tipo: TipoEntidad? = null
        var nivelCategoria = 0
        var actual: Borrador? = null
        var tituloCategoria = ""
        var trasBlanco = true
        fun abrir(nombre: String, t: TipoEntidad, nivel: Int) { actual = Borrador(nombre, t, nivel).also { fichas.add(it) } }

        for (cruda in texto.split('\n')) {
            val l = cruda.trim()
            // Renglones vacíos y separadores («___», «---», «****») no dicen nada.
            if (l.none { it.isLetterOrDigit() }) { trasBlanco = true; continue }
            val primero = trasBlanco
            trasBlanco = false
            val sangrada = cruda.startsWith(" ") || cruda.startsWith("\t")
            val nivel = l.takeWhile { it == '#' }.length
            val sinMarcas = l.drop(nivel).replace("**", "").replace("__", "").trim()
            val vineta = nivel == 0 && Regex("^[-*•]\\s+").containsMatchIn(sinMarcas)
            val limpia = sinMarcas.replace(Regex("^[-*•]\\s+"), "").trim()
            val titulo = limpia.trimEnd(':').trim()
            val cat = if (!vineta && titulo.length <= 30) categorias.firstOrNull { it.first.matches(titulo) } else null
            val c = campo.matchEntire(limpia)
            if (limpia.none { it.isLetterOrDigit() }) continue
            val dentro = actual
            when {
                // «Habilidades:» o «#### Poderes» dentro de una ficha es un apartado suyo, no otra categoría.
                cat != null && dentro != null && (nivel > 0 && dentro.nivel in 1..6 && nivel > dentro.nivel ||
                    nivel == 0 && dentro.tipo == TipoEntidad.PERSONAJE && (cat.second == TipoEntidad.PODER || cat.second == TipoEntidad.OBJETO)) -> dentro.descripcion.add("$titulo:")
                cat != null -> { enCategoria = true; tipo = cat.second; nivelCategoria = nivel; actual = null; tituloCategoria = titulo; trasBlanco = true }
                // Un subtítulo dentro de una ficha («#### Historia») es parte de ella.
                nivel > 0 && dentro != null && dentro.nivel in 1..6 && nivel > dentro.nivel -> dentro.descripcion.add("$titulo:")
                // Una viñeta con sangría pertenece a la de arriba.
                vineta && sangrada && dentro != null -> {
                    if (c != null && c.groupValues[2].isNotBlank()) dentro.campos.add(c.groupValues[1].trim() to c.groupValues[2].trim())
                    else dentro.descripcion.add(limpia)
                }
                c != null && c.groupValues[1].equals("nombre", true) && c.groupValues[2].isNotBlank() -> {
                    val t = tipo ?: TipoEntidad.PERSONAJE
                    val a = actual
                    if (a == null || !a.nombre.equals(c.groupValues[2].trim(), true)) abrir(c.groupValues[2].trim(), t, 9)
                }
                nivel > 0 -> {
                    if (enCategoria && nivelCategoria > 0 && nivel <= nivelCategoria) { enCategoria = false; tipo = null; actual = null }
                    else if (enCategoria && tipo != null) abrir(titulo, tipo!!, nivel)
                    else actual = null
                }
                enCategoria && tipo == null -> {
                    val partes = limpia.split(Regex("\\s*(?::|—|–| - )\\s*"), limit = 2)
                    eventos.add(if (partes.size == 2 && partes[0].length <= 30) partes[1] to partes[0] else limpia to "")
                }
                c != null -> {
                    // «- Kaelen: un niño reencarnado» en una lista, o «Edad: 6» dentro de una ficha.
                    val (etiqueta, valor) = c.groupValues[1].trim() to c.groupValues[2].trim()
                    val a = actual
                    if (enCategoria && tipo != null && (a == null || vineta && a.nivel == 8) && valor.isNotBlank()) {
                        abrir(etiqueta, tipo!!, 8); actual!!.descripcion.add(valor)
                    } else {
                        actual?.campos?.add(etiqueta to valor)
                    }
                }
                else -> {
                    // Un nombre suelto: tras un renglón en blanco, corto y con mayúsculas.
                    val palabras = limpia.split(Regex("\\s+"))
                    val corta = !vineta && primero && limpia.length <= 40 && limpia.last() !in ".,;:!?" && palabras.size <= 4 &&
                        palabras.all { it.first().isUpperCase() || it.lowercase() in setOf("de", "del", "la", "el", "los", "las", "y") }
                    val a = actual
                    if (enCategoria && tipo != null && corta) abrir(limpia, tipo!!, 7)
                    // Reglas sin nombre propio bajo «Magia»: el sistema se llama como el título.
                    else if (enCategoria && tipo == TipoEntidad.SISTEMA && a == null) {
                        abrir(tituloCategoria, TipoEntidad.SISTEMA, 8)
                        if (vineta) actual!!.reglas.add(limpia) else actual!!.descripcion.add(limpia)
                    } else if (enCategoria && tipo != null && a == null && vineta) abrir(limpia.take(60), tipo!!, 8)
                    else if (a != null) { if (vineta && a.tipo == TipoEntidad.SISTEMA) a.reglas.add(limpia) else a.descripcion.add(limpia) }
                }
            }
        }
        return juntar(
            MundoImportado(fichas.map { FichaImportada(it.nombre.take(80), it.tipo, it.descripcion.joinToString("\n"), it.campos, it.reglas) }, eventos),
        )
    }

    /** Un archivo que es la ficha de una sola cosa: los títulos son apartados, nunca otra ficha. */
    private fun ficha(texto: String, archivo: String, tipo: TipoEntidad): FichaImportada {
        var nombre = ""
        var titulo = ""
        var apartado = ""
        val descripcion = ArrayList<String>()
        val sueltos = LinkedHashMap<String, ArrayList<String>>()
        val campos = ArrayList<Pair<String, String>>()
        val reglas = ArrayList<String>()
        for (cruda in texto.split('\n')) {
            val l = cruda.trim()
            val nivel = l.takeWhile { it == '#' }.length
            val sinMarcas = l.drop(nivel).replace("**", "").replace("__", "").trim()
            val vineta = nivel == 0 && Regex("^[-*•]\\s+").containsMatchIn(sinMarcas)
            val limpia = sinMarcas.replace(Regex("^[-*•]\\s+"), "").trim()
            if (limpia.none { it.isLetterOrDigit() }) continue
            val c = campo.matchEntire(limpia)
            when {
                nivel == 1 && titulo.isEmpty() -> titulo = limpia.trimEnd(':')
                nivel > 0 -> apartado = limpia.trimEnd(':')
                c != null && c.groupValues[1].equals("nombre", true) && c.groupValues[2].isNotBlank() && nombre.isEmpty() -> nombre = c.groupValues[2].trim()
                c != null && c.groupValues[2].isNotBlank() -> campos.add(c.groupValues[1].trim() to c.groupValues[2].trim())
                c != null -> apartado = c.groupValues[1].trim()
                vineta && (tipo == TipoEntidad.SISTEMA || tipo == TipoEntidad.PODER) -> reglas.add(limpia)
                apartado.isNotEmpty() -> sueltos.getOrPut(apartado) { ArrayList() }.add(limpia)
                else -> descripcion.add(limpia)
            }
        }
        sueltos.forEach { (k, v) -> campos.add(k to v.joinToString("\n")) }
        return FichaImportada(nombre.ifBlank { titulo.ifBlank { archivo } }.take(80), tipo, descripcion.joinToString("\n"), campos, reglas)
    }

    /** Une lo repetido (por nombre) sin perder nada. */
    fun juntar(vararg partes: MundoImportado): MundoImportado {
        val fichas = partes.flatMap { it.fichas }.filter { it.nombre.isNotBlank() }.groupBy { Texto.normalizar(it.nombre).trim() }.values.map { g ->
            g.first().copy(
                descripcion = g.map { it.descripcion.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n"),
                campos = g.flatMap { it.campos }.distinctBy { Texto.normalizar(it.first) + "|" + Texto.normalizar(it.second) },
                reglas = g.flatMap { it.reglas }.distinctBy { Texto.normalizar(it) },
            )
        }
        val eventos = partes.flatMap { it.eventos }.filter { it.first.isNotBlank() }.distinctBy { Texto.normalizar(it.first) }
        return MundoImportado(fichas, eventos)
    }
}
