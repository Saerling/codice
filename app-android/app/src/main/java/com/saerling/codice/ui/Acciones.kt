package com.saerling.codice.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.formato.Exportador
import com.saerling.codice.formato.Documentos
import com.saerling.codice.formato.Importador
import com.saerling.codice.formato.LectorPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Acciones compartidas entre pantallas (importar, copiar para AO3…). */
object Acciones {

    /**
     * Importa varios archivos a la vez, uno detrás de otro y fuera del hilo principal (así no se
     * cierra la app con muchos capítulos). Devuelve un resumen.
     */
    suspend fun importar(app: CodiceApp, uris: List<Uri>, historiaId: String, repo: com.saerling.codice.datos.Repositorio = app.repo, progreso: (String) -> Unit = {}): String = withContext(Dispatchers.IO) {
        var caps = 0
        var proyectos = 0
        var palabras = 0
        val fallos = ArrayList<String>()
        uris.forEachIndexed { i, uri ->
            val nombre = nombreDe(app, uri)
            progreso("${i + 1}/${uris.size} · $nombre")
            try {
                if (nombre.endsWith(".codice", true)) {
                    app.contentResolver.openInputStream(uri)?.use { app.biblioteca.importarRespaldo(it, abrirlo = false) }
                    proyectos++
                    return@forEachIndexed
                }
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("no se pudo leer")
                require(bytes.size <= 40_000_000) { "pesa más de 40 MB" }
                require(Documentos.extension(nombre) !in Documentos.imagenes) { "es una imagen" }
                val lista = if (Documentos.extension(nombre) == "pdf") Importador.texto(Documentos.unirRenglones(LectorPdf.texto(app, bytes)), nombre.substringBeforeLast('.'))
                    .also { c -> require(c.any { it.texto.isNotBlank() }) { "el PDF no tiene texto" } }
                else Importador.importar(nombre, bytes)
                palabras += repo.importarCapitulos(historiaId, lista)
                caps += lista.size
            } catch (e: Exception) {
                fallos.add("$nombre (${e.message ?: "formato no reconocido"})")
            } catch (e: OutOfMemoryError) {
                fallos.add("$nombre (demasiado grande)")
            }
        }
        buildString {
            if (proyectos > 0) append(t(if (proyectos == 1) "1 proyecto añadido a tus novelas" else "$proyectos proyectos añadidos a tus novelas"))
            if (caps > 0 || proyectos == 0 && fallos.isEmpty()) {
                if (isNotEmpty()) append(". ")
                append(if (caps == 1) t("Importado 1 capítulo") else t("Importados {} capítulos").replace("{}", "$caps"))
                append(" · ").append(miles(palabras)).append(" ").append(t("palabras"))
            }
            if (fallos.isNotEmpty()) { if (isNotEmpty()) append(". "); append(t("No se pudo:")).append(" ").append(fallos.joinToString()) }
        }
    }

    fun textoCapitulo(app: CodiceApp, p: Proyecto, capituloId: String): String =
        p.capitulos.firstOrNull { it.id == capituloId }?.escenas?.joinToString("\n* * *\n") { app.repo.texto(it.id).trim('\n') }.orEmpty()

    /** Copia el capítulo en HTML listo para el editor HTML de AO3 (con negritas, cursivas y espacios). */
    fun copiarParaAo3(app: CodiceApp, p: Proyecto, capituloId: String) {
        copiar(app, "AO3", Exportador.ao3(textoCapitulo(app, p, capituloId)))
        app.avisarYa("Capítulo copiado en HTML. Pégalo en el editor HTML de AO3.")
    }

    fun copiarEscenaParaAo3(app: CodiceApp, escenaId: String) {
        copiar(app, "AO3", Exportador.ao3(app.repo.texto(escenaId)))
        app.avisarYa("Escena copiada en HTML para AO3.")
    }

    fun copiar(ctx: Context, etiqueta: String, texto: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(etiqueta, texto))
    }
}
