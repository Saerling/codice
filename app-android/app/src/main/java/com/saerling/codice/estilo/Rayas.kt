package com.saerling.codice.estilo

import com.saerling.codice.util.Texto

/** Una raya de diálogo mal puesta: el tramo [ini, fin) se cambia por [puesto]. */
data class ErrorRaya(val ini: Int, val fin: Int, val puesto: String, val porque: String)

/**
 * Rayas de diálogo según el uso del español:
 *   —Hola —dijo Ana—. ¿Qué tal?
 * Se abre con raya (no guion) y pegada; el inciso va con espacio antes y pegado después; al volver a hablar, la raya va
 * pegada a la palabra y el signo, después. Solo mira líneas que empiezan como diálogo.
 */
object Rayas {
    const val GUION = "Se abre con raya, no con guion"
    const val PEGADA = "La raya va pegada a lo que se dice"
    const val ESPACIO_ANTES = "Antes de la raya del narrador va un espacio"
    const val PEGADA_NARRADOR = "La raya del narrador va pegada a su palabra"
    const val CIERRE = "La raya que cierra va pegada, y el signo después"
    const val PUNTO = "Si el narrador sigue con «dijo», antes no va punto"

    private val DECIR = setOf(
        "dijo", "dije", "dijeron", "pregunto", "preguntaron", "respondio", "contesto", "susurro", "grito", "murmuro", "exclamo", "anadio", "replico",
        "insistio", "admitio", "explico", "ordeno", "suplico", "bromeo", "mascullo", "interrumpio", "solto", "sentencio", "aseguro", "repitio",
        "dice", "pregunta", "responde", "contesta", "susurra", "murmura", "anade", "exclama", "gruno", "protesto", "confeso", "mintio", "corrigio", "continuo", "prosiguio",
    )
    private val ABREVIATURAS = setOf("etc", "sr", "sra", "srta", "dr", "dra", "ud", "uds", "prof", "lic", "ing", "av", "st", "jr", "vs", "gral", "cap")
    private const val RAYAS = "—―–"
    private const val CIERRES = ".,;:!?…)»\"”"

    fun revisar(texto: String): List<ErrorRaya> {
        val res = ArrayList<ErrorRaya>()
        var pos = 0
        for (l in texto.split('\n')) {
            linea(l, pos, res)
            pos += l.length + 1
        }
        // Dos rayas seguidas pueden reclamar el mismo espacio: manda la primera, y la otra sale en la siguiente vuelta.
        var hasta = -1
        return res.filter { e -> (e.ini >= hasta).also { if (it) hasta = maxOf(hasta, e.fin) } }
    }

    fun arreglar(texto: String): String {
        var t = texto
        // Arreglar una puede dejar a la vista otra (primero el guion, luego sus espacios).
        repeat(3) {
            val e = revisar(t).ifEmpty { return t }
            val sb = StringBuilder(t)
            e.sortedByDescending { it.ini }.forEach { sb.replace(it.ini, it.fin, it.puesto) }
            t = sb.toString()
        }
        return t
    }

