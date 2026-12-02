package com.saerling.codice.util

import java.text.Normalizer

object Texto {
    private val diacriticos = Regex("\\p{Mn}+")
    val palabra = Regex("[\\p{L}\\p{M}\\p{N}]+")

    /** minúsculas y sin tildes: "Ánimo" -> "animo" (la ñ se conserva). */
    fun normalizar(s: String): String {
        val conservado = s.lowercase().replace('ñ', '\u0001')
        return Normalizer.normalize(conservado, Normalizer.Form.NFD)
            .replace(diacriticos, "")
            .replace('\u0001', 'ñ')
    }

    fun contarPalabras(s: String): Int = palabra.findAll(s).count()

    /** Párrafos no vacíos con su posición en el texto. */
    fun parrafos(s: String): List<Pair<Int, String>> {
        val res = ArrayList<Pair<Int, String>>()
        var pos = 0
        for (linea in s.split('\n')) {
            if (linea.isNotBlank()) res.add(pos to linea)
            pos += linea.length + 1
        }
        return res
    }

    /** Recorta un texto largo para un prompt sin cortar palabras. */
    fun recortar(s: String, maxCaracteres: Int): String {
        if (s.length <= maxCaracteres) return s
        val corte = s.lastIndexOf(' ', maxCaracteres).takeIf { it > maxCaracteres / 2 } ?: maxCaracteres
        return s.substring(0, corte) + " […]"
    }

    fun nuevoId(): String = java.util.UUID.randomUUID().toString().substring(0, 8)
}
