package com.saerling.codice.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// ---------------- Imágenes ----------------

private val cacheImagenes = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Carga una imagen del disco a tamaño reducido (sin tirones en las listas). */
fun cargarMiniatura(f: File, lado: Int): Bitmap? {
    val clave = "${f.absolutePath}:${f.lastModified()}:$lado"
    cacheImagenes.get(clave)?.let { return it }
    if (!f.exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, o)
    var muestra = 1
    while (o.outWidth / (muestra * 2) >= lado && o.outHeight / (muestra * 2) >= lado) muestra *= 2
    val b = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = muestra }) ?: return null
    cacheImagenes.put(clave, b)
    return b
}

@Composable
fun ImagenArchivo(f: File?, modifier: Modifier, lado: Int = 512, escala: ContentScale = ContentScale.Crop, descripcion: String? = null) {
    var img by remember(f?.absolutePath, f?.lastModified()) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(f?.absolutePath, f?.lastModified()) {
        img = f?.let { withContext(Dispatchers.IO) { cargarMiniatura(it, lado)?.asImageBitmap() } }
    }
    val i = img
    if (i != null) Image(i, descripcion, modifier, contentScale = escala) else Box(modifier.background(nord.control))
}

/** Imagen de internet (portadas de canciones), guardada en caché. */
@Composable
fun ImagenRed(url: String, modifier: Modifier) {
    val ctx = LocalContext.current
    var f by remember(url) { mutableStateOf<File?>(null) }
    LaunchedEffect(url) {
        if (url.isBlank()) return@LaunchedEffect
        f = withContext(Dispatchers.IO) {
            val destino = File(ctx.cacheDir, "portadas/${url.hashCode()}.img")
            if (!destino.exists()) runCatching {
                destino.parentFile?.mkdirs()
                (URL(url).openConnection() as HttpURLConnection).run {
                    connectTimeout = 8000; readTimeout = 8000
                    inputStream.use { s -> destino.writeBytes(s.readBytes()) }
                }
            }
            destino.takeIf { it.exists() }
        }
    }
    ImagenArchivo(f, modifier, 256)
}

/** Reduce y comprime una foto antes de guardarla en el proyecto (máx. 1600 px). */
fun prepararImagen(ctx: Context, uri: Uri): ByteArray? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var muestra = 1
    while (maxOf(o.outWidth, o.outHeight) / (muestra * 2) >= 1600) muestra *= 2
    val b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra }) } ?: return null
    val escala = 1600f / maxOf(b.width, b.height)
    val final = if (escala < 1f) Bitmap.createScaledBitmap(b, (b.width * escala).toInt(), (b.height * escala).toInt(), true) else b
    ByteArrayOutputStream().also { final.compress(Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()
}.getOrNull()

/** Abre la galería del sistema (sin permisos) y entrega la imagen lista para guardar. */
@Composable
fun rememberElegirImagen(alElegir: (ByteArray) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val a = app()
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) prepararImagen(ctx, uri)?.let(alElegir) ?: a.avisarYa(t("No se pudo abrir esa imagen. Prueba con una JPG o PNG."))
    }
    return { lanzador.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

// ---------------- Archivos y carpetas ----------------

fun nombreDe(ctx: Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "archivo"

@Composable
fun rememberAbrirArchivos(alAbrir: (List<Uri>) -> Unit): () -> Unit {
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) alAbrir(uris) }
    return { lanzador.launch(arrayOf("*/*")) }
}

@Composable
fun rememberAbrirArchivo(alAbrir: (Uri) -> Unit): () -> Unit {
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) alAbrir(uri) }
    return { lanzador.launch(arrayOf("*/*")) }
}

@Composable
fun rememberCrearArchivo(mime: String, alCrear: (Uri) -> Unit): (String) -> Unit {
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri -> if (uri != null) alCrear(uri) }
    return { nombre -> lanzador.launch(nombre) }
}

/** Crea un archivo donde elijas (Drive incluido) y conserva el permiso para reescribirlo solo después. */
@Composable
fun rememberCrearArchivoFijo(alCrear: (Uri) -> Unit): (String) -> Unit {
    val ctx = LocalContext.current
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            alCrear(uri)
        }
    }
    return { nombre -> lanzador.launch(nombre) }
}

/** Elige una carpeta y conserva el permiso para escribir en ella después (respaldo y sync). */
@Composable
fun rememberElegirCarpeta(alElegir: (Uri) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            alElegir(uri)
        }
    }
    return { lanzador.launch(null) }
}

fun abrirEnlace(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun compartirTexto(ctx: Context, texto: String, titulo: String) {
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), titulo).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** En el PC: qué archivo quedó, en qué carpeta y un botón para abrirla. */
suspend fun avisarGuardado(a: com.saerling.codice.CodiceApp, ctx: Context, uri: Uri) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
    val archivo = java.io.File(uri.path.orEmpty())
    avisarConBoton(a, "«${archivo.name}» ${t("quedó en")} ${archivo.parentFile?.name.orEmpty().ifEmpty { "/" }}", "Abrir carpeta") { abrirEnlace(ctx, uri.toString().substringBeforeLast('/') + "/") }
}