    private fun linea(l: String, base: Int, res: MutableList<ErrorRaya>) {
        var i = 0
        while (i < l.length && (l[i].isWhitespace() || l[i] == '*')) i++
        if (i >= l.length) return
        fun anotar(a: Int, b: Int, puesto: String, porque: String) { res.add(ErrorRaya(base + a, base + b, puesto, porque)) }
        val abre = l[i]
        // Un corte de escena («---», «* * *») o una línea sin letras no es un diálogo.
        if (l.none { it.isLetter() }) return
        if (abre == '-') {
            var j = i; while (j < l.length && l[j] == '-') j++
            var k = j; while (k < l.length && l[k] == ' ') k++
            val c = l.getOrNull(k) ?: return
            if (j - i > 3 || !(c.isLetter() || c in "¿¡…*")) return
            // Una lista («- leche») o un sufijo («-ismo») no es un diálogo: hace falta que suene a alguien hablando.
            val resto = l.substring(k)
            val habla = resto.trimStart('*', '¿', '¡', '…').firstOrNull()?.isUpperCase() == true &&
                (resto.any { it in "¿¡" } || resto.trimEnd().last() in ".!?…—" || Regex(" [-—–] ?\\p{Ll}").containsMatchIn(resto))
            if (!habla) return
            anotar(i, k, "—", GUION)
            i = k
        } else if (abre in RAYAS) {
            var k = i + 1; while (k < l.length && l[k] == ' ') k++
            if (k >= l.length) return
            if (k > i + 1) anotar(i + 1, k, "", PEGADA)
            if (abre == '–') anotar(i, i + 1, "—", GUION)
            i = k
        } else return

        // Con un diálogo dentro de comillas las rayas son de otro: no se toca nada.
        val comillas = l.indexOfFirst { it in "«“" }
        if (comillas >= 0 && l.substring(comillas).any { it in RAYAS } || Regex(":\\s*[«“]?[—―–]").containsMatchIn(l)) return

        // Lo que sigue: raya que abre al narrador, raya que cierra, y así.
        var narrador = false
        while (i < l.length) {
            val c = l[i]
            val entreLetras = l.getOrNull(i - 1)?.isLetterOrDigit() == true && l.getOrNull(i + 1)?.isLetterOrDigit() == true
            val raya = c in RAYAS && !(c == '–' && entreLetras) ||
                c == '-' && (l.getOrNull(i - 1) == ' ' && (l.getOrNull(i + 1)?.isLowerCase() == true || l.getOrNull(i + 1) == ' ' && Texto.normalizar(Texto.palabra.find(l, i)?.value.orEmpty()) in DECIR) || narrador && !entreLetras && l.getOrNull(i - 1)?.isLetter() == true && l.getOrNull(i + 1).let { it != null && (it in CIERRES || it == ' ') })
            if (!raya) { i++; continue }
            val antes = l.getOrNull(i - 1)
            var k = i + 1; while (k < l.length && l[k] == ' ') k++
            val despues = l.getOrNull(k)
            var a = i; while (a > 0 && l[a - 1] == ' ') a--
            val previo = l.getOrNull(a - 1)
            if (!narrador) {
                // Cierra lo dicho («*—Hola—*», «—Espera—.»): raro, pero no se toca.
                if (despues == null || despues == '*' || despues in CIERRES || despues in RAYAS) return
                // «Hola. —dijo Ana»: con verbo de decir no hay punto. «…», «?» y «!» sí se quedan.
                val palabra = Texto.palabra.find(l, k)?.takeIf { it.range.first == k }?.value.orEmpty()
                // «—Pero yo— No, espera»: una frase que se corta. No hay forma de saberlo, no se toca.
                if (antes != ' ' && despues.isUpperCase()) return
                val abreviatura = Texto.palabra.findAll(l.substring(0, (a - 1).coerceAtLeast(0))).lastOrNull()?.value.orEmpty().let { Texto.normalizar(it) in ABREVIATURAS || it.length <= 2 && it.all { x -> x.isUpperCase() } }
                val sobra = previo == '.' && !abreviatura && l.getOrNull(a - 2) != '.' && palabra.isNotEmpty() && palabra[0].isLowerCase() && Texto.normalizar(palabra) in DECIR
                val coma = previo == ',' && Texto.normalizar(palabra) in DECIR
                if (sobra || coma) anotar(a - 1, k, " —", PUNTO)
                else if (antes != ' ') anotar(i, k, " —", ESPACIO_ANTES)
                else if (k > i + 1) anotar(i, k, "—", PEGADA_NARRADOR)
                else if (c != '—') anotar(i, i + 1, "—", GUION)
                narrador = true
            } else {
                // «dijo Ana. —Y tú» → «dijo Ana—. Y tú»
                val signo = previo == ',' || previo == '.' && (despues?.isUpperCase() == true || despues in setOf('¿', '¡'))
                when {
                    despues == null -> if (a != i) anotar(a, i, "", CIERRE)
                    signo && l.getOrNull(a - 2) != '.' -> anotar(a - 1, k, "—$previo ", CIERRE)
                    // «dijo Ana —. Y tú»
                    a != i && despues in CIERRES -> anotar(a, i, "", CIERRE)
                    // «dijo Ana —y tú»: puede ser otra cosa. No se toca.
                    a != i -> return
                    c != '—' -> anotar(i, i + 1, "—", GUION)
                }
                narrador = false
            }
            i = maxOf(k, i + 1)
        }
    }
}
