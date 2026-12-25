package com.saerling.codice.util

import java.io.InputStream

/**
 * Sinónimos en español, sin conexión. Si tocas una forma («caminaba», «tristes»), busca su palabra base y devuelve los
 * sinónimos en la misma forma cuando esa forma existe; si no, los deja como en el diccionario.
 */
class Sinonimos(entrada: InputStream, private val existe: (String) -> Boolean) {
    private val sentidos: Map<String, String> = HashMap<String, String>(40_000).also { m ->
        entrada.bufferedReader(Charsets.UTF_8).useLines { ls -> ls.forEach { l -> val i = l.indexOf('\t'); if (i > 0) m[l.substring(0, i)] = l.substring(i + 1) } }
    }

    private fun leer(w: String): List<List<String>> = sentidos[w]?.split(';')?.map { it.split(',') }.orEmpty()

    /** Un grupo por sentido, del más parecido al menos. Vacío si no hay. */
    fun de(palabra: String, cuantos: Int = 48): List<List<String>> {
        val w = palabra.lowercase()
        val vistos = hashSetOf(w)
        val grupos = ArrayList<List<String>>()
        fun sumar(lista: List<List<String>>, forma: (String) -> String?) {
            for (g in lista) g.mapNotNull(forma).filter { vistos.add(it) }.take(12).takeIf { it.isNotEmpty() }?.let { grupos.add(it) }
        }
        sumar(leer(w)) { it }
        val verbos = verbales(w).take(3)
        // «camina» es un verbo, no el femenino de «camino»: solo se mira como nombre si no es forma de ningún verbo.
        val esVerbo = verbos.isNotEmpty() || w.endsWith("a") && existe(w + "n") || w.endsWith("o") && existe(w.dropLast(1) + "amos")
        if (grupos.isEmpty() && !esVerbo) for ((base, forma) in nominales(w)) { sumar(leer(base), forma); if (grupos.isNotEmpty()) break }
        val deVerbo = verbos.associateWith { (base, _) -> leer(base).filter { g -> g.count(::esInfinitivo) * 2 > g.size }.map { g -> g.filter(::esInfinitivo) } }
        for ((v, lista) in deVerbo) sumar(lista, v.second)
        // Si ninguno se pudo conjugar igual, al menos los infinitivos.
        if (grupos.isEmpty()) for (lista in deVerbo.values) sumar(lista) { it }
        var n = 0
        return grupos.mapNotNull { g -> g.take((cuantos - n).coerceAtLeast(0)).also { n += it.size }.takeIf { it.isNotEmpty() } }.map { g -> g.map { comoEl(palabra, it) } }
    }

    private fun esInfinitivo(s: String) = ' ' !in s && (INFINITIVOS.any { s.endsWith(it) } || s.endsWith("rse") || s.endsWith("ír"))

    private fun comoEl(modelo: String, s: String) = when {
        modelo.length > 1 && modelo.all { it.isUpperCase() } -> s.uppercase()
        modelo.first().isUpperCase() -> s.replaceFirstChar { it.uppercaseChar() }
        else -> s
    }

    private fun siExiste(forma: String, si: String) = if (existe(forma)) forma else si

    private fun plural(s: String) = when {
        ' ' in s || s.endsWith("s") -> s
        s.endsWith("z") -> s.dropLast(1) + "ces"
        s.last() in "aeiouáéó" -> s + "s"
        else -> sinTildeFinal(s) + "es"
    }
    /** «canción» → «canciones»: al crecer pierde la tilde de la última sílaba. */
    private fun sinTildeFinal(s: String) = if (s.length > 2 && s[s.length - 2] in TILDES) s.dropLast(2) + LISAS[TILDES.indexOf(s[s.length - 2])] + s.last() else s
    private fun femenino(s: String) = if (s.endsWith("o")) s.dropLast(1) + "a" else if (s.endsWith("or")) s + "a" else s

    /** Palabras de las que [w] puede ser plural o femenino, con cómo poner los sinónimos igual. */
    private fun nominales(w: String): List<Pair<String, (String) -> String?>> = buildList {
        val aPlural = { s: String -> siExiste(plural(s), s) }
        val aFem = { s: String -> siExiste(femenino(s), s) }
        if (w.endsWith("a")) add(w.dropLast(1) + "o" to aFem)
        if (w.endsWith("ces")) add(w.dropLast(3) + "z" to aPlural)
        if (w.endsWith("s")) add(w.dropLast(1) to aPlural)
        if (w.endsWith("es")) {
            val b = w.dropLast(2)
            add(b to aPlural)
            if (b.length > 2 && b[b.length - 2] in LISAS) add(b.dropLast(2) + TILDES[LISAS.indexOf(b[b.length - 2])] + b.last() to aPlural)
        }
        if (w.endsWith("as")) add(w.dropLast(2) + "o" to { s: String -> aFem(s).let { f -> siExiste(plural(f), f) } })
    }

    /** Verbos de los que [w] puede ser una forma, con cómo conjugar igual los sinónimos (null si no se sabe). */
    private fun verbales(w: String): List<Pair<String, (String) -> String?>> {
        val res = LinkedHashMap<String, (String) -> String?>()
        IRREGULARES[w]?.let { b -> if (b in sentidos) { val k = formaDe(w); res[b] = { s -> conjugar(s, k) } } }
        for ((k, fila) in FORMAS.withIndex()) for (c in 0..2) {
            val fin = fila[c]
            if (w.length < fin.length + 2 || !w.endsWith(fin)) continue
            val inf = w.dropLast(fin.length) + INFINITIVOS[c]
            if (inf !in sentidos || inf in res) continue
            res[inf] = { s -> conjugar(s, k) }
        }
        return res.map { it.key to it.value }
    }

