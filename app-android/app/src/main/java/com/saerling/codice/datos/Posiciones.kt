package com.saerling.codice.datos

import com.saerling.codice.util.Json
import com.saerling.codice.util.entero
import java.io.File

/**
 * Dónde ibas en cada escena: el cursor y la primera línea a la vista. Es de este equipo (no viaja con el
 * proyecto) y guarda solo números, nada del texto.
 */
class Posiciones(private val archivo: File) {
    /** [arriba] es la posición en el texto de la primera línea visible; 0 si estabas al principio. */
    data class Lugar(val ini: Int, val fin: Int = ini, val arriba: Int = 0)

    private val lugares: LinkedHashMap<String, Lugar> by lazy {
        val m = LinkedHashMap<String, Lugar>()
        runCatching {
            @Suppress("UNCHECKED_CAST")
            (Json.parse(archivo.readText()) as Map<String, Map<String, Any?>>).forEach { (k, v) -> m[k] = Lugar(v.entero("i"), v.entero("f"), v.entero("a")) }
        }
        m
    }

    @Synchronized fun de(clave: String): Lugar? = lugares[clave]

    @Synchronized fun poner(clave: String, l: Lugar) {
        if (lugares[clave] == l) return
        lugares.remove(clave); lugares[clave] = l
        while (lugares.size > 600) lugares.remove(lugares.keys.first())
        runCatching {
            archivo.parentFile?.mkdirs()
            archivo.writeText(Json.stringify(lugares.mapValues { mapOf("i" to it.value.ini, "f" to it.value.fin, "a" to it.value.arriba) }))
        }
    }
}
