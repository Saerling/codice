package com.saerling.codice.escritorio

import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.TextLayoutResult
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Compose 1.10 en el PC mide dos veces cada texto con estilos: al pintarlo compara «sin decir» con «relleno», cree que
 * cambió y lo arma entero otra vez. En un capítulo largo eso duplicaba la espera de cada letra. Aquí se le dice antes que
 * es «relleno». Si una versión nueva de Compose cambia por dentro, esto no hace nada y se queda como estaba.
 */
object TrazoRapido {
    private class Vias(val parrafos: Field, val parrafo: Method, val armador: Field, val taller: Field, val estilo: Field)
    private var vias: Vias? = null
    private var sirve = true

    fun listo(r: TextLayoutResult) {
        if (!sirve) return
        try {
            val m = r.multiParagraph
            val v = vias ?: run {
                val ps = m.javaClass.getDeclaredField("paragraphInfoList").apply { isAccessible = true }
                val info = (ps.get(m) as List<*>).firstOrNull() ?: return
                val p = info.javaClass.getMethod("getParagraph").apply { isAccessible = true }
                val a = p.invoke(info).javaClass.getDeclaredField("layouter").apply { isAccessible = true }
                val t = a.type.getDeclaredField("builder").apply { isAccessible = true }
                val e = t.type.getDeclaredField("drawStyle").apply { isAccessible = true }
                require(DrawStyle::class.java.isAssignableFrom(e.type))
                Vias(ps, p, a, t, e).also { vias = it }
            }
            (v.parrafos.get(m) as List<*>).forEach { i ->
                val t = v.taller.get(v.armador.get(v.parrafo.invoke(i)))
                if (v.estilo.get(t) == null) v.estilo.set(t, Fill)
            }
        } catch (_: Throwable) { sirve = false }
    }
}
