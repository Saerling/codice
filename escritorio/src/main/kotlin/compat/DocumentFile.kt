@file:Suppress("UNUSED_PARAMETER")

package androidx.documentfile.provider

import android.content.Context
import android.net.Uri
import java.io.File

/** Carpetas de respaldo y sincronización: en el PC son carpetas normales. */
class DocumentFile private constructor(private var f: File) {
    val name: String? get() = f.name
    val uri: Uri get() = Uri.fromFile(f)
    fun canWrite() = f.isDirectory && f.canWrite()
    fun findFile(nombre: String): DocumentFile? = File(f, nombre).takeIf { it.exists() }?.let { DocumentFile(it) }
    fun createFile(mime: String, nombre: String): DocumentFile? = File(f, nombre).let { n -> runCatching { n.createNewFile(); DocumentFile(n) }.getOrNull() }
    fun listFiles(): Array<DocumentFile> = f.listFiles()?.map { DocumentFile(it) }?.toTypedArray() ?: emptyArray()
    fun delete() = f.delete()
    fun renameTo(nombre: String): Boolean { val n = File(f.parentFile, nombre); return f.renameTo(n).also { if (it) f = n } }

    companion object {
        fun fromTreeUri(ctx: Context, uri: Uri): DocumentFile? = DocumentFile(uri.archivo)
    }
}
