package com.saerling.codice.ia

import com.saerling.codice.util.Texto
import kotlin.math.ln

/**
 * Recupera los fragmentos más relevantes para una consulta (BM25).
 * Es la versión sin IA; la interfaz permite cambiarla por EmbeddingGemma
 * (búsqueda por significado) sin tocar el resto de la app.
 */
data class Fragmento(val id: String, val texto: String)

interface Recuperador {
    fun indexar(fragmentos: List<Fragmento>)
    fun buscar(consulta: String, k: Int = 6): List<Pair<Fragmento, Double>>
}

class RecuperadorPalabras(private val k1: Double = 1.4, private val b: Double = 0.75) : Recuperador {
    private var docs: List<Fragmento> = emptyList()
    private var terminos: List<Map<String, Int>> = emptyList()
    private var largos: IntArray = IntArray(0)
    private var df: Map<String, Int> = emptyMap()
    private var largoMedio = 1.0

    override fun indexar(fragmentos: List<Fragmento>) {
        docs = fragmentos
        terminos = fragmentos.map { f -> tokens(f.texto).groupingBy { it }.eachCount() }
        largos = IntArray(terminos.size) { i -> terminos[i].values.sum() }
        largoMedio = if (largos.isEmpty()) 1.0 else largos.average().coerceAtLeast(1.0)
        val conteo = HashMap<String, Int>()
        terminos.forEach { m -> m.keys.forEach { t -> conteo[t] = (conteo[t] ?: 0) + 1 } }
        df = conteo
    }

    override fun buscar(consulta: String, k: Int): List<Pair<Fragmento, Double>> {
        val q = tokens(consulta).distinct()
        if (q.isEmpty() || docs.isEmpty()) return emptyList()
        val n = docs.size.toDouble()
        return docs.indices.map { i ->
            var puntaje = 0.0
            for (t in q) {
                val f = terminos[i][t] ?: continue
                val dft = df[t] ?: 0
                val idf = ln(1 + (n - dft + 0.5) / (dft + 0.5))
                puntaje += idf * (f * (k1 + 1)) / (f + k1 * (1 - b + b * largos[i] / largoMedio))
            }
            docs[i] to puntaje
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(k)
    }

    private fun tokens(s: String): List<String> =
        Texto.palabra.findAll(Texto.normalizar(s)).map { it.value }
            .filter { it.length > 2 && it !in VACIAS }
            .map { AnalizadorRaiz.raiz(it) }
            .toList()

    private companion object {
        val VACIAS = setOf(
            "que", "los", "las", "del", "con", "por", "para", "una", "uno", "unos", "unas", "como",
            "pero", "mas", "sus", "les", "fue", "era", "son", "esta", "este", "esto", "ese", "esa",
            "eso", "hay", "sin", "sobre", "entre", "cuando", "donde", "quien", "que", "cual", "muy",
            "ya", "todo", "toda", "todos", "todas", "tambien", "hasta", "desde", "ella", "ellos",
        )
    }
}

internal object AnalizadorRaiz {
    fun raiz(norm: String): String = com.saerling.codice.estilo.AnalizadorEstilo.raiz(norm)
}
