package com.saerling.codice.ia

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ModelInfo
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface EstadoMotor {
    data object Apagado : EstadoMotor
    data object Cargando : EstadoMotor
    data class Listo(val archivo: String, val backend: String) : EstadoMotor
    data class Error(val mensaje: String) : EstadoMotor
}

/**
 * El mismo motor que en el celular (LiteRT-LM) y los mismos modelos .litertlm, en la versión para Linux.
 * Además lee imágenes: así la Musa reconoce lo que escribes a mano (ver PanelEscrituraMano).
 */
@OptIn(ExperimentalApi::class)
class MotorLocal(private val ctx: Context) : GeneradorTexto {

    private val _estado = MutableStateFlow<EstadoMotor>(EstadoMotor.Apagado)
    val estado: StateFlow<EstadoMotor> = _estado.asStateFlow()

    private var engine: Engine? = null
    private var conVision = false
    private var sabePensar = false
    /** Ya respondió bien con GPU desde que se cargó. */
    private var gpuProbada = false
    @Volatile private var probandoDesde = 0L
    private var ultimaCarga: Triple<File, Boolean, Int>? = null
    private val cerrojo = Mutex()

    // Un controlador de vídeo malo puede cerrar la app de golpe. Si pasó en el último intento con GPU, se usa CPU.
    private val marcaGpu = File(ctx.filesDir, "gpu.probando")
    /** Al volver a encender «Usar GPU»: se intenta otra vez. */
    fun olvidarCaidasGpu() { marcaGpu.delete() }

    override val listo: Boolean get() = engine != null

    /** Intenta con GPU y, si falla, con CPU. Tarda unos segundos: siempre fuera del hilo principal. */
    suspend fun cargar(archivo: File, gpu: Boolean, maxTokens: Int) = withContext(Dispatchers.IO) {
        cerrojo.withLock { abrir(archivo, gpu, maxTokens, vision = false) }
    }

    private fun abrir(archivo: File, gpu: Boolean, maxTokens: Int, vision: Boolean) {
        runCatching { engine?.close() }
        engine = null
        gpuProbada = false
        _estado.value = EstadoMotor.Cargando
        var ultimoError: Throwable? = null
        // Con el borrador rápido si el modelo lo trae y, si así no abre, sin él: un modelo que servía sigue sirviendo.
        val rapido = borrador?.let { conBorrador(archivo, it) }
        for ((backend, adelanto) in (if (gpu && !marcaGpu.exists()) listOf("GPU", "CPU") else listOf("CPU")).flatMap { b -> listOf(rapido, null).distinct().map { b to it } }) {
            try {
                if (backend == "GPU") marcaGpu.createNewFile()
                val nuevo = Engine(
                    EngineConfig(
                        modelPath = archivo.absolutePath,
                        backend = if (backend == "GPU") Backend.GPU() else Backend.CPU(),
                        visionBackend = if (vision) Backend.CPU() else null,
                        cacheDir = ctx.cacheDir.path,
                        maxNumTokens = maxTokens,
                        speculativeDecodingConfig = adelanto,
                    ),
                )
                nuevo.initialize()
                engine = nuevo
                conVision = vision
                sabePensar = piensa(archivo)
                ultimaCarga = Triple(archivo, gpu, maxTokens)
                _estado.value = EstadoMotor.Listo(archivo.name, backend)
                return
            } catch (t: Throwable) {
                ultimoError = t
            } finally {
                if (backend == "GPU") marcaGpu.delete()
            }
        }
        _estado.value = EstadoMotor.Error(ultimoError?.message ?: "No se pudo cargar el modelo")
    }

    /**
     * Gemma 4 trae dentro un borrador que adelanta palabras y el modelo grande las aprueba: escribe lo mismo, más rápido.
     * Solo se pide si el archivo lo trae; si no, el motor no abriría.
     */
    private fun conBorrador(archivo: File, modo: SpeculativeDecodingMode): SpeculativeDecodingConfig? = runCatching {
        ModelInfo.from(archivo.absolutePath).use { if ((it as? ModelInfo.Llm)?.hasSpeculativeDecodingSupport() == true) SpeculativeDecodingConfig(modo) else null }
    }.getOrNull()

