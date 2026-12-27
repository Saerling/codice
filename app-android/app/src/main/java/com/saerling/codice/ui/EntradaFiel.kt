package com.saerling.codice.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.saerling.codice.util.Cambio

/**
 * Que ninguna tecla se pierda en el PC. El campo de Compose resuelve las flechas, borrar, pegar y el ratón sobre lo último
 * que se PINTÓ: si llegan dos teclas entre dos pintadas (escribir y pulsar Inicio, pegar y seguir), la segunda borra lo de
 * la primera. Aquí se sabe qué vio el campo; cuando va atrasado, la tecla se aplica al texto de verdad.
 */
internal class EntradaFiel(inicio: TextFieldValue, private val ahora: () -> TextFieldValue, private val poner: (TextFieldValue) -> Unit, private val copiar: (String) -> Unit, private val copiado: () -> String?,
    /** Principio y fin del renglón pintado donde está ese sitio. */ private val renglon: (Int) -> Pair<Int, Int>?) {
    /** Lo último que se pintó, y lo último que el campo cree tener (lo pintado más lo tecleado por él después). */
    private var pintado = inicio
    private var campo = inicio
    private var haciaAtras = false

    fun alPintar(v: TextFieldValue) { pintado = v; campo = v }

    private fun igual(a: TextFieldValue, b: TextFieldValue) = a.selection == b.selection && a.text == b.text

    /** Lo que de verdad hay que poner cuando el campo dice que ahora tiene [n]. */
    fun delCampo(n: TextFieldValue): TextFieldValue {
        val v = ahora()
        if (igual(v, pintado)) { campo = n; return n }
        if (n.text == pintado.text) {
            // Solo movió el cursor (Inicio, Fin, el ratón): el texto se queda como está.
            if (v.text == pintado.text) return n
            return TextFieldValue(v.text, TextRange(alDia(n.selection.start), alDia(n.selection.end)))
        }
        if (igual(v, campo)) { campo = n; return n }
        val c = Cambio.enSeleccion(campo.text, campo.selection.min, campo.selection.max, n.text)
        campo = n
        if (c.puesto.isNotEmpty()) return cambiar(v, v.selection.min, v.selection.max, c.puesto)
        val x = v.selection.min
        return if (v.selection.collapsed && c.quitado.isNotEmpty() && v.text.startsWith(c.quitado, x - c.quitado.length)) cambiar(v, x - c.quitado.length, x, "") else v
    }

    /** Un sitio de lo pintado, en el texto de ahora. */
    private fun alDia(o: Int): Int {
        val s = ahora().text
        val c = Cambio.entre(pintado.text, s)
        return if (o < c.pos || haciaAtras && o == c.pos) o else (o + c.puesto.length - c.quitado.length).coerceIn(c.pos, s.length)
    }

    /** Y al revés. */
    private fun enPintado(o: Int): Int {
        val c = Cambio.entre(pintado.text, ahora().text)
        return if (o <= c.pos) o else (o - c.puesto.length + c.quitado.length).coerceIn(c.pos, pintado.text.length)
    }

    private fun cambiar(v: TextFieldValue, ini: Int, fin: Int, s: String) = TextFieldValue(v.text.replaceRange(ini, fin, s), TextRange(ini + s.length))

    fun tecla(e: KeyEvent): Boolean {
        val v = ahora()
        val ctrl = e.isCtrlPressed || e.isMetaPressed
        if (e.type == KeyEventType.Unknown) {
            val letra = e.utf16CodePoint
            if (ctrl || letra <= 0 || letra >= 0xFFFF || Character.isISOControl(letra) || igual(v, campo) && (igual(v, pintado) || v.text != pintado.text)) return false
            poner(cambiar(v, v.selection.min, v.selection.max, letra.toChar().toString()))
            return true
        }
        if (e.type != KeyEventType.KeyDown || e.isAltPressed) return false
        val mayus = e.isShiftPressed
        val sel = v.selection
        // El portapapeles, de una vez: Compose lo hace aparte y lo tecleado mientras tanto se perdía.
        when {
            ctrl && e.key == Key.C && !mayus || ctrl && e.key == Key.Insert -> { if (!sel.collapsed) copiar(v.text.substring(sel.min, sel.max)); return true }
            ctrl && e.key == Key.X || mayus && !ctrl && e.key == Key.Delete -> {
                if (!sel.collapsed) { copiar(v.text.substring(sel.min, sel.max)); poner(cambiar(v, sel.min, sel.max, "")) }
                return true
            }
            ctrl && e.key == Key.V || mayus && !ctrl && e.key == Key.Insert -> {
                copiado()?.replace("\r\n", "\n")?.takeIf { it.isNotEmpty() }?.let { poner(cambiar(v, sel.min, sel.max, it)) }
                return true
            }
        }
        haciaAtras = e.key == Key.MoveHome || e.key == Key.DirectionUp || e.key == Key.PageUp
        if ((e.key == Key.Enter || e.key == Key.NumPadEnter) && !ctrl) {
            if (igual(v, campo) && (igual(v, pintado) || v.text != pintado.text)) return false
            poner(cambiar(v, sel.min, sel.max, "\n")); return true
        }
        if (igual(v, pintado) && !(e.key == Key.MoveEnd && !ctrl)) return false
        when {
            e.key == Key.Backspace -> poner(if (!sel.collapsed) cambiar(v, sel.min, sel.max, "") else cambiar(v, antes(v.text, sel.min, ctrl), sel.min, ""))
            e.key == Key.Delete -> poner(if (!sel.collapsed) cambiar(v, sel.min, sel.max, "") else cambiar(v, sel.min, despues(v.text, sel.min, ctrl), ""))
            e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> {
                val izq = e.key == Key.DirectionLeft
                val a = if (!mayus && !sel.collapsed) (if (izq) sel.min else sel.max) else if (izq) antes(v.text, sel.end, ctrl) else despues(v.text, sel.end, ctrl)
                poner(v.copy(selection = TextRange(if (mayus) sel.start else a, a)))
            }
            !ctrl && (e.key == Key.MoveHome || e.key == Key.MoveEnd) -> {
                val r = renglon(enPintado(sel.end)) ?: return false
                val a = alDia(if (haciaAtras) r.first else r.second)
                poner(v.copy(selection = TextRange(if (mayus) sel.start else a, a)))
            }
            ctrl && e.key == Key.A -> poner(v.copy(selection = TextRange(0, v.text.length)))
            else -> return false
        }
        return true
    }

    private fun antes(s: String, i: Int, palabra: Boolean): Int {
        if (i == 0) return 0
        if (!palabra) return java.text.BreakIterator.getCharacterInstance().run { val d = maxOf(0, i - 40); setText(s.substring(d, i)); d + preceding(i - d) }
        var k = i
        while (k > 0 && !s[k - 1].isLetterOrDigit()) k--
        while (k > 0 && s[k - 1].isLetterOrDigit()) k--
        return k
    }
    private fun despues(s: String, i: Int, palabra: Boolean): Int {
        if (i >= s.length) return s.length
        if (!palabra) return java.text.BreakIterator.getCharacterInstance().run { setText(s.substring(i, minOf(s.length, i + 40))); i + following(0) }
        var k = i
        while (k < s.length && !s[k].isLetterOrDigit()) k++
        while (k < s.length && s[k].isLetterOrDigit()) k++
        return k
    }
}
