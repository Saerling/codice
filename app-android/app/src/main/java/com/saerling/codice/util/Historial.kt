package com.saerling.codice.util

/** Un cambio entre dos textos: en [pos] se quitó [quitado] y se puso [puesto]. */
data class Cambio(val pos: Int, val quitado: String, val puesto: String) {
    /** Dónde queda un tramo después del cambio; null si el cambio lo toca. */
    fun mover(ini: Int, fin: Int): Pair<Int, Int>? {
        val d = puesto.length - quitado.length
        return when {
            pos >= fin -> ini to fin
            pos + quitado.length <= ini -> ini + d to fin + d
            else -> null
        }
    }

    companion object {
        /**
         * Lo que entró donde estaba la selección. [entre] solo ve las diferencias: si lo pegado empieza igual que lo que
         * sigue, da el trozo corrido unas letras.
         */
        fun enSeleccion(a: String, ini: Int, fin: Int, b: String): Cambio {
            val hasta = b.length - (a.length - fin)
            return if (ini in 0..fin && fin <= a.length && hasta >= ini && b.regionMatches(0, a, 0, ini) && b.regionMatches(hasta, a, fin, a.length - fin)) Cambio(ini, a.substring(ini, fin), b.substring(ini, hasta)) else entre(a, b)
        }

        fun entre(a: String, b: String): Cambio {
            val n = minOf(a.length, b.length)
            var i = 0
            while (i < n && a[i] == b[i]) i++
            var j = 0
            while (j < n - i && a[a.length - 1 - j] == b[b.length - 1 - j]) j++
            return Cambio(i, a.substring(i, a.length - j), b.substring(i, b.length - j))
        }
    }
}

/**
 * Deshacer y rehacer. Guarda solo lo que cambió en cada paso, así un capítulo largo no llena la memoria.
 * Lo tecleado de corrido se junta por palabras: un toque deshace una palabra, no una letra.
 */
class Historial(texto: String) {
    data class Estado(val texto: String, val ini: Int, val fin: Int)
    private class Paso(val c: Cambio, val antesIni: Int, val antesFin: Int, val luegoIni: Int, val luegoFin: Int) { val peso get() = c.quitado.length + c.puesto.length + 40 }

    var texto: String = texto
        private set
    private val atras = ArrayDeque<Paso>()
    private val adelante = ArrayDeque<Paso>()
    private var ultimo = 0L
    private var peso = 0
    val puedeDeshacer get() = atras.isNotEmpty()
    val puedeRehacer get() = adelante.isNotEmpty()

    /** Anota que el texto pasó a ser [nuevo]. Devuelve el cambio (vacío si no hubo). */
    fun registrar(nuevo: String, antes: IntRange, luego: IntRange, ahora: Long = System.currentTimeMillis(), suelto: Boolean = false): Cambio {
        val c = Cambio.entre(texto, nuevo)
        if (c.quitado.isEmpty() && c.puesto.isEmpty()) return c
        val previo = atras.lastOrNull()
        val junto = if (suelto || previo == null || adelante.isNotEmpty() || ahora - ultimo > 1200) null else unir(previo.c, c)
        adelante.clear()
        if (junto != null) {
            peso -= atras.removeLast().peso
            if (junto.quitado.isNotEmpty() || junto.puesto.isNotEmpty()) apilar(Paso(junto, previo!!.antesIni, previo.antesFin, luego.first, luego.last))
        } else apilar(Paso(c, antes.first, antes.last, luego.first, luego.last))
        ultimo = if (suelto) 0 else ahora
        texto = nuevo
        while (atras.size > 1 && (atras.size > 600 || peso > 3_000_000)) peso -= atras.removeFirst().peso
        return c
    }

    private fun apilar(p: Paso) { atras.addLast(p); peso += p.peso }

    /** Junta dos cambios seguidos si son de la misma palabra. */
    private fun unir(p: Cambio, c: Cambio): Cambio? {
        val finP = p.pos + p.puesto.length
        // Borrar hacia atrás, letra a letra.
        if (c.puesto.isEmpty() && c.quitado.length <= 2 && p.puesto.isEmpty() && c.pos + c.quitado.length == p.pos && !p.quitado.first().isWhitespace())
            return Cambio(c.pos, c.quitado + p.quitado, "")
        // Seguir tecleando, corregir o borrar dentro de lo recién puesto (también lo que cambia el teclado solo).
        if (p.puesto.isEmpty() || c.pos < p.pos || c.pos + c.quitado.length > finP || p.puesto.length > 80) return null
        if (c.puesto.length > 2 && c.quitado.isEmpty() || '\n' in c.puesto) return null
        val empiezaPalabra = c.pos == finP && c.puesto.isNotEmpty() && !c.puesto.first().isWhitespace() && p.puesto.last().isWhitespace()
        if (empiezaPalabra) return null
        val en = c.pos - p.pos
        return Cambio(p.pos, p.quitado, p.puesto.substring(0, en) + c.puesto + p.puesto.substring(en + c.quitado.length))
    }

    fun deshacer(): Estado? {
        val p = atras.removeLastOrNull() ?: return null
        peso -= p.peso
        adelante.addLast(p)
        texto = texto.substring(0, p.c.pos) + p.c.quitado + texto.substring(p.c.pos + p.c.puesto.length)
        ultimo = 0
        return Estado(texto, p.antesIni.coerceIn(0, texto.length), p.antesFin.coerceIn(0, texto.length))
    }

    fun rehacer(): Estado? {
        val p = adelante.removeLastOrNull() ?: return null
        atras.addLast(p); peso += p.peso
        texto = texto.substring(0, p.c.pos) + p.c.puesto + texto.substring(p.c.pos + p.c.quitado.length)
        ultimo = 0
        return Estado(texto, p.luegoIni.coerceIn(0, texto.length), p.luegoFin.coerceIn(0, texto.length))
    }
}
