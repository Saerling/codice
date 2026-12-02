package com.saerling.codice

import android.app.Application
import android.widget.Toast
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.ia.EstadoMotor
import com.saerling.codice.ia.GestorModelo
import com.saerling.codice.ia.MotorLocal
import com.saerling.codice.ia.Musa
import com.saerling.codice.ia.Prompts
import com.saerling.codice.trabajo.TrabajoMusa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Une las piezas: datos, motor del modelo, Musa y trabajo en segundo plano. */
class CodiceApp : Application() {

    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var repo: Repositorio
        private set
    lateinit var motor: MotorLocal
        private set
    lateinit var modelos: GestorModelo
        private set
    lateinit var musa: Musa
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repositorio(File(filesDir, "proyecto"), alcance)
        motor = MotorLocal(this)
        modelos = GestorModelo(this, alcance)
        musa = Musa(repo, motor, Prompts { nombre -> assets.open("prompts/$nombre").bufferedReader().use { it.readText() } })
        TrabajoMusa.programar(this)
    }

    /** Carga el modelo si hace falta. Devuelve false si no hay ningún .litertlm. */
    suspend fun asegurarMotor(archivo: File? = null): Boolean {
        if (archivo == null && motor.listo) return true
        modelos.refrescar()
        val elegido = archivo ?: modelos.modelos.value.firstOrNull() ?: return false
        val aj = repo.actual.ajustes
        motor.cargar(elegido, aj.gpu, aj.maxTokens)
        return motor.estado.value is EstadoMotor.Listo
    }

    /** Ejecuta una tarea de la Musa desde la interfaz, avisando si falta el modelo o algo falla. */
    fun conMusa(tarea: suspend () -> String?) {
        alcance.launch {
            val mensaje = try {
                if (!asegurarMotor()) "Primero descarga o importa un modelo en Musa › Modelo."
                else tarea()
            } catch (e: Exception) {
                "La Musa tuvo un problema: ${e.message}"
            }
            if (mensaje != null) avisar(mensaje)
        }
    }

    // ---------------- Sprints de escritura ----------------

    data class Sprint(val restante: Int, val total: Int, val palabrasInicio: Int, val fijado: Boolean)

    private val _sprint = MutableStateFlow<Sprint?>(null)
    val sprint: StateFlow<Sprint?> = _sprint.asStateFlow()
    private val _resultadoSprint = MutableStateFlow<String?>(null)
    val resultadoSprint: StateFlow<String?> = _resultadoSprint.asStateFlow()
    private var trabajoSprint: Job? = null

    fun empezarSprint(minutos: Int, fijar: Boolean) {
        trabajoSprint?.cancel()
        _resultadoSprint.value = null
        _sprint.value = Sprint(minutos * 60, minutos * 60, repo.actual.palabrasHoy(), fijar)
        trabajoSprint = alcance.launch {
            while ((_sprint.value?.restante ?: 0) > 0) {
                delay(1000)
                _sprint.update { s -> s?.copy(restante = s.restante - 1) }
            }
            terminarSprint()
        }
    }

    fun terminarSprint() {
        val s = _sprint.value ?: return
        _sprint.value = null
        repo.guardarAhora()
        _resultadoSprint.value = "Sprint terminado: +${(repo.actual.palabrasHoy() - s.palabrasInicio).coerceAtLeast(0)} palabras."
        trabajoSprint?.cancel()
    }

    suspend fun avisar(texto: String) = withContext(Dispatchers.Main) {
        Toast.makeText(this@CodiceApp, texto, Toast.LENGTH_LONG).show()
    }
}