    private fun conjugar(s: String, k: Int): String? {
        val c = INFINITIVOS.indexOfFirst { s.endsWith(it) }
        if (c < 0 || s in SIN_REGLA) return null
        val raiz = s.dropLast(2)
        val f = FORMAS[k][c]
        // «tocar» → «toqué», «llegar» → «llegué», «alcanzar» → «alcancé»; «coger» → «cojo».
        val r = when {
            c == 0 && f[0] in "eé" && raiz.endsWith("c") -> raiz.dropLast(1) + "qu"
            c == 0 && f[0] in "eé" && raiz.endsWith("g") -> raiz + "u"
            c == 0 && f[0] in "eé" && raiz.endsWith("z") -> raiz.dropLast(1) + "c"
            c > 0 && f[0] in "oa" && raiz.endsWith("g") && !raiz.endsWith("gu") -> raiz.dropLast(1) + "j"
            else -> raiz
        }
        return (r + f).takeIf(existe)
    }

    private companion object {
        const val TILDES = "áéíóú"
        const val LISAS = "aeiou"
        val INFINITIVOS = listOf("ar", "er", "ir")
        /** Las terminaciones regulares, de la más larga a la más corta: -ar, -er, -ir. */
        val FORMAS = """
            ábamos íamos íamos|asteis isteis isteis|aríamos eríamos iríamos|áramos iéramos iéramos|aremos eremos iremos
            aban ían ían|abas ías ías|aron ieron ieron|aste iste iste|arían erían irían|arías erías irías|ando iendo iendo|aran ieran ieran|aras ieras ieras|asen iesen iesen
            aría ería iría|arán erán irán|arás erás irás|amos emos imos|amos imos imos|emos amos amos|ados idos idos|adas idas idas|aba ía ía|ara iera iera|ase iese iese
            aré eré iré|ará erá irá|ado ido ido|ada ida ida|áis éis ís|ad ed id|as es es|an en en|es as as|en an an
            ó ió ió|é í í|o o o|a e e|e a a
        """.trim().split('|', '\n').map { it.trim().split(' ') }.sortedByDescending { it[0].length }
        fun indice(ar: String) = FORMAS.indexOfFirst { it[0] == ar }
        private val PASADO3 = "dijo hizo puso vio dio vino tuvo quiso pudo supo trajo rio anduvo".split(' ')
        private val PASADO1 = "dije hice puse vine tuve quise pude supe traje".split(' ')
        private val PARTICIPIOS = "dicho hecho puesto visto vuelto muerto roto abierto cubierto".split(' ')
        /** Qué forma es una irregular, para conjugar igual los demás. */
        fun formaDe(w: String): Int = indice(when {
            w.endsWith("eron") -> "aron"
            w.endsWith("endo") -> "ando"
            w in PARTICIPIOS -> "ado"
            w.endsWith("aría") || w.endsWith("iría") -> "aría"
            w.endsWith("aba") || w == "veía" -> "aba"
            w.endsWith("aban") || w == "veían" -> "aban"
            w.endsWith("ó") || w in PASADO3 -> "ó"
            w in PASADO1 -> "é"
            w == "diga" || w == "haga" || w == "ponga" -> "e"
            w.endsWith("o") || w == "sé" -> "o"
            w.endsWith("n") -> "an"
            else -> "a"
        })
        /** Verbos cuya conjugación no sigue la regla: mejor no ofrecerlos que ofrecerlos mal. */
        val SIN_REGLA = "estar dar ser ir haber ver prever hacer deshacer poner decir tener venir salir poder querer saber traer caer oír andar caber valer conducir".split(' ').toSet()
        /** Las formas irregulares que más salen en una novela. */
        val IRREGULARES = """
            decir:dijo,dije,dijeron,digo,diga,dicho,dice,dicen,diciendo,diría|hacer:hizo,hice,hicieron,hago,haga,hecho,haría|poner:puso,puse,pusieron,pongo,ponga,puesto
            ver:vio,vieron,visto,veía,veían|dar:dio,dieron,daba,daban|venir:vino,vine,vinieron,viene,vienen,vengo|tener:tuvo,tuve,tuvieron,tiene,tienen,tengo
            querer:quiso,quise,quisieron,quiere,quieren,quiero|poder:pudo,pude,pudieron,puede,pueden,puedo|saber:supo,supe,supieron,sé|traer:trajo,traje,trajeron,traigo
            pensar:piensa,piensan,pienso|sentir:siente,sienten,siento,sintió,sintieron|pedir:pide,piden,pido,pidió,pidieron|seguir:sigue,siguen,siguió,siguieron
            contar:cuenta,cuentan,cuento|mostrar:muestra,muestran|volver:vuelve,vuelven,vuelto|morir:muere,mueren,murió,murieron,muerto|dormir:duerme,durmió,durmieron
            caer:cayó,cayeron,caigo|leer:leyó,leyeron|oír:oyó,oyeron,oye,oyen|creer:creyó,creyeron|huir:huyó,huyeron,huye|romper:roto|abrir:abierto|cubrir:cubierto
            sonreír:sonrió,sonrieron,sonríe,sonríen|reír:rió,rio,rieron,ríe,ríen|cerrar:cierra,cierran|empezar:empieza,empiezan|encender:enciende,encienden|perder:pierde,pierden
            encontrar:encuentra,encuentran|recordar:recuerda,recuerdan|despertar:despierta,despiertan|temblar:tiembla,tiemblan|andar:anduvo,anduvieron
        """.trim().split('|', '\n').flatMap { l -> val (b, f) = l.trim().split(':'); f.split(',').map { it to b } }.toMap()
    }
}
