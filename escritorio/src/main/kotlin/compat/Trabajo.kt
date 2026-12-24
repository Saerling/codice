@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.work

import android.content.Context
import com.saerling.codice.escritorio.Energia
import com.saerling.codice.escritorio.Rutas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class WorkerParameters

abstract class CoroutineWorker(ctx: Context, params: WorkerParameters) {
    val applicationContext: Context = ctx.applicationContext
    abstract suspend fun doWork(): Result

    class Result private constructor(val repetir: Boolean) {
        companion object {
            fun success() = Result(false)
            fun retry() = Result(true)
        }
    }
}

class Constraints(val cargando: Boolean, val bateriaNoBaja: Boolean) {
    class Builder {
        private var cargando = false
        private var noBaja = false
        fun setRequiresCharging(v: Boolean) = apply { cargando = v }
        fun setRequiresBatteryNotLow(v: Boolean) = apply { noBaja = v }
        fun build() = Constraints(cargando, noBaja)
    }
}

enum class ExistingPeriodicWorkPolicy { KEEP }

class PeriodicWorkRequest(val clase: Class<out CoroutineWorker>, val cadaMs: Long, val condiciones: Constraints?)

class ConstructorTrabajo(private val clase: Class<out CoroutineWorker>, private val cadaMs: Long) {
    private var condiciones: Constraints? = null
    fun setConstraints(c: Constraints) = apply { condiciones = c }
    fun build() = PeriodicWorkRequest(clase, cadaMs, condiciones)
}

inline fun <reified T : CoroutineWorker> PeriodicWorkRequestBuilder(cada: Long, unidad: TimeUnit) = ConstructorTrabajo(T::class.java, unidad.toMillis(cada))

/**
 * Tareas periódicas mientras Códice está abierto. Recuerda cuándo corrió cada una, así que si cierras
 * la app la tarea sale al volver a abrirla, no se pierde.
 */
class WorkManager private constructor(private val ctx: Context) {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val trabajos = ConcurrentHashMap<String, Job>()
    private val archivo get() = File(Rutas.datos, "tareas.properties")

    @Synchronized private fun ultima(nombre: String): Long =
        Properties().apply { if (archivo.exists()) archivo.inputStream().use { load(it) } }.getProperty(nombre)?.toLongOrNull() ?: 0

    @Synchronized private fun anotar(nombre: String) {
        val p = Properties().apply { if (archivo.exists()) archivo.inputStream().use { load(it) } }
        p.setProperty(nombre, System.currentTimeMillis().toString())
        archivo.outputStream().use { p.store(it, null) }
    }

    fun enqueueUniquePeriodicWork(nombre: String, politica: ExistingPeriodicWorkPolicy, r: PeriodicWorkRequest) {
        if (trabajos[nombre]?.isActive == true) return
        trabajos[nombre] = alcance.launch {
            delay(3 * 60_000L) // deja abrir la app tranquila
            while (isActive) {
                val c = r.condiciones
                val toca = System.currentTimeMillis() - ultima(nombre) >= r.cadaMs
                val puede = c == null || ((!c.cargando || Energia.enchufado()) && (!c.bateriaNoBaja || Energia.bateria() > 20))
                if (toca && puede) {
                    val fin = runCatching { r.clase.getConstructor(Context::class.java, WorkerParameters::class.java).newInstance(ctx, WorkerParameters()).doWork() }.getOrNull()
                    if (fin?.repetir == false) anotar(nombre) else delay(10 * 60_000L)
                }
                delay(60_000L)
            }
        }
    }

    fun cancelUniqueWork(nombre: String) { trabajos.remove(nombre)?.cancel() }

    companion object {
        private var unico: WorkManager? = null
        @Synchronized fun getInstance(ctx: Context): WorkManager = unico ?: WorkManager(ctx.applicationContext).also { unico = it }
    }
}
