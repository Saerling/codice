package com.saerling.codice.ia

import android.content.Context
import com.google.ai.edge.litertlm.Backend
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
 * Corre el modelo (.litertlm) en el teléfono con LiteRT-LM.
 * Cada tarea abre una conversación nueva y sin historial: los prompts de la Musa
 * llevan todo el contexto que necesitan, igual que en el entrenamiento.
 */
@OptIn(ExperimentalApi::class)
class MotorLocal(private val ctx: Context) : GeneradorTexto {

    private val _estado = MutableStateFlow<EstadoMotor>(EstadoMotor.Apagado)
    val estado: StateFlow<EstadoMotor> = _estado.asStateFlow()

    private var engine: Engine? = null
    private var sabePensar = false
    private val cerrojo = Mutex()

    // Un controlador de GPU malo puede cerrar la app de golpe, sin error que atrapar. A la segunda seguida, se usa CPU una semana.
    private val marcaGpu = File(ctx.filesDir, "gpu.probando")
    private fun caidasGpu(): Int =
        if (System.currentTimeMillis() - marcaGpu.lastModified() > 7 * 86_400_000L) 0 else runCatching { marcaGpu.readText().trim().toInt() }.getOrDefault(0)

    private fun anotarGpu(n: Int) { runCatching { if (n > 0) marcaGpu.writeText("$n") else marcaGpu.delete() } }
    /** Ya respondió bien con GPU desde que se cargó. */
    private var gpuProbada = false
    /** Al volver a encender «Usar GPU»: se intenta otra vez desde cero. */
    fun olvidarCaidasGpu() = anotarGpu(0)

    override val listo: Boolean get() = engine != null

    /** Intenta con GPU y, si falla, con CPU. Tarda unos segundos: siempre fuera del hilo principal. */
    suspend fun cargar(archivo: File, gpu: Boolean, maxTokens: Int) = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            runCatching { engine?.close() }
            engine = null
            _estado.value = EstadoMotor.Cargando
            var ultimoError: Throwable? = null
            val caidas = caidasGpu()
            gpuProbada = false
            // Con el borrador rápido si el modelo lo trae y, si así no abre, sin él: un modelo que servía sigue sirviendo.
            val rapido = conBorrador(archivo)
            for ((backend, adelanto) in (if (gpu && caidas < 2) listOf("GPU", "CPU") else listOf("CPU")).flatMap { b -> listOf(rapido, null).distinct().map { b to it } }) {
                try {
                    if (backend == "GPU") anotarGpu(caidas + 1)
                    val config = EngineConfig(
                        modelPath = archivo.absolutePath,
                        backend = if (backend == "GPU") Backend.GPU() else Backend.CPU(),
                        cacheDir = ctx.cacheDir.path,
                        maxNumTokens = maxTokens,
                        speculativeDecodingConfig = adelanto,
                    )
                    val nuevo = Engine(config)
                    nuevo.initialize()
                    engine = nuevo
                    sabePensar = piensa(archivo)
                    _estado.value = EstadoMotor.Listo(archivo.name, backend)
                    return@withLock
                } catch (t: Throwable) {
                    ultimoError = t
                } finally {
                    if (backend == "GPU") anotarGpu(caidas)
                }
            }
            _estado.value = EstadoMotor.Error(ultimoError?.message ?: "No se pudo cargar el modelo")
        }
    }

    /**
     * Gemma 4 trae dentro un borrador que adelanta palabras y el modelo grande las aprueba: escribe lo mismo, más rápido.
     * Solo se pide si el archivo lo trae; si no, el motor no abriría.
     */
    private fun conBorrador(archivo: File): SpeculativeDecodingConfig? = runCatching {
        ModelInfo.from(archivo.absolutePath).use { if ((it as? ModelInfo.Llm)?.hasSpeculativeDecodingSupport() == true) SpeculativeDecodingConfig(SpeculativeDecodingMode.ADAPTIVE) else null }
    }.getOrNull()

    override suspend fun generar(
        sistema: String,
        prompt: String,
        temperatura: Double,
        alAvanzar: ((String) -> Unit)?,
    ): String = conversar(sistema, prompt, temperatura, alAvanzar, false)

    override suspend fun razonar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String =
        conversar(sistema, prompt, temperatura, alAvanzar, true)

    private suspend fun conversar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?, pensando: Boolean): String = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val motor = engine ?: throw IllegalStateException("La Musa no está cargada")
            val config = ConversationConfig(
                systemInstruction = Contents.of(sistema),
                // Con ideas u opiniones, preguntar otra vez da otra respuesta; al analizar, la misma escena da siempre lo mismo.
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperatura, seed = if (temperatura > 0.25) kotlin.random.Random.nextInt(1, Int.MAX_VALUE) else 0),
                thinkingConfig = if (pensando && sabePensar) ThinkingConfig(true, PIENSA) else null,
            )
            // La primera respuesta con GPU también puede cerrar la app: cuenta igual que la carga.
            val probando = !gpuProbada && (_estado.value as? EstadoMotor.Listo)?.backend == "GPU"
            val caidas = if (probando) caidasGpu() else 0
            if (probando) anotarGpu(caidas + 1)
            var bien = false
            var conCpu = false
            try {
                motor.createConversation(config).use { conversacion ->
                    val sb = StringBuilder()
                    conversacion.sendMessageAsync(prompt).collect { trozo ->
                        sb.append(trozo.toString())
                        alAvanzar?.invoke(sb.toString())
                    }
                    bien = true
                    sb.toString()
                }
            } catch (t: Throwable) {
                // Cargó con GPU pero no sabe responder: se suelta, y la próxima vez carga con CPU.
                if (probando && t !is kotlinx.coroutines.CancellationException) {
                    conCpu = true
                    runCatching { engine?.close() }
                    engine = null
                    _estado.value = EstadoMotor.Error("La GPU no pudo responder. Vuelve a intentarlo: ahora irá con CPU.")
                }
                throw t
            } finally {
                if (probando) { anotarGpu(if (bien) 0 else if (conCpu) 2 else caidas); gpuProbada = bien }
            }
        }
    }

    fun liberar() {
        runCatching { engine?.close() }
        engine = null
        _estado.value = EstadoMotor.Apagado
    }

    private fun piensa(archivo: File): Boolean = runCatching { ModelInfo.from(archivo.absolutePath).use { (it as? ModelInfo.Llm)?.supportsThinking() == true } }.getOrDefault(false)

    private companion object {
        /** Cuántos pedacitos de palabra puede gastar pensando: con esto alcanza para comprobar un viaje o una cuenta. */
        const val PIENSA = 600
    }
}
