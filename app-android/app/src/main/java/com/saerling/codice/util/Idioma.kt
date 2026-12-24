package com.saerling.codice.util

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Traducción de la interfaz. La app se escribe en español; assets/i18n/<idioma>.tsv tiene
 * líneas «texto en español<TAB>traducción». {} marca una parte variable (números, nombres):
 * «{} palabras<TAB>{} words». Lo que no está en la tabla (tus textos, nombres) queda igual.
 */
object Idioma {
    @Volatile var codigo: String = "es"
        private set
    private var exactas: Map<String, String> = emptyMap()
    private var patrones: List<Pair<Regex, String>> = emptyList()
    private val cache = ConcurrentHashMap<String, String>()

    /** Líneas extra según el equipo: la versión de PC cambia «teléfono» y parecidos. En Android no hay. */
    @Volatile var extra: (String) -> List<String> = { emptyList() }

    val disponibles = listOf("es" to "Español", "en" to "English", "pt" to "Português")

    fun cargar(ctx: Context, idioma: String) {
        codigo = idioma
        cache.clear()
        val extras = extra(idioma)
        if (idioma == "es" && extras.isEmpty()) { exactas = emptyMap(); patrones = emptyList(); return }
        val lineas = if (idioma == "es") emptyList() else runCatching { ctx.assets.open("i18n/$idioma.tsv").bufferedReader().readLines() }.getOrDefault(emptyList())
        cargarLineas(lineas + extras)
    }

    fun cargarLineas(lineas: List<String>) {
        val ex = HashMap<String, String>()
        val pat = ArrayList<Pair<Regex, String>>()
        for (l in lineas) {
            if (l.isBlank() || l.startsWith("#")) continue
            val i = l.indexOf('\t')
            if (i <= 0) continue
            val es = l.substring(0, i).replace("\\n", "\n")
            val tr = l.substring(i + 1).replace("\\n", "\n")
            if ("{}" in es) {
                val partes = es.split("{}").map { Regex.escape(it) }
                pat.add(Regex("^" + partes.joinToString("(.+?)") + "$", RegexOption.DOT_MATCHES_ALL) to tr)
            } else ex[es] = tr
        }
        exactas = ex
        patrones = pat.sortedByDescending { it.first.pattern.length }
        cache.clear()
    }

    fun t(s: String): String {
        if (exactas.isEmpty() && patrones.isEmpty()) return s
        if (s.isBlank() || s.length > 400) return s
        return cache.getOrPut(s) {
            exactas[s] ?: run {
                for ((re, tr) in patrones) {
                    val m = re.matchEntire(s) ?: continue
                    var r = tr
                    // Las partes variables también se traducen si están en la tabla (p. ej. «Personajes»).
                    m.groupValues.drop(1).forEach { g -> r = r.replaceFirst("{}", exactas[g] ?: g) }
                    return@run r
                }
                s
            }
        }.also { if (cache.size > 6000) cache.clear() }
    }
}
