package com.saerling.codice.estilo

import com.saerling.codice.util.Texto

/**
 * Capa 1 de la Musa: reglas de estilo SIN IA. Corre en cada pulsación
 * (con un pequeño retardo) y tarda milisegundos en una escena normal.
 */
enum class TipoMarca(val etiqueta: String) {
    MULETILLA("Muletilla"),
    ADVERBIO_MENTE("Adverbio -mente"),
    REPETICION("Repetición"),
    FRASE_LARGA("Frase larga"),
}

data class Marca(val inicio: Int, val fin: Int, val tipo: TipoMarca, val detalle: String)

data class ResumenEstilo(
    val palabras: Int = 0,
    val frases: Int = 0,
    val mediaPalabrasFrase: Double = 0.0,
    val porcentajeDialogo: Int = 0,
    val muletillas: Int = 0,
    val adverbios: Int = 0,
    val repeticiones: Int = 0,
    val frasesLargas: Int = 0,
)

data class Analisis(val marcas: List<Marca>, val resumen: ResumenEstilo) {
    companion object {
        val VACIO = Analisis(emptyList(), ResumenEstilo())
    }
}

class AnalizadorEstilo(
    muletillas: Collection<String> = MULETILLAS_POR_DEFECTO,
    private val ventanaRepeticion: Int = 40,
    private val limiteFraseLarga: Int = 35,
) {
    private data class Token(val inicio: Int, val fin: Int, val original: String, val norm: String)

    // Muletillas de varias palabras se guardan como secuencias de tokens.
    private val secuencias: List<List<String>> = muletillas
        .map { m -> Texto.palabra.findAll(Texto.normalizar(m)).map { it.value }.toList() }
        .filter { it.isNotEmpty() }
        .sortedByDescending { it.size }

    fun analizar(texto: String): Analisis {
        if (texto.isBlank()) return Analisis.VACIO
        val tokens = Texto.palabra.findAll(texto)
            .map { Token(it.range.first, it.range.last + 1, it.value, Texto.normalizar(it.value)) }
            .toList()
        val marcas = ArrayList<Marca>()
        val ocupados = BooleanArray(tokens.size)

        // 1) Muletillas (también de varias palabras: "de repente", "o sea").
        var nMuletillas = 0
        var i = 0
        while (i < tokens.size) {
            var avanzo = false
            for (sec in secuencias) {
                if (i + sec.size <= tokens.size && sec.indices.all { tokens[i + it].norm == sec[it] }) {
                    val ini = tokens[i].inicio
                    val fin = tokens[i + sec.size - 1].fin
                    marcas.add(Marca(ini, fin, TipoMarca.MULETILLA, texto.substring(ini, fin)))
                    for (k in 0 until sec.size) ocupados[i + k] = true
                    nMuletillas++
                    i += sec.size
                    avanzo = true
                    break
                }
            }
            if (!avanzo) i++
        }

        // 2) Adverbios en -mente.
        var nAdverbios = 0
        tokens.forEachIndexed { idx, t ->
            if (!ocupados[idx] && esAdverbioMente(t.norm)) {
                marcas.add(Marca(t.inicio, t.fin, TipoMarca.ADVERBIO_MENTE, t.original))
                ocupados[idx] = true
                nAdverbios++
            }
        }

        // 3) Repeticiones cercanas (misma raíz dentro de la ventana).
        var nRepeticiones = 0
        val ultimaVez = HashMap<String, Int>()
        val yaMarcado = BooleanArray(tokens.size)
        tokens.forEachIndexed { idx, t ->
            if (t.norm.length < 5 || t.norm in PALABRAS_VACIAS || t.original[0].isUpperCase() || ocupados[idx]) return@forEachIndexed
            val raiz = raiz(t.norm)
            val previo = ultimaVez[raiz]
            if (previo != null && idx - previo <= ventanaRepeticion) {
                if (!yaMarcado[previo]) {
                    val p = tokens[previo]
                    marcas.add(Marca(p.inicio, p.fin, TipoMarca.REPETICION, p.original))
                    yaMarcado[previo] = true
                }
                marcas.add(Marca(t.inicio, t.fin, TipoMarca.REPETICION, t.original))
                yaMarcado[idx] = true
                nRepeticiones++
            }
            ultimaVez[raiz] = idx
        }

        // 4) Frases y diálogo.
        val frases = frases(texto)
        var nLargas = 0
        var totalPalabrasFrases = 0
        for ((ini, fin) in frases) {
            val n = Texto.contarPalabras(texto.substring(ini, fin))
            totalPalabrasFrases += n
            if (n > limiteFraseLarga) {
                marcas.add(Marca(ini, fin, TipoMarca.FRASE_LARGA, "$n palabras"))
                nLargas++
            }
        }
        val parrafos = Texto.parrafos(texto)
        val dialogos = parrafos.count { (_, p) -> p.trimStart().let { it.startsWith("—") || it.startsWith("–") || it.startsWith("-") } }

        val resumen = ResumenEstilo(
            palabras = tokens.size,
            frases = frases.size,
            mediaPalabrasFrase = if (frases.isEmpty()) 0.0 else totalPalabrasFrases.toDouble() / frases.size,
            porcentajeDialogo = if (parrafos.isEmpty()) 0 else dialogos * 100 / parrafos.size,
            muletillas = nMuletillas,
            adverbios = nAdverbios,
            repeticiones = nRepeticiones,
            frasesLargas = nLargas,
        )
        return Analisis(marcas.sortedBy { it.inicio }, resumen)
    }

    private fun frases(texto: String): List<Pair<Int, Int>> {
        val res = ArrayList<Pair<Int, Int>>()
        var inicio = -1
        var i = 0
        while (i < texto.length) {
            val c = texto[i]
            if (inicio < 0 && (c.isLetterOrDigit() || c == '¿' || c == '¡')) inicio = i
            val corte = c == '.' || c == '!' || c == '?' || c == '…' || c == '\n'
            if (corte && inicio >= 0) {
                var fin = i + 1
                while (fin < texto.length && texto[fin] in ".!?…»\"") fin++
                if (Texto.contarPalabras(texto.substring(inicio, fin)) > 0) res.add(inicio to fin)
                inicio = -1
                i = fin
                continue
            }
            i++
        }
        if (inicio >= 0 && Texto.contarPalabras(texto.substring(inicio)) > 0) res.add(inicio to texto.length)
        return res
    }

    companion object {
        val MULETILLAS_POR_DEFECTO = listOf(
            "entonces", "de repente", "de pronto", "en realidad", "realmente", "básicamente",
            "simplemente", "literalmente", "obviamente", "prácticamente", "o sea", "en plan",
            "de alguna manera", "de cierta forma", "un poco", "algo así", "como que",
            "en ese momento", "en ese instante", "sin más", "por supuesto",
        )

        private val NO_ADVERBIOS = setOf(
            "mente", "demente", "clemente", "inclemente", "vehemente", "atormente",
            "complemente", "implemente", "documente", "experimente", "alimente",
            "fermente", "comente", "lamente", "aumente", "fomente", "cimente", "sedimente",
        )

        private val PALABRAS_VACIAS = setOf(
            "porque", "cuando", "donde", "entre", "sobre", "hasta", "desde", "aunque", "mientras",
            "tenia", "habia", "estaba", "estaban", "habian", "tenian", "todos", "todas", "otros",
            "otras", "mismo", "misma", "nunca", "siempre", "tambien", "despues", "antes", "ahora",
            "todavia", "contra", "segun", "durante", "cuanto", "algun", "alguna", "alguien",
            "nadie", "nada", "parecia", "estoy", "estaba", "puede", "podia", "tiene", "tenia",
            "hacia", "cuando", "aquel", "aquella", "aquello", "estos", "estas", "esos", "esas",
            "solo", "sola", "quiza", "quizas", "luego", "pero", "pues", "como", "dijo",
        )

        fun esAdverbioMente(norm: String): Boolean {
            if (!norm.endsWith("mente") || norm in NO_ADVERBIOS) return false
            val raiz = norm.removeSuffix("mente")
            if (raiz.length < 4) return false
            return raiz.last() in "aelznrs"
        }

        /** Raíz muy simple para agrupar plural/singular y género. */
        fun raiz(norm: String): String = when {
            norm.length > 6 && norm.endsWith("es") -> norm.dropLast(2)
            norm.length > 5 && (norm.endsWith("s")) -> norm.dropLast(1)
            else -> norm
        }.let { if (it.length > 5 && (it.endsWith("a") || it.endsWith("o"))) it.dropLast(1) else it }
    }
}
