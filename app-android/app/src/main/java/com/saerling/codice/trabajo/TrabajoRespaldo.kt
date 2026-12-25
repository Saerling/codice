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
        runCatching { CopiaNube.siHaceFalta(app, 60) }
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
    /** Con «application/zip» Android le añade .zip al nombre, y entonces nadie vuelve a encontrar el .codice. */
    private const val BINARIO = "application/octet-stream"

    private val cerrojo = Mutex()

    private fun carpeta(ctx: Context, uri: String): DocumentFile? =
        uri.takeIf { it.isNotBlank() }?.let { DocumentFile.fromTreeUri(ctx, Uri.parse(it)) }?.takeIf { it.canWrite() }

    private fun nombreArchivo(titulo: String) = titulo.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifBlank { "proyecto" }

    /** Un .codice por proyecto y día; se guardan los 7 más recientes de cada uno. */
    suspend fun respaldarTodo(app: CodiceApp): Int = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val dir = carpeta(app, app.preferencias.actual.carpetaRespaldo) ?: return@withLock 0
            var n = 0
            val (danados, sanos) = app.biblioteca.lista().partition { it.ilegible }
            val fallidos = danados.map { it.titulo }.toMutableList()
            for (r in sanos) {
                // Con parte del id: dos proyectos que se llaman igual no se pisan ni se borran los respaldos.
                val prefijo = "Codice - ${nombreArchivo(r.titulo)} - ${r.id.take(8)} - "
                val nombre = "$prefijo${LocalDate.now()}.codice"
                // Primero aparte: si algo falla, el respaldo que ya había hoy sigue ahí, y los demás proyectos también se respaldan.
                val tmp = File(app.cacheDir, "respaldo.codice")
                val bien = runCatching {
                    tmp.outputStream().use { app.biblioteca.exportarRespaldo(r.id, it) }
                    dir.findFile("$nombre.nuevo")?.delete()
                    val f = dir.createFile(BINARIO, "$nombre.nuevo") ?: error("no se pudo escribir")
                    try {
                        (app.contentResolver.openOutputStream(f.uri) ?: error("no se pudo escribir")).use { o -> tmp.inputStream().use { it.copyTo(o) } }
                        check(CopiaNube.largo(app, f.uri) == tmp.length()) { "quedó incompleto" }
                    } catch (e: Exception) { f.delete(); throw e }
                    dir.findFile(nombre)?.delete()
                    if (!f.renameTo(nombre)) {
                        // Hay carpetas que no dejan cambiar nombres: se escribe otra vez con el bueno, y solo entonces sobra el apartado.
                        val g = dir.createFile(BINARIO, nombre) ?: error("no se pudo escribir")
                        (app.contentResolver.openOutputStream(g.uri) ?: error("no se pudo escribir")).use { o -> tmp.inputStream().use { it.copyTo(o) } }
                        check(CopiaNube.largo(app, g.uri) == tmp.length()) { "quedó incompleto" }
                        f.delete()
                    }
                }.isSuccess
                tmp.delete()
                if (!bien) { fallidos += r.titulo; continue }
                n++
                dir.listFiles().filter { f -> f.name.let { it != null && it.startsWith(prefijo) && it.endsWith(".codice") } }.sortedByDescending { it.name }.drop(7).forEach { it.delete() }
            }
            if (fallidos.isNotEmpty()) app.avisar("Sin respaldo nuevo, porque tienen textos que no se pueden leer o no hubo espacio: ${fallidos.joinToString()}. Los respaldos anteriores siguen ahí.")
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
            // La hora de empezar: lo que escribas mientras sincroniza cuenta como nuevo la próxima vez.
            val ahora = System.currentTimeMillis()
            val bib = app.biblioteca
            withContext(Dispatchers.Main) { com.saerling.codice.ui.EditorAbierto.guardarTodo() }
            bib.repo.guardarAhora()
            val alDia = HashMap(app.preferencias.actual.syncDe)
            var traidas = 0; var conflictos = 0; var nuevos = 0
            val fallos = ArrayList<String>()

            /** Une el .codice con el proyecto [id] del equipo. */
            fun fusionar(id: String, tmp: File, desde: Long = alDia[id] ?: ultima) {
                val local = if (bib.repo.base.name == id) bib.repo else Repositorio(File(bib.carpeta, id), app.alcance, bib.almacen)
                val r = Sincronizador.fusionar(local, Repositorio(tmp, app.alcance, Almacen()), desde)
                traidas += r.escenasDelOtro; conflictos += r.conflictos
                local.guardarAhora()
            }

            /** Lo abre en una carpeta temporal; null si está dañado o a medio copiar. */
            fun abrir(f: DocumentFile): File? {
                val tmp = File(app.cacheDir, "sync_${System.nanoTime()}")
                val bien = runCatching { app.contentResolver.openInputStream(f.uri)?.use { Biblioteca.descomprimir(it, tmp, Almacen()) } }.isSuccess && File(tmp, "proyecto.json").exists() && !Repositorio(tmp, app.alcance, Almacen()).ilegible
                return if (bien) tmp else { tmp.deleteRecursively(); null }
            }

            for (id in bib.lista().filter { !it.ilegible }.map { it.id }) try {
                var remoto = dir.findFile("$id.codice")
                val salida = File(app.cacheDir, "salida_$id.codice")
                if (remoto != null) {
                    val tmp = abrir(remoto)
                    if (tmp == null) {
                        // Se aparta y se vuelve a escribir desde aquí; el otro equipo conserva lo suyo y lo volverá a dejar.
                        remoto.renameTo("$id.codice.cortado-$ahora")
                        remoto = null
                    } else try { fusionar(id, tmp) } finally { tmp.deleteRecursively() }
                }
                try {
                    salida.outputStream().use { bib.exportarRespaldo(id, it) }
                    // Si no cambió nada no se reescribe: así Syncthing o Drive no ven cambios de mentira.
                    if (remoto != null && contenido(salida.inputStream()) == app.contentResolver.openInputStream(remoto.uri)?.let { contenido(it) }) { alDia[id] = ahora; continue }
                    val destino = remoto ?: dir.createFile(BINARIO, "$id.codice") ?: error("no se pudo escribir en la carpeta")
                    (app.contentResolver.openOutputStream(destino.uri, "wt") ?: error("no se pudo escribir en la carpeta")).use { o -> salida.inputStream().use { it.copyTo(o) } }
                    alDia[id] = ahora
                } finally { salida.delete() }
            } catch (e: Exception) {
                // Se queda con su fecha de antes: la próxima vez se vuelve a comparar desde ahí.
                alDia.putIfAbsent(id, ultima)
                fallos.add("${bib.lista().firstOrNull { it.id == id }?.titulo ?: id} (${e.message ?: "error"})")
            }

            // Lo que hay en la carpeta y no es de un proyecto de este equipo: proyectos nuevos, respaldos o copias en conflicto.
            val locales = bib.lista().map { it.id }.toSet()
            dir.listFiles().filter { f -> f.name.let { it != null && it.endsWith(".codice") && it.removeSuffix(".codice") !in locales && !it.startsWith("Codice - ") } }.forEach { f ->
                val tmp = abrir(f) ?: return@forEach
                try {
                    val id = Repositorio(tmp, app.alcance, Almacen()).actual.id.takeIf { Biblioteca.idValido(it) } ?: return@forEach
                    if (File(bib.carpeta, "$id/proyecto.json").exists()) {
                        // Copia en conflicto (Syncthing) o respaldo viejo: se une una vez y se aparta, sin borrarla.
                        fusionar(id, tmp, desde = 0)
                        f.renameTo("${f.name}.unido")
                    } else {
                        app.contentResolver.openInputStream(f.uri)?.use { bib.importarRespaldo(it, abrirlo = false) }
                        nuevos++
                    }
                } catch (e: Exception) {
                    fallos.add("${f.name} (${e.message ?: "error"})")
                } finally { tmp.deleteRecursively() }
            }
            app.preferencias.cambiar { it.copy(ultimaSync = ahora, syncDe = alDia) }
            buildString {
                append(if (fallos.isEmpty()) "Sincronizado." else "No se pudo sincronizar: ${fallos.joinToString()}.")
                if (traidas > 0) append(" $traidas escenas actualizadas.")
                if (nuevos > 0) append(" $nuevos proyectos nuevos.")
                if (conflictos > 0) append(" $conflictos conflictos guardados como versión.")
            }
        }
    }

    /** Nombre y suma de cada archivo del .codice (las fechas del ZIP cambian siempre). */
    private fun contenido(s: java.io.InputStream): Map<String, Long> = java.util.zip.ZipInputStream(s).use { z ->
        generateSequence { z.nextEntry }.associate { e -> e.name to java.util.zip.CRC32().apply { update(z.readBytes()) }.value }
    }
}
