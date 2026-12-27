package com.saerling.codice

import android.app.Application
import android.widget.Toast
import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.CifradorKeystore
import com.saerling.codice.datos.Posiciones
import com.saerling.codice.datos.Preferencias
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.ia.EstadoMotor
import com.saerling.codice.ia.GestorModelo
import com.saerling.codice.ia.MotorLocal
import com.saerling.codice.ia.Musa
import com.saerling.codice.ia.Prompts
import com.saerling.codice.trabajo.CopiaNube
import com.saerling.codice.trabajo.TrabajoMusa
import com.saerling.codice.trabajo.TrabajoRespaldo
import com.saerling.codice.util.Idioma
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Une las piezas: proyectos, preferencias, motor del modelo, Musa y trabajo en segundo plano. */
open class CodiceApp : Application() {

    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var preferencias: Preferencias
        private set
    /** Dónde ibas en cada escena, en este equipo. */
    lateinit var posiciones: Posiciones
        private set
    lateinit var almacen: Almacen
        private set
    lateinit var biblioteca: Biblioteca
        private set
    /** El proyecto abierto. Cambia al elegir otro en la biblioteca. */
    val repo: Repositorio get() = biblioteca.repo
    lateinit var motor: MotorLocal
        private set
    lateinit var modelos: GestorModelo
        private set
    lateinit var musa: Musa
        private set

    /** La clave, aunque el cifrado esté apagado: puede quedar algo cifrado de antes. */
    private val llave by lazy { runCatching { CifradorKeystore(::hayCifrados) }.getOrNull() }

    private fun hayCifrados() = listOf("proyectos", "papelera_proyectos").any { c -> File(filesDir, c).walkTopDown().any { it.isFile && (it.extension == "json" || it.extension == "md") && Almacen().estaCifrado(it) } }

    override fun onCreate() {
        super.onCreate()
        preferencias = Preferencias(File(filesDir, "preferencias.json"))
        Idioma.cargar(this, preferencias.actual.idioma)
        posiciones = Posiciones(File(filesDir, "posiciones.json"))
        almacen = Almacen(if (preferencias.actual.cifrado) runCatching { CifradorKeystore(::hayCifrados) }.getOrNull() else null) { llave }
        biblioteca = Biblioteca(filesDir, alcance, almacen)
        motor = MotorLocal(this)
        // El modelo que acabas de bajar o importar es el que quieres usar.
        modelos = GestorModelo(this, alcance) { f -> preferencias.cambiar { it.copy(modelo = f.name) } }
        musa = Musa({ biblioteca.repo }, motor, Prompts { nombre -> assets.open("prompts/$nombre").bufferedReader().use { it.readText() } })
        CopiaNube.limpiar(this)
        // Una copia que se cortó a medias se repite al abrir.
        if (preferencias.actual.nubeAMedias) alcance.launch { CopiaNube.siHaceFalta(this@CodiceApp, 60) }
        TrabajoMusa.programar(this)
        TrabajoRespaldo.programar(this, preferencias.actual.respaldoAuto || preferencias.actual.carpetaSync.isNotBlank() || CopiaNube.activa(this))
    }

    private val cambioCifrado = Mutex()

    /** Activa o quita el cifrado y reescribe todos los proyectos con el modo nuevo. */
    fun cambiarCifrado(activo: Boolean) {
        alcance.launch(Dispatchers.IO) { cambioCifrado.withLock {
            repo.guardarAhora()
            almacen.cifrador = if (activo) CifradorKeystore() else null
            preferencias.cambiar { it.copy(cifrado = activo) }
            val ilegibles = listOf(biblioteca.carpeta, biblioteca.carpetaPapelera).sumOf { almacen.recifrar(it) }
            avisar(if (ilegibles > 0) "Quedaron $ilegibles archivos sin convertir; no se tocaron." else if (activo) "Tus textos ahora se guardan cifrados." else "Cifrado desactivado.")
        } }
    }

    /**
     * Carga el modelo si hace falta: el que escogiste, y si ese no abre, otro de los que ya tienes.
     * Devuelve false si no hay ningún .litertlm que sirva.
     */
    suspend fun asegurarMotor(archivo: File? = null): Boolean {
        modelos.refrescar()
        val hay = modelos.modelos.value
        val elegido = archivo ?: hay.firstOrNull { it.name == preferencias.actual.modelo } ?: hay.firstOrNull()
        if (archivo == null && motor.listo && (elegido == null || (motor.estado.value as? EstadoMotor.Listo)?.archivo == elegido.name)) return true
        if (elegido == null) return false
        val aj = repo.actual.ajustes
        motor.cargar(elegido, aj.gpu, aj.maxTokens)
        if (motor.estado.value is EstadoMotor.Listo) {
            if (archivo != null) preferencias.cambiar { it.copy(modelo = archivo.name) }
            return true
        }
        if (archivo != null) return false
        for (otro in hay.filter { it.name != elegido.name }) {
            motor.cargar(otro, aj.gpu, aj.maxTokens)
            if (motor.estado.value !is EstadoMotor.Listo) continue
            preferencias.cambiar { it.copy(modelo = otro.name) }
            avisar("No pude abrir ${elegido.name.removeSuffix(".litertlm")}: uso ${otro.name.removeSuffix(".litertlm")}.")
            return true
        }
        return false
    }

    /** Ejecuta una tarea de la Musa desde la interfaz, avisando si falta el modelo o algo falla. */
    fun conMusa(tarea: suspend () -> String?) {
        alcance.launch {
            val mensaje = try {
                if (repo.actual.ajustes.iaApagada) "La IA está apagada en este proyecto (Ajustes › IA)."
                else if (!asegurarMotor()) "Primero descarga o importa un modelo en Musa › Modelo."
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
        _resultadoSprint.value = Idioma.t("Sprint terminado: +{} palabras.").replace("{}", "${(repo.actual.palabrasHoy() - s.palabrasInicio).coerceAtLeast(0)}")
        trabajoSprint?.cancel()
    }

    suspend fun avisar(texto: String) = withContext(Dispatchers.Main) {
        Toast.makeText(this@CodiceApp, Idioma.t(texto), Toast.LENGTH_LONG).show()
    }

    fun avisarYa(texto: String) {
        alcance.launch { avisar(texto) }
    }
}
