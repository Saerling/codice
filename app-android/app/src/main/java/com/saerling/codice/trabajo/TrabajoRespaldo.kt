package com.saerling.codice.trabajo

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Sincronizador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Respaldo automático diario y sincronización por carpeta, en segundo plano. */
class TrabajoRespaldo(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CodiceApp
        val pr = app.preferencias.actual
        runCatching { if (pr.respaldoAuto && pr.carpetaRespaldo.isNotBlank()) Respaldos.respaldarTodo(app) }
        runCatching { if (pr.carpetaSync.isNotBlank()) Respaldos.sincronizar(app) }
        return Result.success()
    }

    companion object {
        private const val NOMBRE = "respaldo-y-sync"
        fun programar(ctx: Context, activo: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (!activo) { wm.cancelUniqueWork(NOMBRE); return }
            wm.enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<TrabajoRespaldo>(6, TimeUnit.HOURS).build())
        }
    }
}

object Respaldos {
    private val cerrojo = Mutex()

    private fun carpeta(ctx: Context, uri: String): DocumentFile? =
        uri.takeIf { it.isNotBlank() }?.let { DocumentFile.fromTreeUri(ctx, Uri.parse(it)) }?.takeIf { it.canWrite() }

    private fun nombreArchivo(titulo: String) = titulo.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifBlank { "proyecto" }

    /** Un .codice por proyecto y día; se guardan los 7 más recientes de cada uno. */
    suspend fun respaldarTodo(app: CodiceApp): Int = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val dir = carpeta(app, app.preferencias.actual.carpetaRespaldo) ?: return@withLock 0
            var n = 0
            for (r in app.biblioteca.lista()) {
                val prefijo = "Codice - ${nombreArchivo(r.titulo)} - "
                val nombre = "$prefijo${LocalDate.now()}.codice"
                dir.findFile(nombre)?.delete()
                val f = dir.createFile("application/zip", nombre) ?: continue
                app.contentResolver.openOutputStream(f.uri)?.use { app.biblioteca.exportarRespaldo(r.id, it) }
                n++
                dir.listFiles().filter { it.name?.startsWith(prefijo) == true }.sortedByDescending { it.name }.drop(7).forEach { it.delete() }
            }
            n
        }
    }

    /**
     * Sincroniza todos los proyectos con la carpeta compartida (Syncthing, Drive para escritorio, una
     * tarjeta SD…): cada proyecto es <id>.codice. Lo que llega se fusiona con lo local; los proyectos
     * que solo están en la carpeta se agregan. Devuelve un resumen para mostrar.
     */
    suspend fun sincronizar(app: CodiceApp): String = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val dir = carpeta(app, app.preferencias.actual.carpetaSync) ?: return@withLock "Elige primero la carpeta de sincronización."
            val ultima = app.preferencias.actual.ultimaSync
            val bib = app.biblioteca
            bib.repo.guardarAhora()
            var traidas = 0; var conflictos = 0; var nuevos = 0
            val locales = bib.lista().map { it.id }.toSet()
            for (id in locales) {
                val remoto = dir.findFile("$id.codice")
                if (remoto != null) {
                    val tmp = File(app.cacheDir, "sync_$id").apply { deleteRecursively() }
                    app.contentResolver.openInputStream(remoto.uri)?.use { Biblioteca.descomprimir(it, tmp, Almacen()) }
                    if (File(tmp, "proyecto.json").exists()) {
                        val local = if (bib.repo.base.name == id) bib.repo else Repositorio(File(bib.carpeta, id), app.alcance, bib.almacen)
                        val r = Sincronizador.fusionar(local, Repositorio(tmp, app.alcance, Almacen()), ultima)
                        traidas += r.escenasDelOtro; conflictos += r.conflictos
                        local.guardarAhora()
                    }
                    tmp.deleteRecursively()
                }
                val destino = remoto ?: dir.createFile("application/zip", "$id.codice") ?: continue
                app.contentResolver.openOutputStream(destino.uri, "wt")?.use { bib.exportarRespaldo(id, it) }
            }
            dir.listFiles().filter { it.name?.endsWith(".codice") == true && it.name?.removeSuffix(".codice") !in locales && it.name?.startsWith("Codice - ") == false }.forEach { f ->
                runCatching { app.contentResolver.openInputStream(f.uri)?.use { bib.importarRespaldo(it, abrirlo = false) }; nuevos++ }
            }
            app.preferencias.cambiar { it.copy(ultimaSync = System.currentTimeMillis()) }
            buildString {
                append("Sincronizado.")
                if (traidas > 0) append(" $traidas escenas actualizadas.")
                if (nuevos > 0) append(" $nuevos proyectos nuevos.")
                if (conflictos > 0) append(" $conflictos conflictos guardados como versión.")
            }
        }
    }
}
