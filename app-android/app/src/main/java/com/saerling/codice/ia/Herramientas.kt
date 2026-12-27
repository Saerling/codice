package com.saerling.codice.ia

import com.saerling.codice.util.Json
import com.saerling.codice.util.decimal
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import com.saerling.codice.util.textoONulo
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * Herramientas que la Musa puede pedir escribiendo una sola línea JSON:
 *   {"herramienta":"wikipedia","consulta":"velocidad de un caballo"}
 *   {"herramienta":"calcular","expresion":"300/45"}
 *   {"herramienta":"viaje","km":300,"dias":2,"medio":"caballo"}
 * La app la ejecuta y le devuelve <resultado>...</resultado>.
 * Es un protocolo propio (no depende del "tool calling" del motor),
 * y es el mismo formato con el que se entrena el modelo.
 */
data class LlamadaHerramienta(val nombre: String, val args: Map<String, Any?>) {
    fun comoJson(): String = Json.stringify(args)
}

data class ResultadoHerramienta(val texto: String, val fuente: String? = null)

object ProtocoloHerramientas {
    val NOMBRES = setOf("wikipedia", "calcular", "viaje")

    fun detectar(salida: String): LlamadaHerramienta? {
        val m = Json.deModelo(salida) ?: return null
        val nombre = m.textoONulo("herramienta")?.lowercase()?.trim() ?: return null
        if (nombre !in NOMBRES) return null
        return LlamadaHerramienta(nombre, m)
    }
}

class Herramientas(private val wikipedia: Wikipedia = Wikipedia()) {

    fun ejecutar(llamada: LlamadaHerramienta, internet: Boolean): ResultadoHerramienta = try {
        when (llamada.nombre) {
            "calcular" -> {
                val expr = llamada.args.texto("expresion")
                ResultadoHerramienta("$expr = ${Calculadora.formatear(Calculadora.evaluar(expr))}")
            }
            "viaje" -> ResultadoHerramienta(
                Realismo.evaluar(
                    llamada.args.decimal("km"),
                    llamada.args.decimal("dias", 1.0),
                    llamada.args.texto("medio", "a pie"),
                ),
            )
            "wikipedia" -> {
                if (!internet) ResultadoHerramienta("Internet desactivado por el autor. Responde con lo que sabes y dilo.")
                else wikipedia.consultar(llamada.args.texto("consulta"))
            }
            else -> ResultadoHerramienta("Herramienta desconocida.")
        }
    } catch (e: Exception) {
        ResultadoHerramienta("Error en ${llamada.nombre}: ${e.message}")
    }
}

/** Cliente mínimo de la API pública de Wikipedia (contenido CC BY-SA). */
class Wikipedia(private val idioma: String = "es") {
    private val agente = "Codice/0.1 (app de escritura en Android)"

    fun consultar(consulta: String): ResultadoHerramienta {
        if (consulta.isBlank()) return ResultadoHerramienta("Consulta vacía.")
        val busqueda = obtener(
            "https://$idioma.wikipedia.org/w/api.php?action=query&list=search&format=json&utf8=1&srlimit=3&srsearch=" +
                URLEncoder.encode(consulta, "UTF-8"),
        )
        @Suppress("UNCHECKED_CAST")
        val query = (Json.parse(busqueda) as? Map<String, Any?>)?.get("query") as? Map<String, Any?>
        val resultados = query?.objetos("search").orEmpty()
        if (resultados.isEmpty()) return ResultadoHerramienta("Wikipedia no encontró nada para \"$consulta\".")
        val titulo = resultados.first().texto("title")
        val resumen = obtener(
            "https://$idioma.wikipedia.org/api/rest_v1/page/summary/" +
                URLEncoder.encode(titulo.replace(' ', '_'), "UTF-8"),
        )
        @Suppress("UNCHECKED_CAST")
        val m = Json.parse(resumen) as? Map<String, Any?>
        val extracto = m?.texto("extract").orEmpty().ifBlank { "(sin resumen)" }
        val url = "https://$idioma.wikipedia.org/wiki/" + titulo.replace(' ', '_')
        val otros = resultados.drop(1).joinToString { it.texto("title") }
        val texto = buildString {
            append("Wikipedia — ").append(titulo).append(": ").append(extracto.take(1200))
            if (otros.isNotBlank()) append("\nOtros artículos: ").append(otros)
        }
        return ResultadoHerramienta(texto, url)
    }

    private fun obtener(url: String): String {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", agente)
        c.setRequestProperty("Accept", "application/json")
        return try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
