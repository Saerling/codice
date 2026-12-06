package com.saerling.codice.util

import android.content.Context
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class Error(val inicio: Int, val fin: Int, val palabra: String, val sugerencias: List<String>)

/**
 * Corrector ortográfico en español con el servicio del sistema (el del teclado), sin conexión.
 * Ignora los nombres de tu mundo y tu diccionario personal, así tus personajes no salen como errores.
 */
class Corrector(ctx: Context) {
    private val tsm = ctx.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
    private var sesion: SpellCheckerSession? = null
    private var pendiente: ((Array<out SentenceSuggestionsInfo>?) -> Unit)? = null
    private val cache = HashMap<String, List<Error>>()

    val disponible: Boolean get() = abrir() != null

    private fun abrir(): SpellCheckerSession? {
        sesion?.let { return it }
        sesion = runCatching {
            tsm?.newSpellCheckerSession(null, Locale.forLanguageTag("es"), object : SpellCheckerSession.SpellCheckerSessionListener {
                override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {}
                override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) { pendiente?.invoke(results); pendiente = null }
            }, false)
        }.getOrNull()
        return sesion
    }

    private suspend fun revisarParrafo(texto: String): List<Error> {
        cache[texto]?.let { return it }
        val s = abrir() ?: return emptyList()
        val r = withTimeoutOrNull(4000) {
            suspendCancellableCoroutine<Array<out SentenceSuggestionsInfo>?> { c ->
                pendiente = { res -> if (c.isActive) c.resume(res) }
                s.getSentenceSuggestions(arrayOf(TextInfo(texto)), 4)
            }
        } ?: return emptyList()
        val errores = ArrayList<Error>()
        for (info in r) {
            for (i in 0 until info.suggestionsCount) {
                val sug = info.getSuggestionsInfoAt(i)
                val attrs = sug.suggestionsAttributes
                val typo = (attrs and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0 || ((attrs and SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY) == 0 && sug.suggestionsCount > 0)
                if (!typo) continue
                val ini = info.getOffsetAt(i)
                val fin = ini + info.getLengthAt(i)
                if (ini < 0 || fin > texto.length) continue
                errores.add(Error(ini, fin, texto.substring(ini, fin), (0 until sug.suggestionsCount).map { sug.getSuggestionAt(it) }))
            }
        }
        if (cache.size > 800) cache.clear()
        cache[texto] = errores
        return errores
    }

    /** Errores de todo el texto, con posiciones absolutas. */
    suspend fun revisar(texto: String, ignorar: Set<String>): List<Error> {
        val res = ArrayList<Error>()
        var pos = 0
        for (linea in texto.split('\n')) {
            if (linea.isNotBlank() && !linea.trimStart().startsWith("![")) {
                // Sin marcas de formato para no confundir al corrector (misma longitud).
                val limpia = linea.replace('*', ' ')
                revisarParrafo(limpia).forEach { e ->
                    val n = Texto.normalizar(e.palabra)
                    if (n !in ignorar) res.add(e.copy(inicio = e.inicio + pos, fin = e.fin + pos))
                }
            }
            pos += linea.length + 1
        }
        return res
    }

    fun cerrar() { sesion?.close(); sesion = null }
}
