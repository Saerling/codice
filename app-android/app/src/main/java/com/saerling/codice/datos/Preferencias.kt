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
    val tema: String = "vela",
    val fuente: String = "literata",
    val tamano: Float = 16f,
    val interlineado: Float = 1.7f,
    val sangria: Boolean = true,
    val espacioParrafos: Boolean = false,
    val anchoTexto: Int = 640,
    val fuenteInterfaz: String = "geist",
    val idioma: String = "es",
    val corrector: Boolean = true,
    val diccionario: List<String> = emptyList(),
    val cifrado: Boolean = true,
    val respaldoAuto: Boolean = false,
    val carpetaRespaldo: String = "",
    val carpetaSync: String = "",
    val ultimaSync: Long = 0,
    /** Hasta cuándo está al día cada proyecto: si uno falla, los demás siguen y ese no se da por sincronizado. */
    val syncDe: Map<String, Long> = emptyMap(),
    /** La copia en la nube (ver trabajo/CopiaNube.kt): un archivo que se reescribe, o la cuenta de Google. */
    val archivoNube: String = "",
    val ultimaNube: Long = 0,
    /** Por qué falló la última vez; vacío si salió bien. */
    val falloNube: String = "",
    /** Se empezó a escribir y no consta que acabara: se repite cuanto antes. */
    val nubeAMedias: Boolean = false,
    val driveActivo: Boolean = false,
    val ultimaDrive: Long = 0,
    val bienvenidaVista: Boolean = false,
    /** La bienvenida se abrió otra vez desde Ajustes: hay cosas tuyas y no se borra ningún proyecto. */
    val bienvenidaRepetida: Boolean = false,
    val colorDialogos: Boolean = true,
    /** La línea que escribes se queda a la misma altura, como en una máquina de escribir. */
    val maquina: Boolean = false,
    /** Marcar las rayas de diálogo mal puestas. */
    val rayas: Boolean = true,
    val velocidadVoz: Float = 1f,
    /** El archivo del modelo que usa la Musa en este equipo; vacío = el primero que haya. */
    val modelo: String = "",
)

class Preferencias(private val archivo: File) {
    private val _prefs = MutableStateFlow(cargar())
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()
    val actual: Prefs get() = _prefs.value

    private fun cargar(): Prefs {
        @Suppress("UNCHECKED_CAST")
        val m = runCatching { Json.parse(archivo.readText()) as Map<String, Any?> }.getOrNull() ?: return Prefs(bienvenidaVista = false)
        val d = Prefs()
        // Quien tenía el tema y la letra de fábrica pasa una vez a los nuevos; lo que alguien escogió se respeta.
        val antes = m.decimal("diseno").toInt() < 3
        fun fabrica(clave: String, vieja: String, nueva: String) = m.texto(clave, nueva).let { if (antes && it == vieja) nueva else it }
        return Prefs(
            tema = fabrica("tema", "nord", d.tema), fuente = m.texto("fuente", d.fuente),
            tamano = m.decimal("tamano", d.tamano.toDouble()).toFloat(), interlineado = m.decimal("interlineado", d.interlineado.toDouble()).toFloat(),
            sangria = m.logico("sangria", d.sangria), espacioParrafos = m.logico("espacioParrafos"),
            anchoTexto = m.decimal("anchoTexto", 640.0).toInt(), fuenteInterfaz = fabrica("fuenteInterfaz", "inter", d.fuenteInterfaz),
            idioma = m.texto("idioma", d.idioma), corrector = m.logico("corrector", true), diccionario = m.textos("diccionario"),
            cifrado = m.logico("cifrado", true), respaldoAuto = m.logico("respaldoAuto"), carpetaRespaldo = m.texto("carpetaRespaldo"),
            carpetaSync = m.texto("carpetaSync"), ultimaSync = m.decimal("ultimaSync").toLong(),
            syncDe = (m["syncDe"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (v as? Number)?.let { "$k" to it.toLong() } }.toMap(),
            archivoNube = m.texto("archivoNube"), ultimaNube = m.decimal("ultimaNube").toLong(), falloNube = m.texto("falloNube"), nubeAMedias = m.logico("nubeAMedias"), driveActivo = m.logico("driveActivo"), ultimaDrive = m.decimal("ultimaDrive").toLong(),
            bienvenidaVista = m.logico("bienvenidaVista"), bienvenidaRepetida = m.logico("bienvenidaRepetida"), colorDialogos = m.logico("colorDialogos", true),
            maquina = m.logico("maquina"), rayas = m.logico("rayas", true), velocidadVoz = m.decimal("velocidadVoz", 1.0).toFloat().coerceIn(0.5f, 2f),
            modelo = m.texto("modelo"),
        )
    }

    /** Entero o nada: lo cambian varias tareas a la vez (la interfaz, las copias) y no puede quedar a medias. */
    @Synchronized
    fun cambiar(f: (Prefs) -> Prefs) {
        _prefs.update(f)
        val p = _prefs.value
        archivo.parentFile?.mkdirs()
        val tmp = File(archivo.path + ".tmp")
        tmp.writeText(
            Json.stringify(
                mapOf(
                    "diseno" to 3, "tema" to p.tema, "fuente" to p.fuente, "tamano" to p.tamano.toDouble(), "interlineado" to p.interlineado.toDouble(),
                    "sangria" to p.sangria, "espacioParrafos" to p.espacioParrafos, "anchoTexto" to p.anchoTexto,
                    "fuenteInterfaz" to p.fuenteInterfaz, "idioma" to p.idioma, "corrector" to p.corrector, "diccionario" to p.diccionario,
                    "cifrado" to p.cifrado, "respaldoAuto" to p.respaldoAuto, "carpetaRespaldo" to p.carpetaRespaldo,
                    "carpetaSync" to p.carpetaSync, "ultimaSync" to p.ultimaSync, "syncDe" to p.syncDe,
                    "archivoNube" to p.archivoNube, "ultimaNube" to p.ultimaNube, "falloNube" to p.falloNube, "nubeAMedias" to p.nubeAMedias, "driveActivo" to p.driveActivo, "ultimaDrive" to p.ultimaDrive, "bienvenidaVista" to p.bienvenidaVista, "bienvenidaRepetida" to p.bienvenidaRepetida,
                    "colorDialogos" to p.colorDialogos, "maquina" to p.maquina, "rayas" to p.rayas, "velocidadVoz" to p.velocidadVoz.toDouble(), "modelo" to p.modelo,
                ),
                bonito = true,
            ),
        )
        if (!tmp.renameTo(archivo)) { tmp.copyTo(archivo, overwrite = true); tmp.delete() }
    }
}
