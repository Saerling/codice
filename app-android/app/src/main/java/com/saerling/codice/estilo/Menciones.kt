package com.saerling.codice.estilo

import com.saerling.codice.datos.Entidad

/** Qué fichas se nombran en un texto (por su nombre o sus otros nombres, palabra completa). */
object Menciones {
    private fun posiciones(texto: String, nombre: String): Sequence<Int> = sequence {
        var i = texto.indexOf(nombre, ignoreCase = true)
        while (i >= 0) {
            val fin = i + nombre.length
            val suelta = (i == 0 || !texto[i - 1].isLetterOrDigit()) && (fin == texto.length || !texto[fin].isLetterOrDigit())
            // «Luz» no es «luz»; pero «la herrera» sí puede ir al empezar una frase.
            if (suelta && (!nombre[0].isUpperCase() || texto[i].isUpperCase())) yield(i)
            i = texto.indexOf(nombre, i + 1, ignoreCase = true)
        }
    }

    private fun nombres(entidades: List<Entidad>) =
        entidades.filter { !it.propuesta && it.tipo != com.saerling.codice.datos.TipoEntidad.DOCUMENTO }.flatMap { e -> e.nombres.map { it.trim() }.filter { it.length > 1 }.map { it to e } }.sortedByDescending { it.first.length }

    /** La ficha cuyo nombre está justo en el cursor, si hay alguna. El nombre más largo gana. */
    fun enCursor(texto: String, cursor: Int, entidades: List<Entidad>): Entidad? {
        if (texto.isEmpty() || cursor !in 0..texto.length) return null
        val a = maxOf(0, cursor - 60)
        val trozo = texto.substring(a, minOf(texto.length, cursor + 60))
        val c = cursor - a
        return nombres(entidades).firstOrNull { (n, _) -> posiciones(trozo, n).any { c in it..(it + n.length) } }?.second
    }

    /** Cada nombre de una ficha en el texto, con su sitio, en orden y sin encimarse (el nombre más largo gana). */
    fun todas(texto: String, entidades: List<Entidad>): List<Pair<IntRange, String>> {
        val tomadas = java.util.BitSet(texto.length)
        val res = ArrayList<Pair<IntRange, String>>()
        for ((n, e) in nombres(entidades)) for (i in posiciones(texto, n)) {
            if (tomadas.nextSetBit(i).let { it >= 0 && it < i + n.length }) continue
            tomadas.set(i, i + n.length)
            res.add((i until i + n.length) to e.id)
        }
        return res.sortedBy { it.first.first }
    }

    /** Las que salen en el texto, primero las que aparecen antes. */
    fun en(texto: String, entidades: List<Entidad>): List<Entidad> =
        nombres(entidades).mapNotNull { (n, e) -> posiciones(texto, n).firstOrNull()?.let { it to e } }.sortedBy { it.first }.map { it.second }.distinctBy { it.id }
}
