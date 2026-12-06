package com.saerling.codice.util

import com.saerling.codice.datos.Cancion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Título, artista y portada de una canción a partir de su enlace de Spotify, YouTube o Apple Music.
 * Usa los servicios públicos oEmbed (y las etiquetas og: de la página para Apple Music). Solo se
 * conecta al añadir la canción; sin conexión se guarda solo el enlace.
 */
object Musica {
    fun plataforma(url: String): String = when {
        "spotify" in url -> "Spotify"
        "youtu" in url -> "YouTube"
        "apple.com" in url -> "Apple Music"
        "soundcloud" in url -> "SoundCloud"
        else -> "Enlace"
    }

    suspend fun datos(url: String): Cancion = withContext(Dispatchers.IO) {
        val limpio = url.trim()
        runCatching {
            val oembed = when {
                "spotify" in limpio -> "https://open.spotify.com/oembed?url=" + URLEncoder.encode(limpio, "UTF-8")
                "youtu" in limpio -> "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(limpio, "UTF-8")
                "soundcloud" in limpio -> "https://soundcloud.com/oembed?format=json&url=" + URLEncoder.encode(limpio, "UTF-8")
                else -> null
            }
            if (oembed != null) {
                val m = Json.objeto(leer(oembed)) ?: return@runCatching Cancion(limpio)
                Cancion(limpio, m.texto("title"), m.texto("author_name"), m.texto("thumbnail_url"))
            } else {
                val html = leer(limpio)
                fun og(p: String) = Regex("<meta[^>]+property=\"og:$p\"[^>]+content=\"([^\"]+)\"").find(html)?.groupValues?.get(1)?.replace("&amp;", "&").orEmpty()
                Cancion(limpio, og("title"), og("description").substringBefore(" · ").take(80), og("image"))
            }
        }.getOrElse { Cancion(limpio) }
    }

    private fun leer(url: String): String = (URL(url).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 8000
        setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Codice")
        inputStream.bufferedReader().use { it.readText() }
    }
}
