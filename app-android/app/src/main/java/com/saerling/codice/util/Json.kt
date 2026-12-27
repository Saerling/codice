package com.saerling.codice.util

/**
 * JSON mínimo, sin dependencias (sirve igual en Android y en pruebas JVM).
 * Objetos -> LinkedHashMap<String, Any?>, listas -> List<Any?>,
 * números -> Long (enteros) o Double, cadenas, Boolean, null.
 */
object Json {

    fun parse(texto: String): Any? {
        val p = Lector(texto)
        p.espacios()
        val v = p.valor()
        p.espacios()
        if (!p.fin()) throw IllegalArgumentException("JSON con texto sobrante en ${p.i}")
        return v
    }

    /** Intenta leer un objeto JSON; devuelve null si no se puede. */
    fun objeto(texto: String?): Map<String, Any?>? {
        if (texto == null) return null
        val crudo = extraerObjeto(texto) ?: return null
        return try {
            @Suppress("UNCHECKED_CAST")
            parse(crudo) as? Map<String, Any?>
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Lo que escribe un modelo pequeño casi nunca es JSON perfecto: comillas sin escapar dentro de una frase, códigos
     * sin comillas ([E1.2]), comas de más, un cierre que falta. Si no se lee tal cual, se lee así. Solo para respuestas
     * de la Musa: los archivos de tus proyectos se leen siempre con [parse].
     */
    fun deModelo(texto: String?): Map<String, Any?>? {
        val t = texto ?: return null
        var i = t.indexOf('{')
        while (i >= 0) {
            // Siempre el objeto de afuera: si está mal cerrado, uno de adentro no vale por él.
            for (tolerante in listOf(false, true)) {
                @Suppress("UNCHECKED_CAST")
                val m = runCatching { Lector(t, tolerante).apply { this.i = i }.valor() as? Map<String, Any?> }.getOrNull()
                if (!m.isNullOrEmpty()) return m
            }
            i = t.indexOf('{', i + 1)
        }
        return null
    }

    /**
     * Busca el primer objeto {...} balanceado dentro de un texto
     * (los modelos a veces lo envuelven en ```json o añaden frases).
     */
    fun extraerObjeto(texto: String): String? {
        var inicio = texto.indexOf('{')
        while (inicio >= 0) {
            var nivel = 0
            var enCadena = false
            var escape = false
            for (i in inicio until texto.length) {
                val c = texto[i]
                if (enCadena) {
                    when {
                        escape -> escape = false
                        c == '\\' -> escape = true
                        c == '"' -> enCadena = false
                    }
                    continue
                }
                when (c) {
                    '"' -> enCadena = true
                    '{' -> nivel++
                    '}' -> {
                        nivel--
                        if (nivel == 0) {
                            val candidato = texto.substring(inicio, i + 1)
                            return try {
                                parse(candidato); candidato
                            } catch (e: Exception) {
                                null
                            } ?: break
                        }
                    }
                }
            }
            inicio = texto.indexOf('{', inicio + 1)
        }
        return null
    }

    fun stringify(v: Any?, bonito: Boolean = false): String {
        val sb = StringBuilder()
        escribir(sb, v, if (bonito) 0 else -1)
        return sb.toString()
    }

    private fun escribir(sb: StringBuilder, v: Any?, nivel: Int) {
        when (v) {
            null -> sb.append("null")
            is String -> cadena(sb, v)
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v.toString())
            is Float, is Double -> {
                val d = (v as Number).toDouble()
                if (d.isNaN() || d.isInfinite()) sb.append("null")
                else if (d == Math.floor(d) && Math.abs(d) < 1e15) sb.append(d.toLong())
                else sb.append(d)
            }
            is Number -> sb.append(v.toString())
            is Map<*, *> -> {
                sb.append('{')
                var primero = true
                for ((k, valor) in v) {
                    if (!primero) sb.append(',')
                    primero = false
                    salto(sb, nivel + 1)
                    cadena(sb, k.toString())
                    sb.append(if (nivel >= 0) ": " else ":")
                    escribir(sb, valor, if (nivel >= 0) nivel + 1 else -1)
                }
                if (!primero) salto(sb, nivel)
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var primero = true
                for (e in v) {
                    if (!primero) sb.append(',')
                    primero = false
                    salto(sb, nivel + 1)
                    escribir(sb, e, if (nivel >= 0) nivel + 1 else -1)
                }
                if (!primero) salto(sb, nivel)
                sb.append(']')
            }
            is Array<*> -> escribir(sb, v.toList(), nivel)
            is Enum<*> -> cadena(sb, v.name)
            else -> cadena(sb, v.toString())
        }
    }

    private fun salto(sb: StringBuilder, nivel: Int) {
        if (nivel < 0) return
        sb.append('\n')
        repeat(nivel) { sb.append("  ") }
    }

    private fun cadena(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Lector(val s: String, val tolerante: Boolean = false) {
        var i = 0
        fun fin() = i >= s.length
        /** ¿Lo que sigue a esta comilla es el fin de la cadena, o la comilla era parte de la frase? */
        private fun cierra(): Boolean {
            var j = i
            while (j < s.length && s[j].isWhitespace()) j++
            if (j >= s.length || s[j] in "}]:") return true
            if (s[j] != ',') return false
            j++
            while (j < s.length && s[j].isWhitespace()) j++
            return j >= s.length || s[j] in "\"{[}]" || s[j].isDigit()
        }
        /** Un valor sin comillas: hasta la coma o el cierre. */
        private fun suelto(): String {
            val ini = i
            while (i < s.length && s[i] !in ",]}\n") i++
            if (i == ini) throw IllegalArgumentException("Vacío en $i")
            return s.substring(ini, i).trim().trim('"', '\'')
        }
        fun espacios() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun valor(): Any? {
            espacios()
            if (fin()) { if (tolerante) return null else throw IllegalArgumentException("JSON incompleto") }
            return when (val c = s[i]) {
                '{' -> objeto()
                '[' -> lista()
                '"' -> cadena()
                't' -> palabra("true", true)
                'f' -> palabra("false", false)
                'n' -> palabra("null", null)
                else -> if (c == '-' || c.isDigit()) numero() else if (tolerante) suelto() else throw IllegalArgumentException("Carácter inesperado '$c' en $i")
            }
        }

        private fun palabra(p: String, v: Any?): Any? {
            if (!s.startsWith(p, i)) { if (tolerante) return suelto() else throw IllegalArgumentException("Se esperaba $p en $i") }
            i += p.length
            return v
        }

        private fun objeto(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++ // {
            espacios()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                espacios()
                if (tolerante) {
                    while (i < s.length && (s[i] == ',' || s[i].isWhitespace())) i++
                    if (fin()) return m
                    if (s[i] == '}') { i++; return m }
                    if (s[i] == ']') return m
                }
                if (fin() || s[i] != '"') throw IllegalArgumentException("Se esperaba clave en $i")
                val k = cadena()
                espacios()
                if (fin() || s[i] != ':') throw IllegalArgumentException("Se esperaba ':' en $i")
                i++
                m[k] = valor()
                espacios()
                if (fin()) { if (tolerante) return m else throw IllegalArgumentException("Objeto sin cerrar") }
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return m }
                    ']' -> if (tolerante) return m else throw IllegalArgumentException("Se esperaba ',' o '}' en $i")
                    '"' -> if (!tolerante) throw IllegalArgumentException("Se esperaba ',' o '}' en $i")
                    else -> throw IllegalArgumentException("Se esperaba ',' o '}' en $i")
                }
            }
        }

