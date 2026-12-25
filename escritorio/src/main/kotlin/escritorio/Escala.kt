package com.saerling.codice.escritorio

import java.awt.GraphicsEnvironment
import java.awt.Point
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT

/**
 * La escala del sistema. Con una pantalla al 125 %, GNOME pide a las apps X11 que se dibujen al doble y lo avisa en
 * Xft.dpi, pero Java no lo mira y todo sale a la mitad de tamaño. Va antes de tocar nada de AWT: luego ya no cambia.
 */
object Escala {
    fun aplicar() {
        if (System.getProperty("sun.java2d.uiScale") != null || System.getenv("GDK_SCALE") != null) return
        val n = deRecursos(runCatching { recursosX() }.getOrNull() ?: return)
        if (n > 1) System.setProperty("sun.java2d.uiScale", "$n")
    }

    /** Java en X11 solo admite escalas enteras: 96 ppp es 1 y 192 es 2. */
    fun deRecursos(recursos: String): Int {
        val ppp = Regex("""(?m)^Xft\.dpi:\s*([\d.]+)""").find(recursos)?.groupValues?.get(1)?.toDoubleOrNull() ?: return 1
        return Math.round(ppp / 96).toInt().coerceIn(1, 4)
    }

    /** Falso si ese punto cae fuera de las pantallas de ahora (se quitó un monitor o cambió la escala). */
    fun seVe(x: Float, y: Float): Boolean = runCatching {
        val p = Point(x.toInt() + 60, y.toInt() + 20)
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(p) }
    }.getOrDefault(true)

    private fun recursosX(): String? = Arena.ofConfined().use { arena ->
        val x11 = SymbolLookup.libraryLookup("libX11.so.6", arena)
        fun funcion(nombre: String, d: FunctionDescriptor) = Linker.nativeLinker().downcallHandle(x11.find(nombre).get(), d)
        val pantalla = funcion("XOpenDisplay", FunctionDescriptor.of(ADDRESS, ADDRESS)).invokeWithArguments(MemorySegment.NULL) as MemorySegment
        if (pantalla == MemorySegment.NULL) return null
        try {
            val s = funcion("XResourceManagerString", FunctionDescriptor.of(ADDRESS, ADDRESS)).invokeWithArguments(pantalla) as MemorySegment
            if (s == MemorySegment.NULL) null else s.reinterpret(Long.MAX_VALUE).getString(0)
        } finally {
            funcion("XCloseDisplay", FunctionDescriptor.of(JAVA_INT, ADDRESS)).invokeWithArguments(pantalla)
        }
    }
}
