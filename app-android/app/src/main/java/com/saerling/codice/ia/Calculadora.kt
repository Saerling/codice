package com.saerling.codice.ia

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Calculadora segura para la herramienta "calcular" de la Musa.
 * Los modelos pequeños se equivocan con las cuentas: mejor que las haga código.
 * Soporta + - * / % ^, paréntesis, pi, e y funciones comunes.
 */
object Calculadora {

    fun evaluar(expresion: String): Double {
        val p = Parser(expresion.replace('×', '*').replace('÷', '/').replace("**", "^"))
        val v = p.expresion()
        p.espacios()
        if (p.i < p.s.length) throw IllegalArgumentException("Sobra '${p.s.substring(p.i)}'")
        return v
    }

    /** Resultado legible: enteros sin decimales, si no hasta 6 cifras significativas. */
    fun formatear(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return v.toString()
        if (v == Math.floor(v) && abs(v) < 1e15) return v.toLong().toString()
        val s = String.format(java.util.Locale.ROOT, "%.6g", v)
        return if (s.contains('e')) s else s.trimEnd('0').trimEnd('.')
    }

    private class Parser(val s: String) {
        var i = 0

        fun espacios() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        private fun ver(c: Char): Boolean {
            espacios()
            return i < s.length && s[i] == c
        }

        fun expresion(): Double {
            var v = termino()
            while (true) {
                v = when {
                    ver('+') -> { i++; v + termino() }
                    ver('-') -> { i++; v - termino() }
                    else -> return v
                }
            }
        }

        private fun termino(): Double {
            var v = potencia()
            while (true) {
                v = when {
                    ver('*') -> { i++; v * potencia() }
                    ver('/') -> {
                        i++
                        val d = potencia()
                        if (d == 0.0) throw ArithmeticException("División entre cero")
                        v / d
                    }
                    ver('%') -> { i++; v % potencia() }
                    else -> return v
                }
            }
        }

        private fun potencia(): Double {
            val base = unario()
            return if (ver('^')) { i++; base.pow(potencia()) } else base
        }

        private fun unario(): Double = when {
            ver('-') -> { i++; -unario() }
            ver('+') -> { i++; unario() }
            else -> primario()
        }

        private fun primario(): Double {
            espacios()
            if (i >= s.length) throw IllegalArgumentException("Expresión incompleta")
            val c = s[i]
            if (c == '(') {
                i++
                val v = expresion()
                if (!ver(')')) throw IllegalArgumentException("Falta ')'")
                i++
                return v
            }
            if (c.isDigit() || c == '.') {
                val ini = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                if (i < s.length && (s[i] == 'e' || s[i] == 'E') && i + 1 < s.length &&
                    (s[i + 1].isDigit() || s[i + 1] == '-' || s[i + 1] == '+')
                ) {
                    i += 2
                    while (i < s.length && s[i].isDigit()) i++
                }
                return s.substring(ini, i).toDouble()
            }
            if (c.isLetter()) {
                val ini = i
                while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                val nombre = s.substring(ini, i).lowercase()
                when (nombre) {
                    "pi" -> return Math.PI
                    "e" -> return Math.E
                }
                if (!ver('(')) throw IllegalArgumentException("Función desconocida: $nombre")
                i++
                val args = ArrayList<Double>()
                if (!ver(')')) {
                    args.add(expresion())
                    while (ver(',') || ver(';')) { i++; args.add(expresion()) }
                }
                if (!ver(')')) throw IllegalArgumentException("Falta ')' en $nombre")
                i++
                return funcion(nombre, args)
            }
            throw IllegalArgumentException("Carácter inesperado '$c'")
        }

        private fun funcion(n: String, a: List<Double>): Double {
            fun uno(): Double = a.singleOrNull() ?: throw IllegalArgumentException("$n espera 1 argumento")
            return when (n) {
                "sqrt", "raiz" -> sqrt(uno())
                "abs" -> abs(uno())
                "ln" -> ln(uno())
                "log", "log10" -> log10(uno())
                "sin", "sen" -> sin(uno())
                "cos" -> cos(uno())
                "tan" -> tan(uno())
                "round", "redondear" -> round(uno())
                "min" -> a.minOrNull() ?: throw IllegalArgumentException("min vacío")
                "max" -> a.maxOrNull() ?: throw IllegalArgumentException("max vacío")
                "pow" -> if (a.size == 2) a[0].pow(a[1]) else throw IllegalArgumentException("pow espera 2 argumentos")
                else -> throw IllegalArgumentException("Función desconocida: $n")
            }
        }
    }
}
