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
    /** Principio y fin del renglón pintado donde está ese sitio. */ private val renglon: (Int) -> Pair<Int, Int>?,
    /** El sitio un renglón más arriba (-1) o más abajo (1), a esa altura del ancho (nulo: la del cursor), y la altura usada. */ private val vecino: (Int, Int, Float?) -> Pair<Int, Float>?) {
    /** Lo último que se pintó, y lo último que el campo cree tener (lo pintado más lo tecleado por él después). */
    private var pintado = inicio
    private var campo = inicio
    private var haciaAtras = false
    /** La tecla en curso la escribe el campo: aunque el texto quede como lo pintado (borrar una letra y volver a ponerla), no es mover el cursor. */
    private var escribe = false
    /** Subiendo o bajando por renglones cortos se recuerda la columna de partida; vale mientras el cursor siga donde quedó. */
    private var columna: Pair<TextFieldValue, Float>? = null

    fun alPintar(v: TextFieldValue) { pintado = v; campo = v }

    private fun igual(a: TextFieldValue, b: TextFieldValue) = a.selection == b.selection && a.text == b.text

    /** Lo que de verdad hay que poner cuando el campo dice que ahora tiene [n]. */
    fun delCampo(n: TextFieldValue): TextFieldValue {
        val v = ahora()
        if (igual(v, pintado)) { campo = n; return n }
        if (n.text == pintado.text && !escribe) {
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
        escribe = false
        if (e.type == KeyEventType.Unknown) {
            val letra = e.utf16CodePoint
            if (ctrl || letra <= 0 || letra >= 0xFFFF || Character.isISOControl(letra) || igual(v, campo) && (igual(v, pintado) || v.text != pintado.text)) { escribe = letra >= 32 && !ctrl; return false }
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
        if (e.key == Key.MoveHome || e.key == Key.MoveEnd) columna = null
        haciaAtras = e.key == Key.MoveHome || e.key == Key.DirectionUp || e.key == Key.PageUp
        if ((e.key == Key.Enter || e.key == Key.NumPadEnter) && !ctrl) {
            if (igual(v, campo) && (igual(v, pintado) || v.text != pintado.text)) { escribe = true; return false }
            poner(cambiar(v, sel.min, sel.max, "\n")); return true
        }
        // Compose cuenta mal el renglón de arriba y el de abajo cuando es más corto: por la sangría, que él no conoce.
        if (!ctrl && (e.key == Key.DirectionUp || e.key == Key.DirectionDown)) {
            val (a, x) = vertical(v, if (haciaAtras) -1 else 1) ?: return false
            val n = v.copy(selection = TextRange(if (mayus) sel.start else a, a))
            columna = x?.let { n to it }
            poner(n); return true
        }
        // Inicio y Fin, siempre aquí: con algo seleccionado, Compose va al renglón donde empieza lo seleccionado y no al del cursor.
        if (igual(v, pintado) && !((e.key == Key.MoveHome || e.key == Key.MoveEnd) && !ctrl)) return false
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
                // Lo pintado puede no tener aún el último Intro: el renglón nunca pasa del párrafo, y si empieza (o acaba) con él, es justo ahí.
                val s = v.text; val q = pintado.text
                val ini = s.lastIndexOf('\n', sel.end - 1) + 1
                val fin = s.indexOf('\n', sel.end).let { if (it < 0) s.length else it }
                val a = if (haciaAtras) (if (r.first <= 0 || q.getOrNull(r.first - 1) == '\n') ini else alDia(r.first).coerceIn(ini, sel.end))
                else if (r.second >= q.length || q[r.second] == '\n') fin else alDia(r.second).coerceIn(sel.end, fin)
                poner(v.copy(selection = TextRange(if (mayus) sel.start else a, a)))
            }
            ctrl && e.key == Key.A -> poner(v.copy(selection = TextRange(0, v.text.length)))
            else -> return false
        }
        return true
    }

    private fun vertical(v: TextFieldValue, hacia: Int): Pair<Int, Float?>? {
        val s = v.text; val o = v.selection.end
        val c = Cambio.entre(pintado.text, s)
        if ('\n' !in c.puesto && '\n' !in c.quitado) return vecino(enPintado(o), hacia, columna?.takeIf { igual(it.first, v) }?.second)?.let { alDia(it.first) to it.second }
        // Un Intro que aún no se ve: de párrafo a párrafo, por letras.
        val ini = s.lastIndexOf('\n', o - 1) + 1
        val fin = s.indexOf('\n', o).let { if (it < 0) s.length else it }
        val otro = if (hacia < 0) (if (ini == 0) return 0 to null else s.lastIndexOf('\n', ini - 2) + 1) else if (fin == s.length) return fin to null else fin + 1
        val suFin = s.indexOf('\n', otro).let { if (it < 0) s.length else it }
        return minOf(otro + o - ini, suFin) to null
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
