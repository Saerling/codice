package com.saerling.codice.util

import android.content.Context
import com.saerling.codice.escritorio.Sistema
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** En el PC lee con la voz del sistema: speech-dispatcher (spd-say) o espeak-ng, los que traen Fedora y casi todos. */
class Voz(@Suppress("UNUSED_PARAMETER") ctx: Context, private val alEmpezar: (Int) -> Unit, private val alTerminar: () -> Unit, private val alFallar: (String) -> Unit, @Suppress("UNUSED_PARAMETER") alPausar: () -> Unit = {}) {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tarea: Job? = null
    @Volatile private var proceso: Process? = null

    /** La frase va por la entrada, no como argumento: así ninguna empieza con «-» y se toma por una opción. */
    private fun orden(velocidad: Float): List<String>? = when {
        Sistema.existe("espeak-ng") -> listOf("espeak-ng", "-v", "es", "-s", "${(160 * velocidad).toInt()}", "--stdin")
        Sistema.existe("espeak") -> listOf("espeak", "-v", "es", "-s", "${(160 * velocidad).toInt()}", "--stdin")
        Sistema.existe("spd-say") -> listOf("spd-say", "-w", "-l", "es", "-r", "${((velocidad - 1) * 80).toInt().coerceIn(-100, 100)}", "-e")
        else -> null
    }

    fun leer(frases: List<String>, desde: Int, velocidad: Float) {
        parar()
        val orden = orden(velocidad)
        if (orden == null) { alFallar("Este PC no tiene una voz para leer. Instala espeak-ng."); return }
        tarea = alcance.launch {
            for (i in desde until frases.size) {
                alEmpezar(i)
                val bien = withContext(Dispatchers.IO) {
                    runCatching {
                        val p = ProcessBuilder(orden).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                        proceso = p
                        try {
                            p.outputStream.use { it.write((frases[i] + "\n").toByteArray()) }
                            runInterruptible { p.waitFor() } == 0
                        } finally { p.destroy() }
                    }.getOrDefault(false)
                }
                if (!isActive) return@launch
                if (!bien) { alFallar("La voz del sistema se detuvo."); return@launch }
            }
            alTerminar()
        }
    }

    fun parar() { tarea?.cancel(); tarea = null; proceso?.destroy(); proceso = null }

    fun cerrar() = parar()
}
