package com.saerling.codice.estilo

import com.saerling.codice.datos.Relacion

/** Dónde va cada quien en el árbol familiar y qué líneas los unen. Las unidades son anchos de tarjeta. */
object Genealogia {
    data class Union(val a: String, val b: String, val tipo: String)
    /** [nivel]: a qué altura va su línea, para que dos familias vecinas no se confundan. */
    data class Descendencia(val hijo: String, val padres: List<String>, val adoptivo: Boolean, val nivel: Int = 0)
    data class Arbol(val lugar: Map<String, Pair<Float, Int>>, val uniones: List<Union>, val descendencias: List<Descendencia>, val hermanos: List<Pair<String, String>>) {
        val ancho: Float get() = (lugar.values.maxOfOrNull { it.first } ?: 0f) + 1f
        val alto: Int get() = (lugar.values.maxOfOrNull { it.second } ?: -1) + 1
    }

    private const val SEPARADOS = 0.22f

    fun armar(relaciones: List<Relacion>, existe: (String) -> Boolean): Arbol {
        val sangre = LinkedHashMap<String, LinkedHashSet<String>>()
        val adopcion = LinkedHashMap<String, LinkedHashSet<String>>()
        val uniones = LinkedHashMap<Set<String>, Union>()
        val hermanos = LinkedHashSet<Pair<String, String>>()
        for (r in relaciones) {
            if (r.a == r.b || !existe(r.a) || !existe(r.b)) continue
            when (r.tipo) {
                "Padre o madre de" -> sangre.getOrPut(r.b) { LinkedHashSet() }.add(r.a)
                "Hijo o hija de" -> sangre.getOrPut(r.a) { LinkedHashSet() }.add(r.b)
                "Adoptó a" -> adopcion.getOrPut(r.b) { LinkedHashSet() }.add(r.a)
                "Pareja", "Prometidos", "Expareja" -> uniones.putIfAbsent(setOf(r.a, r.b), Union(r.a, r.b, r.tipo))
                "Hermanos" -> hermanos.add(r.a to r.b)
            }
        }
        val padres = (sangre.keys + adopcion.keys).associateWith { sangre[it].orEmpty() + adopcion[it].orEmpty() }
        val todos = LinkedHashSet<String>().apply {
            padres.forEach { (h, ps) -> addAll(ps); add(h) }
            uniones.values.forEach { add(it.a); add(it.b) }
            hermanos.forEach { add(it.first); add(it.second) }
        }
        if (todos.isEmpty()) return Arbol(emptyMap(), emptyList(), emptyList(), emptyList())

        // Generación: una más que la de sus padres; parejas y hermanos, en la misma. Con tope, por si hay un círculo.
        val gen = HashMap<String, Int>().apply { todos.forEach { put(it, 0) } }
        repeat(todos.size + 1) { vuelta ->
            var cambio = false
            fun subir(id: String, g: Int) { if (g > gen.getValue(id) && g < todos.size) { gen[id] = g; cambio = true } }
            padres.forEach { (h, ps) -> ps.forEach { subir(h, gen.getValue(it) + 1) } }
            uniones.values.forEach { val g = maxOf(gen.getValue(it.a), gen.getValue(it.b)); subir(it.a, g); subir(it.b, g) }
            hermanos.forEach { (a, b) -> val g = maxOf(gen.getValue(a), gen.getValue(b)); subir(a, g); subir(b, g) }
            if (!cambio || vuelta > todos.size) return@repeat
        }
        // Sin huecos: si un círculo dejó filas vacías, se juntan.
        val orden = gen.values.distinct().sorted().withIndex().associate { it.value to it.index }
        gen.keys.toList().forEach { gen[it] = orden.getValue(gen.getValue(it)) }

        // En cada fila, quienes son pareja van pegados: cada grupo se mueve entero.
        val filas = todos.groupBy { gen.getValue(it) }.toSortedMap().values.map { fila ->
            val libres = LinkedHashSet(fila)
            val grupos = ArrayList<List<String>>()
            while (libres.isNotEmpty()) {
                val grupo = ArrayList<String>()
                var actual: String? = libres.first { x -> uniones.values.count { x == it.a || x == it.b } <= 1 || libres.none { y -> uniones.values.count { u -> y == u.a || y == u.b } <= 1 } }
                while (actual != null) {
                    grupo.add(actual); libres.remove(actual)
                    val x = actual
                    actual = uniones.values.firstNotNullOfOrNull { u -> (if (u.a == x) u.b else if (u.b == x) u.a else null)?.takeIf { it in libres } }
                }
                grupos.add(grupo)
            }
            grupos.toMutableList()
        }
        val hijos = HashMap<String, MutableList<String>>()
        padres.forEach { (h, ps) -> ps.forEach { hijos.getOrPut(it) { ArrayList() }.add(h) } }
        val x = HashMap<String, Float>()

        fun colocar(fila: MutableList<List<String>>, cerca: (String) -> List<Float>) {
            val quiere = fila.associateWith { g -> g.flatMapIndexed { i, id -> cerca(id).map { it - i } }.let { if (it.isEmpty()) g.mapNotNull { id -> x[id] }.firstOrNull() else it.average().toFloat() } }
            // Los que no tienen de quién colgar se quedan donde estaban en el orden.
            var ultimo = 0f
            val clave = fila.associateWith { g -> (quiere[g] ?: ultimo).also { ultimo = it } }
            fila.sortBy { clave.getValue(it) }
            var libre = Float.NEGATIVE_INFINITY
            var desvio = 0f; var n = 0
            for (g in fila) {
                val q = quiere[g] ?: if (libre.isInfinite()) 0f else libre
                val ini = maxOf(q, libre)
                g.forEachIndexed { i, id -> x[id] = ini + i }
                if (quiere[g] != null) { desvio += ini - q; n++ }
                libre = ini + g.size + SEPARADOS
            }
            if (n > 0) fila.flatten().forEach { x[it] = x.getValue(it) - desvio / n }
        }
        filas.forEach { f -> colocar(f) { id -> padres[id].orEmpty().mapNotNull { x[it] } } }
        repeat(3) {
            for (i in filas.indices.reversed()) colocar(filas[i]) { id -> hijos[id].orEmpty().mapNotNull { x[it] } }
            for (f in filas) colocar(f) { id -> padres[id].orEmpty().mapNotNull { x[it] } }
        }
        val izquierda = x.values.min()
        val descendencias = padres.flatMap { (h, _) ->
            listOfNotNull(
                sangre[h]?.takeIf { it.isNotEmpty() }?.let { Descendencia(h, it.toList(), false) },
                adopcion[h]?.filter { it !in sangre[h].orEmpty() }?.takeIf { it.isNotEmpty() }?.let { Descendencia(h, it, true) },
            )
        }
        // Los hermanos que ya cuelgan de los mismos padres no necesitan otra línea.
        val sueltos = hermanos.filter { (a, b) -> padres[a].orEmpty().none { it in padres[b].orEmpty() } }
        return Arbol(todos.associateWith { (x.getValue(it) - izquierda) to gen.getValue(it) }, uniones.values.toList(), nivelar(descendencias) { x.getValue(it) to gen.getValue(it) }, sueltos)
    }

    /** Las líneas de cada familia ocupan un tramo; si dos tramos de la misma fila se cruzan, van a distinta altura. */
    private fun nivelar(todas: List<Descendencia>, lugar: (String) -> Pair<Float, Int>): List<Descendencia> {
        val puestos = HashMap<Int, MutableList<Triple<Float, Float, Int>>>()
        return todas.groupBy { it.padres.toSet() to it.adoptivo }.values.sortedBy { f -> f.first().padres.minOf { lugar(it).first } }.flatMap { f ->
            val xs = (f.first().padres + f.map { it.hijo }).map { lugar(it).first }
            val a = xs.min(); val b = xs.max()
            val fila = puestos.getOrPut(f.first().padres.maxOf { lugar(it).second }) { ArrayList() }
            val usados = fila.filter { it.first <= b + 0.1f && it.second >= a - 0.1f }.map { it.third }.toSet()
            val n = generateSequence(0) { it + 1 }.first { it !in usados }
            fila.add(Triple(a, b, n))
            f.map { it.copy(nivel = n) }
        }
    }
}
