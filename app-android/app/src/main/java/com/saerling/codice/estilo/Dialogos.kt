package com.saerling.codice.estilo

import com.saerling.codice.datos.Entidad
import com.saerling.codice.util.Texto

enum class FuenteHablante { MANUAL, INCISO, ALTERNANCIA, NINGUNA }

/** Un párrafo de diálogo, con quién lo dice (si se sabe) y lo que dice. */
data class LineaDialogo(
    val inicio: Int,
    val fin: Int,
    val huella: String,
    val hablanteId: String?,
    val fuente: FuenteHablante,
    val dicho: String,
    val parrafo: Int,
)

/**
 * Reconoce quién habla en cada diálogo sin IA:
 *  1. lo que el autor marcó a mano;
 *  2. el nombre que aparece en el inciso («—Ya voy —dijo Kaelen.») o antes de los dos puntos;
 *  3. en una conversación de dos, los turnos que se alternan.
 * Lo que queda dudoso se puede preguntar a la Musa o marcar a mano.
 */
object Dialogos {

    private val VERBOS = setOf(
        "dijo", "pregunto", "respondio", "contesto", "susurro", "grito", "murmuro", "exclamo", "anadio", "replico",
        "insistio", "admitio", "explico", "ordeno", "suplico", "bromeo", "mascullo", "interrumpio", "solto", "sentencio",
        "aseguro", "penso", "rio", "sonrio", "suspiro", "dice", "pregunta", "responde", "susurra", "grita", "murmura",
    )

    fun huella(parrafo: String): String = Texto.normalizar(parrafo).filter { it.isLetterOrDigit() }.take(48)

    fun esDialogo(p: String): Boolean {
        val s = p.trimStart('*', ' ', '\t')
        return s.startsWith("—") || s.startsWith("―") || s.startsWith("–") || s.startsWith("«") || s.startsWith("\"") || s.startsWith("“") ||
            Regex("^[\\p{Lu}][\\p{L}]+(\\s[\\p{Lu}][\\p{L}]+)?\\s*(dijo|preguntó|respondió|gritó|susurró)?\\s*:\\s*[—―–«\"“]").containsMatchIn(s)
    }

    /** Lo que se dice (sin los incisos del narrador). */
    fun dicho(p: String): String {
        val s = p.replace("*", "").trim()
        if (s.startsWith("«") || s.startsWith("\"") || s.startsWith("“")) {
            return Regex("[«\"“]([^»\"”]+)[»\"”]").findAll(s).joinToString(" ") { it.groupValues[1].trim() }
        }
        val partes = s.split('—', '―', '–')
        // partes[0] vacío (o «Kaelen:»), luego dicho, inciso, dicho, inciso…
        // El signo que sigue al inciso («—dijo Ilse—. Mira») cierra lo que venía antes.
        return partes.drop(1).filterIndexed { i, _ -> i % 2 == 0 }.map { it.trim() }.filter { it.isNotEmpty() }.fold("") { hecho, trozo ->
            val signos = trozo.takeWhile { it in ".,;:…" }
            val resto = trozo.drop(signos.length).trim()
            val cierra = if (hecho.isEmpty() || hecho.last() in ".,;:…?!") "" else signos
            (hecho + cierra + if (hecho.isEmpty() || resto.isEmpty()) resto else " $resto").trim()
        }
    }

    /** Texto del narrador dentro del párrafo (incisos y lo que va antes de los dos puntos). */
    private fun incisos(p: String): String {
        val s = p.replace("*", "").trim()
        if (s.startsWith("«") || s.startsWith("\"") || s.startsWith("“")) return s.replace(Regex("[«\"“][^»\"”]*[»\"”]"), " ")
        val partes = s.split('—', '―', '–')
        return (listOf(partes.first()) + partes.drop(1).filterIndexed { i, _ -> i % 2 == 1 }).joinToString(" ")
    }

    private fun hablanteEnInciso(inciso: String, personajes: List<Entidad>): String? {
        if (inciso.isBlank()) return null
        val palabras = Texto.palabra.findAll(inciso).toList()
        // Primero el nombre que va junto a un verbo de decir; si no, el primero que aparezca.
        var mejor: Pair<Int, String>? = null
        for (e in personajes) {
            for (n in e.nombres.filter { it.length > 1 }) {
                val m = Regex("(?<![\\p{L}])" + Regex.escape(n) + "(?![\\p{L}])").find(inciso) ?: continue
                val idx = palabras.indexOfFirst { it.range.first >= m.range.first }
                val cercaDeVerbo = (maxOf(0, idx - 3)..minOf(palabras.lastIndex, idx + 3)).any { Texto.normalizar(palabras[it].value) in VERBOS }
                val puntaje = (if (cercaDeVerbo) 0 else 1000) + m.range.first
                if (mejor == null || puntaje < mejor.first) mejor = puntaje to e.id
            }
        }
        return mejor?.second
    }

    fun analizar(texto: String, personajes: List<Entidad>, manuales: Map<String, String>): List<LineaDialogo> {
        val res = ArrayList<LineaDialogo>()
        var pos = 0
        var indice = 0
        var anterior: LineaDialogo? = null
        var antesDeAnterior: LineaDialogo? = null
        for (linea in texto.split('\n')) {
            val ini = pos
            pos += linea.length + 1
            if (linea.isBlank()) continue
            indice++
            if (!esDialogo(linea)) { anterior = null; antesDeAnterior = null; continue }
            val h = huella(linea)
            var id: String? = null
            var fuente = FuenteHablante.NINGUNA
            manuales[h]?.let { id = it.ifBlank { null }; fuente = FuenteHablante.MANUAL }
            if (fuente == FuenteHablante.NINGUNA) {
                hablanteEnInciso(incisos(linea), personajes)?.let { id = it; fuente = FuenteHablante.INCISO }
            }
            if (fuente == FuenteHablante.NINGUNA) {
                val a = anterior?.hablanteId
                val b = antesDeAnterior?.hablanteId
                if (a != null && b != null && a != b) { id = b; fuente = FuenteHablante.ALTERNANCIA }
            }
            val l = LineaDialogo(ini, ini + linea.length, h, id, fuente, dicho(linea), indice)
            res.add(l)
            antesDeAnterior = anterior
            anterior = l
        }
        return res
    }

    /** Frases de cada personaje en un conjunto de textos (para su ficha). */
    fun frasesDe(entidadId: String, textos: List<Pair<String, String>>, personajes: List<Entidad>, manuales: (String) -> Map<String, String>): List<Pair<String, String>> =
        textos.flatMap { (escenaId, t) ->
            analizar(t, personajes, manuales(escenaId)).filter { it.hablanteId == entidadId && it.dicho.length in 12..220 }.map { escenaId to it.dicho }
        }
}
