package com.saerling.codice.trabajo

import android.content.Context
import android.net.Uri
import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.Drive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * La copia en la nube, de dos maneras:
 *  - un solo archivo en tu Drive (o donde lo pongas) que eliges una vez con el selector del sistema y se reescribe solo;
 *  - tu cuenta de Google directamente: una copia por proyecto y día, las 7 últimas, en una carpeta «Códice».
 */
object CopiaNube {
    private val cerrojo = Mutex()

    private fun hayCambios(app: CodiceApp, desde: Long) = app.biblioteca.lista().any { !it.ilegible && it.modificado > desde }

    fun activa(app: CodiceApp) = app.preferencias.actual.let { it.archivoNube.isNotBlank() || it.driveActivo }

    /** Lo que toque, si algo cambió desde la última vez. Para el trabajo de fondo y al salir de la app. */
    suspend fun siHaceFalta(app: CodiceApp, minutos: Int) {
        val p = app.preferencias.actual
        val ahora = System.currentTimeMillis()
        if (p.archivoNube.isNotBlank() && ahora - p.ultimaNube > minutos * 60_000L && hayCambios(app, p.ultimaNube)) runCatching { archivo(app) }
        if (p.driveActivo && ahora - p.ultimaDrive > minutos * 60_000L && hayCambios(app, p.ultimaDrive)) runCatching { drive(app) }
    }

    /** Lo que de verdad quedó escrito, leyéndolo otra vez. */
    fun largo(ctx: Context, uri: Uri): Long = ctx.contentResolver.openInputStream(uri)?.use { i ->
        val b = ByteArray(65536); var t = 0L
        while (true) { val r = i.read(b); if (r < 0) break; t += r }
        t
    } ?: -1

    /** Reescribe el archivo elegido y lo vuelve a leer para comprobar que quedó entero. Devuelve qué decir. */
    suspend fun archivo(app: CodiceApp): String = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val uri = app.preferencias.actual.archivoNube.takeIf { it.isNotBlank() }?.let { Uri.parse(it) } ?: return@withLock "Elige primero dónde guardarla."
            val ahora = System.currentTimeMillis()
            val tmp = File(app.cacheDir, "copia_$ahora.codice")
            try {
                val n = tmp.outputStream().use { app.biblioteca.exportarTodo(it) }
                (app.contentResolver.openOutputStream(uri, "wt") ?: error("no se pudo abrir el archivo")).use { o -> tmp.inputStream().use { it.copyTo(o) } }
                check(largo(app, uri) == tmp.length()) { "la copia quedó incompleta" }
                app.preferencias.cambiar { it.copy(ultimaNube = ahora) }
                if (n == 1) "Copia al día: 1 proyecto." else "Copia al día: $n proyectos."
            } catch (e: SecurityException) {
                app.preferencias.cambiar { it.copy(archivoNube = "") }
                "Se perdió el permiso para escribir esa copia. Elige otra vez dónde guardarla."
            } catch (e: Exception) {
                "No se pudo copiar: ${e.message}"
            } finally { tmp.delete() }
        }
    }

    /** Una copia de hoy por proyecto en la cuenta de Google; se guardan los 7 días más recientes de cada uno. */
    suspend fun drive(app: CodiceApp, d: Drive = Drive { CuentaGoogle.token(app) }): String = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val ahora = System.currentTimeMillis()
            val hoy = LocalDate.now().toString()
            val tmp = File(app.cacheDir, "drive_$ahora.codice")
            try {
                val hay = d.listar()
                val desde = app.preferencias.actual.ultimaDrive
                var n = 0
                for (r in app.biblioteca.lista().filter { !it.ilegible }) {
                    val suyas = hay.filter { it.proyecto == r.id }.sortedByDescending { it.dia }
                    if (suyas.isNotEmpty() && r.modificado <= desde) continue
                    tmp.outputStream().use { app.biblioteca.exportarRespaldo(r.id, it) }
                    d.subir(tmp, "${r.titulo} · $hoy.codice", r.id, hoy, suyas.firstOrNull { it.dia == hoy }?.id.orEmpty())
                    n++
                    // Se borran las viejas solo cuando la nueva ya está arriba.
                    suyas.filter { it.dia != hoy }.drop(6).forEach { d.borrar(it.id) }
                }
                app.preferencias.cambiar { it.copy(ultimaDrive = ahora) }
                if (n == 0) "Drive ya estaba al día." else if (n == 1) "1 proyecto copiado en tu Drive." else "$n proyectos copiados en tu Drive."
            } catch (e: Exception) {
                "No se pudo copiar en Drive: ${e.message}"
            } finally { tmp.delete() }
        }
    }
}
