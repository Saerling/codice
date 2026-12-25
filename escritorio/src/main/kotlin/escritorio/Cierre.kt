package com.saerling.codice.escritorio

import kotlin.concurrent.thread

/**
 * Cerrar es cerrar. A veces la ventana desaparece y el proceso se queda colgado detrás (AWT, la tarjeta gráfica o el
 * motor de la Musa): seguiría gastando memoria y el próximo Códice no podría abrir. Cada paso del cierre tiene un plazo;
 * si se pasa, se guarda lo que falte, se deja escrito dónde se quedó y se termina a la fuerza.
 */
object Cierre {
    @Volatile private var limite = 0L
    @Volatile private var paso = ""
    @Volatile private var guardar: (() -> Unit)? = null
    private var vigilante: Thread? = null

    /** Empieza (o cambia) el paso. [guardar] es lo que aún no está en el disco; nulo cuando ya está todo. */
    @Synchronized
    fun paso(nombre: String, segundos: Int, guardar: (() -> Unit)? = null) {
        paso = nombre
        this.guardar = guardar
        limite = System.nanoTime() + segundos * 1_000_000_000L
        if (vigilante == null) vigilante = thread(isDaemon = true, name = "cierre") {
            while (System.nanoTime() - limite < 0) Thread.sleep(200)
            System.err.println("Códice no terminó de cerrarse: $paso")
            Thread.getAllStackTraces().forEach { (t, pila) -> System.err.println("«${t.name}» ${t.state}\n" + pila.take(25).joinToString("\n") { "    $it" }) }
            System.err.flush()
            this.guardar?.let { g -> thread(isDaemon = true) { runCatching(g) }.join(60_000) }
            Runtime.getRuntime().halt(0)
        }
    }
}