    /** Para comparar en las pruebas; la app usa siempre el de fábrica. */
    internal var borrador: SpeculativeDecodingMode? = SpeculativeDecodingMode.ADAPTIVE

    override suspend fun generar(
        sistema: String,
        prompt: String,
        temperatura: Double,
        alAvanzar: ((String) -> Unit)?,
    ): String = withContext(Dispatchers.IO) {
        cerrojo.withLock { conversar(sistema, Contents.of(prompt), temperatura, alAvanzar) }
    }

    override suspend fun razonar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String = withContext(Dispatchers.IO) {
        cerrojo.withLock { conversar(sistema, Contents.of(prompt), temperatura, alAvanzar, pensando = true) }
    }

    /** Lee un trazo a mano (PNG, negro sobre blanco) y devuelve el texto. */
    suspend fun leerImagen(png: ByteArray): String = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val (archivo, gpu, tokens) = ultimaCarga ?: throw IllegalStateException("La Musa no está cargada")
            if (!conVision) abrir(archivo, gpu, tokens, vision = true)
            conversar(
                "Transcribes escritura a mano en español. Respondes solo con el texto de la imagen, con sus tildes y signos, sin comillas ni explicaciones.",
                Contents.of(listOf(Content.ImageBytes(png), Content.Text("¿Qué texto está escrito a mano aquí?"))),
                0.0, null,
            ).trim().trim('"', '«', '»')
        }
    }

    private suspend fun conversar(sistema: String, contenido: Contents, temperatura: Double, alAvanzar: ((String) -> Unit)?, pensando: Boolean = false): String {
        val motor = engine ?: throw IllegalStateException("La Musa no está cargada")
        val config = ConversationConfig(
            systemInstruction = Contents.of(sistema),
            // Con ideas u opiniones, preguntar otra vez da otra respuesta; al analizar, la misma escena da siempre lo mismo.
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperatura, seed = if (temperatura > 0.25) kotlin.random.Random.nextInt(1, Int.MAX_VALUE) else 0),
            thinkingConfig = if (pensando && sabePensar) ThinkingConfig(true, PIENSA) else null,
        )
        // La primera respuesta con GPU también puede cerrar la app o fallar: cuenta igual que la carga.
        val probando = !gpuProbada && (_estado.value as? EstadoMotor.Listo)?.backend == "GPU"
        if (probando) { probandoDesde = System.nanoTime(); marcaGpu.createNewFile() }
        var falloGpu = false
        try {
            val r = motor.createConversation(config).use { conversacion ->
                val sb = StringBuilder()
                conversacion.sendMessageAsync(contenido).collect { trozo ->
                    sb.append(trozo.toString())
                    alAvanzar?.invoke(sb.toString())
                }
                sb.toString()
            }
            if (probando) gpuProbada = true
            return r
        } catch (t: Throwable) {
            if (probando && t !is kotlinx.coroutines.CancellationException) {
                falloGpu = true
                runCatching { engine?.close() }
                engine = null
                _estado.value = EstadoMotor.Error("La GPU no pudo responder. Vuelve a intentarlo: ahora irá con CPU.")
            }
            throw t
        } finally {
            if (probando) { probandoDesde = 0L; if (!falloGpu) marcaGpu.delete() }
        }
    }

    fun liberar() {
        // Cerrar Códice a media respuesta no es un fallo de la GPU, salvo que lleve minutos sin responder.
        val desde = probandoDesde
        if (desde != 0L && System.nanoTime() - desde < 120_000_000_000L) marcaGpu.delete()
        runCatching { engine?.close() }
        engine = null
        conVision = false
        _estado.value = EstadoMotor.Apagado
    }

    private fun piensa(archivo: File): Boolean = runCatching { ModelInfo.from(archivo.absolutePath).use { (it as? ModelInfo.Llm)?.supportsThinking() == true } }.getOrDefault(false)

    private companion object {
        /** Cuántos pedacitos de palabra puede gastar pensando: con esto alcanza para comprobar un viaje o una cuenta. */
        const val PIENSA = 600
    }
}
