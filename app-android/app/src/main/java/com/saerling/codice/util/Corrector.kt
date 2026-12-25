package com.saerling.codice.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Error(val inicio: Int, val fin: Int, val palabra: String, val sugerencias: List<String>)

/**
 * Corrector ortográfico en español con el diccionario que trae la app, sin conexión y sin depender del teclado.
 * Ignora los nombres de tu mundo y tu diccionario personal, así tus personajes no salen como errores.
 */
class Corrector(contexto: Context) {
    private val ctx = contexto.applicationContext
    private fun diccionario(): Ortografia? = dic ?: synchronized(vistas) {
        dic ?: runCatching { Ortografia(ctx.assets.open("es.dic")) }.getOrNull().also { dic = it }
    }

    val disponible: Boolean get() = diccionario() != null

    /** Errores de todo el texto, con posiciones absolutas. Las sugerencias se piden aparte, solo para la que se toca. */
    suspend fun revisar(texto: String, ignorar: Set<String>): List<Error> = withContext(Dispatchers.Default) {
        val d = diccionario() ?: return@withContext emptyList()
        if (vistas.size > 60_000) vistas.clear()
        Ortografia.revisar(texto, d, ignorar, vistas).map { r -> Error(r.first, r.last + 1, texto.substring(r.first, r.last + 1), emptyList()) }
    }

    suspend fun sugerencias(e: Error): List<String> = withContext(Dispatchers.Default) { sugeridas.getOrPut(e.palabra) { diccionario()?.sugerir(e.palabra).orEmpty() } }

    /** Sinónimos de una palabra, un grupo por sentido. */
    suspend fun sinonimos(palabra: String): List<List<String>> = withContext(Dispatchers.Default) {
        val s = sin ?: synchronized(sugeridas) { sin ?: runCatching { Sinonimos(ctx.assets.open("sinonimos.txt")) { w -> diccionario()?.conoce(w) ?: true } }.getOrNull().also { sin = it } }
        s?.de(palabra).orEmpty()
    }

    fun cerrar() = Unit

    private companion object {
        // Uno para toda la app: cargarlo cuesta unas centésimas y ocupa menos de 1 MB.
        @Volatile var dic: Ortografia? = null
        @Volatile var sin: Sinonimos? = null
        val vistas = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        val sugeridas = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    }
}
