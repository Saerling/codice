package com.saerling.codice.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Busca la última versión en los Releases de GitHub (Saerling/codice),
 * descarga el APK y abre el instalador del sistema.
 *
 * Cada release se etiqueta como `v0.<versión>.<build>`; el número de build es el
 * versionCode, así que basta compararlo con el instalado.
 */
object Actualizador {
    private const val API = "https://api.github.com/repos/Saerling/codice/releases/latest"

    data class Version(val build: Long, val nombre: String, val notas: String, val urlApk: String)

    fun buildInstalado(ctx: Context): Long =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode

    fun nombreInstalado(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    /** Devuelve la versión publicada más reciente, o null si no hay ninguna. */
    suspend fun ultima(): Version? = withContext(Dispatchers.IO) {
        val c = (URL(API).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 15_000
            readTimeout = 15_000
        }
        try {
            if (c.responseCode == 404) return@withContext null
            if (c.responseCode !in 200..299) error("GitHub respondió ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = j.getString("tag_name")
            val build = tag.substringAfterLast('.').toLongOrNull() ?: return@withContext null
            val assets = j.getJSONArray("assets")
            var url: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); break }
            }
            Version(build, tag.removePrefix("v"), j.optString("body"), url ?: return@withContext null)
        } finally {
            c.disconnect()
        }
    }

    /** Descarga el APK a la caché informando el progreso (0..1). */
    suspend fun descargar(ctx: Context, v: Version, progreso: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "actualizaciones").apply { deleteRecursively(); mkdirs() }
        val destino = File(dir, "codice-${v.nombre}.apk")
        var url = URL(v.urlApk)
        var c: HttpURLConnection
        // GitHub redirige a otro dominio: se siguen las redirecciones a mano.
        while (true) {
            c = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
            }
            if (c.responseCode in 300..399) {
                url = URL(c.getHeaderField("Location")); c.disconnect()
            } else break
        }
        try {
            if (c.responseCode !in 200..299) error("Descarga fallida (${c.responseCode})")
            val total = c.contentLengthLong.takeIf { it > 0 }
            c.inputStream.use { ent ->
                destino.outputStream().use { sal ->
                    val buf = ByteArray(64 * 1024)
                    var leidos = 0L
                    while (true) {
                        val n = ent.read(buf)
                        if (n < 0) break
                        sal.write(buf, 0, n)
                        leidos += n
                        if (total != null) progreso(leidos.toFloat() / total)
                    }
                }
            }
            destino
        } finally {
            c.disconnect()
        }
    }

    /** true si Android ya deja a Códice instalar apps. */
    fun puedeInstalar(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun pedirPermiso(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun instalar(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.archivos", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