        private fun lista(): List<Any?> {
            val l = ArrayList<Any?>()
            i++ // [
            espacios()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                if (tolerante) {
                    while (i < s.length && (s[i] == ',' || s[i].isWhitespace())) i++
                    if (fin()) return l
                    if (s[i] == ']') { i++; return l }
                    if (s[i] == '}') return l
                }
                val desde = i
                l.add(valor())
                espacios()
                // ["a","b","otra_clave":… : la lista acabó y nadie la cerró.
                if (tolerante && i < s.length && s[i] == ':') { l.removeAt(l.size - 1); i = desde; return l }
                if (fin()) { if (tolerante) return l else throw IllegalArgumentException("Lista sin cerrar") }
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return l }
                    '}' -> if (tolerante) return l else throw IllegalArgumentException("Se esperaba ',' o ']' en $i")
                    '{', '"' -> if (!tolerante) throw IllegalArgumentException("Se esperaba ',' o ']' en $i")
                    else -> throw IllegalArgumentException("Se esperaba ',' o ']' en $i")
                }
            }
        }

        private fun cadena(): String {
            val sb = StringBuilder()
            i++ // "
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> if (!tolerante || cierra()) return sb.toString() else sb.append(c)
                    '\\' -> {
                        if (fin()) break
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw IllegalArgumentException("Escape \\u incompleto")
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            if (tolerante) return sb.toString().trim()
            throw IllegalArgumentException("Cadena sin cerrar")
        }

        private fun numero(): Any {
            val inicio = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            val t = s.substring(inicio, i)
            if (tolerante) {
                // «30 años antes» sin comillas empieza como un número y no lo es.
                espacios()
                if (t.toDoubleOrNull() == null || i < s.length && s[i] !in ",]}\"{[") { i = inicio; return suelto() }
            }
            return if (t.any { it == '.' || it == 'e' || it == 'E' }) t.toDouble()
            else t.toLongOrNull() ?: t.toDouble()
        }
    }
}

// ---- Atajos para leer mapas ----
fun Map<String, Any?>.texto(k: String, def: String = ""): String = (this[k] as? String) ?: this[k]?.toString() ?: def
fun Map<String, Any?>.textoONulo(k: String): String? = (this[k] as? String)?.takeIf { it.isNotBlank() }
fun Map<String, Any?>.entero(k: String, def: Int = 0): Int = (this[k] as? Number)?.toInt() ?: def
fun Map<String, Any?>.largo(k: String, def: Long = 0L): Long = (this[k] as? Number)?.toLong() ?: def
fun Map<String, Any?>.decimal(k: String, def: Double = 0.0): Double = (this[k] as? Number)?.toDouble() ?: def
fun Map<String, Any?>.logico(k: String, def: Boolean = false): Boolean = (this[k] as? Boolean) ?: def
fun Map<String, Any?>.lista(k: String): List<Any?> = (this[k] as? List<*>)?.toList() ?: emptyList()
fun Map<String, Any?>.textos(k: String): List<String> = lista(k).mapNotNull { it as? String }

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.objetos(k: String): List<Map<String, Any?>> = lista(k).mapNotNull { it as? Map<String, Any?> }
