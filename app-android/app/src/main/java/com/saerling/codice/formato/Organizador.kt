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
        "personajes?|characters?" to TipoEntidad.PERSONAJE,
        "lugares?|locaciones|geograf[ií]a|places?|locations?" to TipoEntidad.LUGAR,
        "magia|sistemas?( de magia)?|reglas|magic( system)?" to TipoEntidad.SISTEMA,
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
        val fichas = ArrayList<Borrador>()
        val eventos = ArrayList<Pair<String, String>>()
        var enCategoria = false
        var tipo: TipoEntidad? = null
        var nivelCategoria = 0
        var actual: Borrador? = null
        fun abrir(nombre: String, t: TipoEntidad, nivel: Int) { actual = Borrador(nombre, t, nivel).also { fichas.add(it) } }

        for (cruda in texto.split('\n')) {
            val l = cruda.trim()
            if (l.isEmpty()) continue
            val nivel = l.takeWhile { it == '#' }.length
            val sinMarcas = l.drop(nivel).replace("**", "").replace("__", "").trim()
            val vineta = nivel == 0 && Regex("^[-*•]\\s+").containsMatchIn(sinMarcas)
            val limpia = sinMarcas.replace(Regex("^[-*•]\\s+"), "").trim()
            val titulo = limpia.trimEnd(':').trim()
            val cat = if (!vineta && titulo.length <= 30) categorias.firstOrNull { it.first.matches(titulo) } else null
            val c = campo.matchEntire(limpia)
            when {
                cat != null -> { enCategoria = true; tipo = cat.second; nivelCategoria = nivel; actual = null }
                c != null && c.groupValues[1].equals("nombre", true) && c.groupValues[2].isNotBlank() -> {
                    val t = tipo ?: unaSola?.second ?: TipoEntidad.PERSONAJE
                    val a = actual
                    if (a != null && unaSola != null && fichas.size == 1) a.nombre = c.groupValues[2].trim()
                    else if (a == null || !a.nombre.equals(c.groupValues[2].trim(), true)) abrir(c.groupValues[2].trim(), t, 9)
                }
                nivel > 0 -> {
                    if (enCategoria && nivelCategoria > 0 && nivel <= nivelCategoria) { enCategoria = false; tipo = null; actual = null }
                    else if (enCategoria && tipo != null) abrir(titulo, tipo!!, nivel)
                    else actual = null
                }
                enCategoria && tipo == null -> {
                    val partes = limpia.split(Regex("\\s*[:—–]\\s*"), limit = 2)
                    eventos.add(if (partes.size == 2 && partes[0].length <= 30) partes[1] to partes[0] else limpia to "")
                }
                c != null -> {
                    // «- Kaelen: un niño reencarnado» en una lista, o «Edad: 6» dentro de una ficha.
                    val (etiqueta, valor) = c.groupValues[1].trim() to c.groupValues[2].trim()
                    val a = actual
                    if (enCategoria && tipo != null && (a == null || vineta && a.nivel == 8) && valor.isNotBlank()) {
                        abrir(etiqueta, tipo!!, 8); actual!!.descripcion.add(valor)
                    } else {
                        if (a == null && unaSola != null) abrir(unaSola.first, unaSola.second, 1)
                        actual?.campos?.add(etiqueta to valor)
                    }
                }
                else -> {
                    if (actual == null && unaSola != null) abrir(unaSola.first, unaSola.second, 1)
                    val corta = !vineta && limpia.length <= 40 && limpia.last() !in ".,;:!?" && limpia.split(' ').size <= 5
                    val a = actual
                    if (enCategoria && tipo != null && corta && unaSola == null) abrir(limpia, tipo!!, 7)
                    else if (enCategoria && tipo != null && a == null && vineta) abrir(limpia.take(60), tipo!!, 8)
                    else if (a != null) { if (vineta && a.tipo == TipoEntidad.SISTEMA) a.reglas.add(limpia) else a.descripcion.add(limpia) }
                }
            }
        }
        return juntar(
            MundoImportado(fichas.map { FichaImportada(it.nombre.take(80), it.tipo, it.descripcion.joinToString("\n"), it.campos, it.reglas) }, eventos),
        )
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
