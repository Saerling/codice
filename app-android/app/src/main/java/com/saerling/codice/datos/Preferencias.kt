package com.saerling.codice.datos

import com.saerling.codice.util.Json
import com.saerling.codice.util.decimal
import com.saerling.codice.util.logico
import com.saerling.codice.util.texto
import com.saerling.codice.util.textos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/** Preferencias del dispositivo (valen para todos los proyectos). */
data class Prefs(
    val tema: String = "nord",
    val fuente: String = "literata",
    val tamano: Float = 16f,
    val interlineado: Float = 1.7f,
    val sangria: Boolean = true,
    val espacioParrafos: Boolean = false,
    val anchoTexto: Int = 640,
    val fuenteInterfaz: String = "inter",
    val idioma: String = "es",
    val corrector: Boolean = true,
    val diccionario: List<String> = emptyList(),
    val cifrado: Boolean = true,
    val respaldoAuto: Boolean = false,
    val carpetaRespaldo: String = "",
    val carpetaSync: String = "",
    val ultimaSync: Long = 0,
    val bienvenidaVista: Boolean = false,
    val colorDialogos: Boolean = true,
)

class Preferencias(private val archivo: File) {
    private val _prefs = MutableStateFlow(cargar())
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()
    val actual: Prefs get() = _prefs.value

    private fun cargar(): Prefs {
        @Suppress("UNCHECKED_CAST")
        val m = runCatching { Json.parse(archivo.readText()) as Map<String, Any?> }.getOrNull() ?: return Prefs(bienvenidaVista = false)
        val d = Prefs()
        return Prefs(
            tema = m.texto("tema", d.tema), fuente = m.texto("fuente", d.fuente),
            tamano = m.decimal("tamano", d.tamano.toDouble()).toFloat(), interlineado = m.decimal("interlineado", d.interlineado.toDouble()).toFloat(),
            sangria = m.logico("sangria", d.sangria), espacioParrafos = m.logico("espacioParrafos"),
            anchoTexto = m.decimal("anchoTexto", 640.0).toInt(), fuenteInterfaz = m.texto("fuenteInterfaz", d.fuenteInterfaz),
            idioma = m.texto("idioma", d.idioma), corrector = m.logico("corrector", true), diccionario = m.textos("diccionario"),
            cifrado = m.logico("cifrado", true), respaldoAuto = m.logico("respaldoAuto"), carpetaRespaldo = m.texto("carpetaRespaldo"),
            carpetaSync = m.texto("carpetaSync"), ultimaSync = m.decimal("ultimaSync").toLong(),
            bienvenidaVista = m.logico("bienvenidaVista"), colorDialogos = m.logico("colorDialogos", true),
        )
    }

    fun cambiar(f: (Prefs) -> Prefs) {
        _prefs.update(f)
        val p = _prefs.value
        archivo.parentFile?.mkdirs()
        archivo.writeText(
            Json.stringify(
                mapOf(
                    "tema" to p.tema, "fuente" to p.fuente, "tamano" to p.tamano.toDouble(), "interlineado" to p.interlineado.toDouble(),
                    "sangria" to p.sangria, "espacioParrafos" to p.espacioParrafos, "anchoTexto" to p.anchoTexto,
                    "fuenteInterfaz" to p.fuenteInterfaz, "idioma" to p.idioma, "corrector" to p.corrector, "diccionario" to p.diccionario,
                    "cifrado" to p.cifrado, "respaldoAuto" to p.respaldoAuto, "carpetaRespaldo" to p.carpetaRespaldo,
                    "carpetaSync" to p.carpetaSync, "ultimaSync" to p.ultimaSync, "bienvenidaVista" to p.bienvenidaVista,
                    "colorDialogos" to p.colorDialogos,
                ),
                bonito = true,
            ),
        )
    }
}
