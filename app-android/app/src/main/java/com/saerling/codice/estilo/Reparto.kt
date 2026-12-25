package com.saerling.codice.estilo

import com.saerling.codice.datos.Entidad
import com.saerling.codice.util.Texto

/** Cómo se reparte la historia: quién habla, quién sale en cada escena, quién mira y quiénes coinciden. */
object Reparto {
    class EscenaTexto(val id: String, val codigo: String, val texto: String, val povId: String, val dialogos: Map<String, String>)
    data class Fila(val id: String, val dichas: Int, val veces: Int, val mirando: Int, val escenas: Set<Int>)
    data class Resultado(val filas: List<Fila>, val sinHablante: Int, val narradas: Int, val juntos: List<Triple<String, String, Int>>, val total: Int) {
        val dichas: Int get() = filas.sumOf { it.dichas } + sinHablante
    }

    fun calcular(escenas: List<EscenaTexto>, personajes: List<Entidad>): Resultado {
        val dichas = HashMap<String, Int>(); val veces = HashMap<String, Int>(); val mirando = HashMap<String, Int>()
        val donde = HashMap<String, MutableSet<Int>>()
        var sin = 0; var total = 0
        escenas.forEachIndexed { i, e ->
            val palabras = Texto.contarPalabras(e.texto)
            total += palabras
            if (e.povId.isNotEmpty()) mirando.merge(e.povId, palabras, Int::plus)
            val salen = Menciones.en(e.texto, personajes).map { it.id }.toMutableSet()
            if (e.povId.isNotEmpty() && palabras > 0) salen.add(e.povId)
            for (l in Dialogos.analizar(e.texto, personajes, e.dialogos)) {
                val n = Texto.contarPalabras(l.dicho)
                val h = l.hablanteId
                if (h == null) sin += n else { dichas.merge(h, n, Int::plus); veces.merge(h, 1, Int::plus); salen.add(h) }
            }
            salen.forEach { donde.getOrPut(it) { sortedSetOf() }.add(i) }
        }
        val filas = personajes.map { p -> Fila(p.id, dichas[p.id] ?: 0, veces[p.id] ?: 0, mirando[p.id] ?: 0, donde[p.id].orEmpty()) }.filter { it.dichas + it.mirando > 0 || it.escenas.isNotEmpty() }
            .sortedWith(compareByDescending<Fila> { it.escenas.size }.thenByDescending { it.dichas })
        val juntos = ArrayList<Triple<String, String, Int>>()
        for (i in filas.indices) for (j in i + 1 until filas.size) juntos.add(Triple(filas[i].id, filas[j].id, filas[i].escenas.count { it in filas[j].escenas }))
        val habladas = filas.sumOf { it.dichas } + sin
        return Resultado(filas, sin, (total - habladas).coerceAtLeast(0), juntos.sortedByDescending { it.third }, total)
    }
}
