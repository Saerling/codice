package com.saerling.codice.estilo

import com.saerling.codice.formato.Marcado

/** Parte una escena en frases para leerla en voz alta, con el sitio de cada una en el texto. */
object VozAlta {
    data class Frase(val ini: Int, val fin: Int, val dicha: String)

    private const val MAXIMO = 600

    fun frases(texto: String): List<Frase> {
        val res = ArrayList<Frase>()
        var pos = 0
        for (l in texto.split('\n')) {
            val base = pos
            pos += l.length + 1
            if (l.isBlank() || Marcado.esCorte(l) || Marcado.imagenDe(l) != null) continue
            var ini = 0
            var i = 0
            fun soltar(fin: Int) {
                var a = ini; var b = fin
                while (a < b && l[a].isWhitespace()) a++
                while (b > a && l[b - 1].isWhitespace()) b--
                val dicha = decible(l.substring(a, b))
                if (dicha.any { it.isLetterOrDigit() }) res.add(Frase(base + a, base + b, dicha))
                ini = fin
            }
            while (i < l.length) {
                val c = l[i]
                if (c in ".!?…") {
                    var f = i + 1
                    while (f < l.length && l[f] in ".!?…»\"”)*—―") f++
                    // «¡Eh! —gritó»: la frase no acaba si sigue en minúscula o con la raya del narrador.
                    val sigue = l.substring(f).trimStart().firstOrNull()
                    if (f >= l.length || l[f] == ' ' && sigue != null && !sigue.isLowerCase() && sigue !in "—―–") { soltar(f); i = f; continue }
                    i = f; continue
                }
                if (i - ini > MAXIMO && c == ' ') soltar(i)
                i++
            }
            if (ini < l.length) soltar(l.length)
        }
        return res
    }

    /** Sin marcas de formato; la raya se vuelve una pausa. */
    fun decible(s: String): String = s.replace(Regex("[*_#~]+"), "").replace(Regex("\\s*[—―–]+\\s*"), ", ").trim(' ', ',').replace(Regex("\\s+"), " ").replace(Regex(",\\s*([.,;:!?])"), "$1")

    /** La frase donde está el cursor, o la siguiente. */
    fun desde(frases: List<Frase>, cursor: Int): Int = frases.indexOfFirst { it.fin > cursor }.coerceAtLeast(0)
}
