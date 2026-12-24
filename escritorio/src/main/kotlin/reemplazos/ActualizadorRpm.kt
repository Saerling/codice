package com.saerling.codice.util

import android.content.Context
import com.saerling.codice.escritorio.Avisos
import com.saerling.codice.escritorio.Rutas
import com.saerling.codice.escritorio.Sistema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Busca la última versión con paquete de Fedora en los Releases de GitHub (los mismos del APK), la descarga,
 * comprueba su huella y la instala con dnf. El sistema pide tu contraseña con su propia ventana.
 */
@Suppress("UNUSED_PARAMETER")
object Actualizador {
    private const val API = "https://api.github.com/repos/Saerling/codice/releases?per_page=15"

    data class Version(val build: Long, val nombre: String, val notas: String, val urlApk: String, val huella: String = "")

    private val instalada: String get() = System.getProperty("codice.version") ?: "0.2.0"
    fun buildInstalado(ctx: Context): Long = instalada.substringAfterLast('.').toLongOrNull() ?: 0
    fun nombreInstalado(ctx: Context): String = instalada

    /** Devuelve la versión publicada más reciente con .rpm, o null si no hay ninguna. */
    suspend fun ultima(): Version? = withContext(Dispatchers.IO) {
        val c = (URL(API).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 15_000
            readTimeout = 15_000
        }
        try {
            if (c.responseCode == 404) return@withContext null
            if (c.responseCode !in 200..299) error("GitHub respondió ${c.responseCode}")
            elegir(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun elegir(json: String): Version? =
        (Json.parse(json) as List<Map<String, Any?>>).filter { it["draft"] != true && it["prerelease"] != true }.mapNotNull { r ->
            val tag = r["tag_name"]?.toString() ?: return@mapNotNull null
            val build = tag.substringAfterLast('.').toLongOrNull() ?: return@mapNotNull null
            val a = (r["assets"] as? List<Map<String, Any?>>)?.firstOrNull { it["name"].toString().endsWith(".x86_64.rpm") } ?: return@mapNotNull null
            Version(build, tag.removePrefix("v"), r["body"]?.toString().orEmpty(), a["browser_download_url"].toString(), a["digest"]?.toString().orEmpty().removePrefix("sha256:"))
        }.maxByOrNull { it.build }

    /** Descarga el paquete a la caché informando el progreso (0..1). */
    suspend fun descargar(ctx: Context, v: Version, progreso: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(Rutas.cache, "actualizaciones").apply { deleteRecursively(); mkdirs() }
        val destino = File(dir, "codice-${v.nombre}.x86_64.rpm")
        var url = URL(v.urlApk)
        var c: HttpURLConnection
        while (true) {
            c = (url.openConnection() as HttpURLConnection).apply { instanceFollowRedirects = false; connectTimeout = 20_000; readTimeout = 30_000 }
            if (c.responseCode !in 300..399) break
            url = URL(url, c.getHeaderField("Location")); c.disconnect()
        }
        try {
            if (c.responseCode !in 200..299) error("Descarga fallida (${c.responseCode})")
            val total = c.contentLengthLong.takeIf { it > 0 }
            val huella = MessageDigest.getInstance("SHA-256")
            c.inputStream.use { ent ->
                destino.outputStream().use { sal ->
                    val buf = ByteArray(64 * 1024)
                    var leidos = 0L
                    while (true) {
                        val n = ent.read(buf)
                        if (n < 0) break
                        sal.write(buf, 0, n)
                        huella.update(buf, 0, n)
                        leidos += n
                        if (total != null) progreso(leidos.toFloat() / total)
                    }
                }
            }
            val real = huella.digest().joinToString("") { "%02x".format(it) }
            if (v.huella.isNotBlank() && v.huella != real) { destino.delete(); error("el archivo llegó dañado; vuelve a intentarlo") }
            destino
        } finally {
            c.disconnect()
        }
    }

    /** Solo se puede actualizar sola si se instaló con el paquete de Fedora. */
    fun puedeInstalar(ctx: Context) = Sistema.existe("dnf") && Sistema.existe("pkexec")

    fun pedirPermiso(ctx: Context) = Sistema.abrir("https://github.com/Saerling/codice/releases/latest")

    fun instalar(ctx: Context, apk: File) {
        thread(name = "actualizar") {
            val p = runCatching { ProcessBuilder("pkexec", "dnf", "install", "-y", apk.absolutePath).redirectErrorStream(true).start() }.getOrNull()
            val registro = p?.inputStream?.bufferedReader()?.readText().orEmpty()
            when (p?.waitFor()) {
                0 -> Avisos.mostrar("Códice se actualizó. Ciérralo y ábrelo otra vez para usar la versión nueva.")
                126, 127 -> Avisos.mostrar("No se instaló: faltó tu contraseña.")
                else -> Avisos.mostrar("No se pudo instalar: ${registro.lines().lastOrNull { it.isNotBlank() }?.take(160) ?: "dnf no respondió"}")
            }
        }
    }
}
