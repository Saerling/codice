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
    /**
     * Un texto largo en partes que caben en la memoria de la Musa, cortadas entre párrafos. Cada una repite el final de la
     * anterior, para que no pierda el hilo.
     */
    fun partes(texto: String, maximo: Int = 9000, repite: Int = 500): List<String> {
        if (texto.length <= maximo) return listOf(texto)
        val res = ArrayList<String>()
        var ini = 0
        while (true) {
            if (texto.length - ini <= maximo) { res.add(texto.substring(ini)); return res }
            val tope = ini + maximo
            // Mejor entre párrafos; si no hay, entre frases o palabras. Nunca tan pronto que la parte quede en nada.
            fun corte(s: String) = texto.lastIndexOf(s, tope - s.length).takeIf { it > ini + maximo / 2 }?.let { it + s.length }
            val fin = corte("\n") ?: corte(". ") ?: corte(" ") ?: tope
            res.add(texto.substring(ini, fin))
            var sigue = texto.indexOf('\n', fin - repite) + 1
            if (sigue !in (fin - repite)..(fin - 1)) sigue = fin
            ini = sigue
        }
    }

    fun recortar(s: String, maxCaracteres: Int): String {
        if (s.length <= maxCaracteres) return s
        val corte = s.lastIndexOf(' ', maxCaracteres).takeIf { it > maxCaracteres / 2 } ?: maxCaracteres
        return s.substring(0, corte) + " […]"
    }

    fun nuevoId(): String = java.util.UUID.randomUUID().toString().substring(0, 8)
}
