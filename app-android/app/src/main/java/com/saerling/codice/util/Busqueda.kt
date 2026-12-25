package com.saerling.codice.util

import java.text.Normalizer

/** Buscar y reemplazar dentro de un texto. No depende de Android. */
object Busqueda {
    data class Opciones(val mayusculas: Boolean = false, val entera: Boolean = false, val sinTildes: Boolean = false)

    private fun plegar(c: Char, o: Opciones): Char {
        val b = if (o.mayusculas) c else c.lowercaseChar()
        if (!o.sinTildes || b.code < 0x80 || b == 'ñ' || b == 'Ñ') return b
        return Normalizer.normalize(b.toString(), Normalizer.Form.NFD)[0]
    }

    /** Mismo largo que [s]: las posiciones valen para el original. */
    private fun plegar(s: String, o: Opciones): String = String(CharArray(s.length) { plegar(s[it], o) })

    /** Dónde aparece [consulta], sin solaparse y en orden. */
    fun buscar(texto: String, consulta: String, o: Opciones = Opciones(), max: Int = 5000): List<IntRange> {
        if (consulta.isEmpty() || consulta.length > texto.length) return emptyList()
        val t = plegar(texto, o)
        val q = plegar(consulta, o)
        val res = ArrayList<IntRange>()
        var i = t.indexOf(q)
        while (i >= 0 && res.size < max) {
            val fin = i + q.length
            val vale = !o.entera || ((i == 0 || !letra(t[i - 1]) || !letra(t[i])) && (fin == t.length || !letra(t[fin]) || !letra(t[fin - 1])))
            if (vale) { res.add(i until fin); i = t.indexOf(q, fin) } else i = t.indexOf(q, i + 1)
        }
        return res
    }

    private fun letra(c: Char) = c.isLetterOrDigit()

    /** «casa» por «hogar» también cambia «Casa» por «Hogar», si no se distinguen mayúsculas y se buscó en minúsculas. */
    fun reemplazo(hallado: String, nuevo: String, consulta: String, o: Opciones): String {
        if (o.mayusculas || nuevo.isEmpty() || hallado.isEmpty() || consulta.any { it.isUpperCase() } || !nuevo[0].isLowerCase()) return nuevo
        val letras = hallado.filter { it.isLetter() }
        return when {
            letras.length > 1 && letras.all { it.isUpperCase() } -> nuevo.uppercase()
            hallado[0].isUpperCase() -> nuevo.replaceFirstChar { it.uppercaseChar() }
            else -> nuevo
        }
    }

    /** Todo el texto cambiado y cuántas veces. */
    fun cambiarTodo(texto: String, consulta: String, nuevo: String, o: Opciones = Opciones()): Pair<String, Int> {
        val r = buscar(texto, consulta, o, Int.MAX_VALUE)
        if (r.isEmpty()) return texto to 0
        val sb = StringBuilder(texto.length + r.size * (nuevo.length - consulta.length).coerceAtLeast(0))
        var pos = 0
        for (x in r) {
            sb.append(texto, pos, x.first).append(reemplazo(texto.substring(x.first, x.last + 1), nuevo, consulta, o))
            pos = x.last + 1
        }
        sb.append(texto, pos, texto.length)
        return sb.toString() to r.size
    }

    /** Un trozo alrededor de lo hallado y dónde queda dentro de él. */
    fun trozo(texto: String, r: IntRange, margen: Int = 42): Pair<String, IntRange> {
        val ini = texto.lastIndexOf('\n', (r.first - 1).coerceAtLeast(0)).let { if (r.first == 0) 0 else it + 1 }
        val fin = texto.indexOf('\n', r.last + 1).let { if (it < 0) texto.length else it }
        var a = maxOf(ini, r.first - margen)
        if (a > ini) a = texto.indexOf(' ', a).let { if (it in a until r.first) it + 1 else a }
        var b = minOf(fin, r.last + 1 + margen * 2)
        if (b < fin) b = texto.lastIndexOf(' ', b).let { if (it > r.last + 1) it else b }
        val antes = if (a > ini) "…" else ""
        return antes + texto.substring(a, b) + (if (b < fin) "…" else "") to (r.first - a + antes.length)..(r.last - a + antes.length)
    }
}
