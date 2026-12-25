package com.saerling.codice.datos

import com.saerling.codice.util.Json
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Lo poco de Google Drive que hace falta para las copias: listar, subir, bajar y borrar. Con el permiso
 * «drive.file» solo ve lo que creó Códice; nada más de tu Drive. Sin bibliotecas, para probarlo con un servidor falso.
 */
class Drive(private val base: String = "https://www.googleapis.com", private val token: () -> String) {
    class SinPermiso : IOException("Google ya no da permiso; vuelve a conectar tu cuenta")

    data class Archivo(val id: String, val nombre: String, val modificado: String, val proyecto: String, val dia: String)

    private fun abrir(metodo: String, ruta: String, tipo: String? = null): HttpURLConnection =
        (URL(if (ruta.startsWith("http")) ruta else base + ruta).openConnection() as HttpURLConnection).apply {
            // HttpURLConnection no conoce PATCH: Google acepta esta cabecera en su lugar.
            requestMethod = if (metodo == "PATCH") "POST" else metodo
            if (metodo == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
            setRequestProperty("Authorization", "Bearer ${token()}")
            if (tipo != null) setRequestProperty("Content-Type", tipo)
            connectTimeout = 20_000; readTimeout = 60_000
        }

    private fun revisar(c: HttpURLConnection) {
        val n = c.responseCode
        if (n in 200..299) return
        val error = runCatching { c.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull().orEmpty()
        c.disconnect()
        if (n == 401 || n == 403 && ("insufficient" in error || "PERMISSION_DENIED" in error)) throw SinPermiso()
        if ("storageQuotaExceeded" in error) throw IOException("tu Drive está lleno")
        throw IOException("Google Drive respondió $n")
    }

    private fun json(c: HttpURLConnection): Map<String, Any?> {
        revisar(c)
        return Json.objeto(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) ?: throw IOException("respuesta de Drive que no entendí")
    }

    private fun enviar(c: HttpURLConnection, cuerpo: Any?): HttpURLConnection { c.doOutput = true; c.outputStream.use { it.write(Json.stringify(cuerpo).toByteArray()) }; return c }

    private val carpeta: String by lazy {
        val q = "mimeType='$CARPETA' and trashed=false and appProperties has { key='codice' and value='carpeta' }"
        json(abrir("GET", "/drive/v3/files?q=${cod(q)}&fields=${cod("files(id)")}")).objetos("files").firstOrNull()?.texto("id")
            ?: json(enviar(abrir("POST", "/drive/v3/files?fields=id", JSON), mapOf("name" to "Códice", "mimeType" to CARPETA, "appProperties" to mapOf("codice" to "carpeta")))).texto("id")
    }

    /** Las copias que hay, la más reciente primero. */
    fun listar(): List<Archivo> {
        val q = "trashed=false and appProperties has { key='codice' and value='copia' }"
        val res = ArrayList<Archivo>()
        var pagina = ""
        do {
            val m = json(abrir("GET", "/drive/v3/files?q=${cod(q)}&orderBy=${cod("modifiedTime desc")}&pageSize=200&fields=${cod("nextPageToken,files(id,name,modifiedTime,appProperties)")}" + if (pagina.isEmpty()) "" else "&pageToken=${cod(pagina)}"))
            m.objetos("files").forEach { f ->
                @Suppress("UNCHECKED_CAST") val p = (f["appProperties"] as? Map<String, Any?>).orEmpty()
                res.add(Archivo(f.texto("id"), f.texto("name"), f.texto("modifiedTime"), p.texto("proyecto"), p.texto("dia")))
            }
            pagina = m.texto("nextPageToken")
        } while (pagina.isNotEmpty())
        return res
    }

    /** Sube [f]; si [id] no está vacío, reemplaza ese archivo. */
    fun subir(f: File, nombre: String, proyecto: String, dia: String, id: String = "") {
        val datos = mapOf("name" to nombre, "appProperties" to mapOf("codice" to "copia", "proyecto" to proyecto, "dia" to dia)) + if (id.isEmpty()) mapOf("parents" to listOf(carpeta)) else emptyMap()
        val ini = enviar(abrir(if (id.isEmpty()) "POST" else "PATCH", "/upload/drive/v3/files${if (id.isEmpty()) "" else "/$id"}?uploadType=resumable&fields=id", JSON).apply { setRequestProperty("X-Upload-Content-Type", BINARIO) }, datos)
        revisar(ini)
        val sesion = ini.getHeaderField("Location") ?: throw IOException("Drive no abrió la subida")
        ini.inputStream.close()
        val c = abrir("PUT", sesion, BINARIO).apply { doOutput = true; setFixedLengthStreamingMode(f.length()); readTimeout = 180_000 }
        c.outputStream.use { o -> f.inputStream().use { it.copyTo(o) } }
        json(c)
    }

    fun bajar(id: String, salida: OutputStream) { val c = abrir("GET", "/drive/v3/files/$id?alt=media"); revisar(c); c.inputStream.use { i: InputStream -> i.copyTo(salida) } }

    fun borrar(id: String) { val c = abrir("DELETE", "/drive/v3/files/$id"); if (c.responseCode != 404) revisar(c); c.disconnect() }

    private fun cod(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        const val PERMISO = "https://www.googleapis.com/auth/drive.file"
        private const val CARPETA = "application/vnd.google-apps.folder"
        private const val JSON = "application/json; charset=UTF-8"
        private const val BINARIO = "application/octet-stream"
    }
}
