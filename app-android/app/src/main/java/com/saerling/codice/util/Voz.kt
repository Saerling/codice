package com.saerling.codice.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Lee frases con la voz que ya trae el teléfono (la de «Texto a voz» de Android). Nada de lo que lee pasa por Códice a
 * internet. [alEmpezar] recibe qué frase suena; todo se avisa en el hilo principal.
 */
class Voz(private val ctx: Context, private val alEmpezar: (Int) -> Unit, private val alTerminar: () -> Unit, private val alFallar: (String) -> Unit, private val alPausar: () -> Unit = {}) {
    private val principal = Handler(Looper.getMainLooper())
    private var motor: TextToSpeech? = null
    private var listo = false
    private var alEstarListo: (() -> Unit)? = null
    /** Cada vez que se manda a leer empieza una tanda nueva: lo que avise la anterior ya no cuenta. */
    private var tanda = 0

    private val sonido = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    /** Mientras lee, la música baja o se detiene; si entra una llamada, la voz se calla. */
    private val permisoSonido = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setOnAudioFocusChangeListener({ c -> if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { parar(); alPausar() } }, principal)
        .build()

    private fun preparar(luego: () -> Unit) {
        if (listo) { luego(); return }
        alEstarListo = luego
        if (motor != null) return
        motor = TextToSpeech(ctx.applicationContext) { estado -> principal.post { alIniciar(estado) } }
    }

    private fun alIniciar(estado: Int) {
        val m = motor ?: return
        if (estado != TextToSpeech.SUCCESS) { cerrar(); alFallar("El teléfono no tiene una voz para leer. Se instala en Ajustes › Accesibilidad › Texto a voz."); return }
        val pais = Locale.getDefault().let { if (it.language == "es") it else Locale("es", "MX") }
        val idioma = listOf(pais, Locale("es", "US"), Locale("es", "ES"), Locale("es")).firstOrNull { runCatching { m.isLanguageAvailable(it) }.getOrDefault(-2) >= TextToSpeech.LANG_AVAILABLE }
        if (idioma == null) { cerrar(); alFallar("Falta la voz en español. Se descarga en Ajustes › Accesibilidad › Texto a voz."); return }
        m.language = idioma
        m.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            private fun mio(id: String?, hacer: (Int, Boolean) -> Unit) {
                val (t, i, ultima) = id?.split('/')?.takeIf { it.size == 3 } ?: return
                principal.post { if (t.toInt() == tanda) hacer(i.toInt(), ultima == "1") }
            }
            override fun onStart(id: String?) = mio(id) { i, _ -> alEmpezar(i) }
            override fun onDone(id: String?) = mio(id) { _, ultima -> if (ultima) { runCatching { sonido?.abandonAudioFocusRequest(permisoSonido) }; alTerminar() } }
            @Deprecated("Lo pide la clase") override fun onError(id: String?) = mio(id) { _, _ -> parar(); alFallar("La voz del teléfono se detuvo.") }
        })
        listo = true
        alEstarListo?.invoke(); alEstarListo = null
    }

    fun leer(frases: List<String>, desde: Int, velocidad: Float) = preparar {
        val m = motor ?: return@preparar
        m.stop()
        tanda++
        runCatching { sonido?.requestAudioFocus(permisoSonido) }
        m.setSpeechRate(velocidad)
        for (i in desde until frases.size) {
            // Se manda la frase entera; el tope del motor son unas 4000 letras.
            val r = m.speak(frases[i].take(3900), if (i == desde) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$tanda/$i/${if (i == frases.lastIndex) 1 else 0}")
            if (r != TextToSpeech.SUCCESS) { parar(); alFallar("La voz del teléfono no respondió."); return@preparar }
        }
    }

    fun parar() { tanda++; alEstarListo = null; runCatching { motor?.stop(); sonido?.abandonAudioFocusRequest(permisoSonido) } }

    fun cerrar() { parar(); runCatching { motor?.shutdown() }; motor = null; listo = false }
}
