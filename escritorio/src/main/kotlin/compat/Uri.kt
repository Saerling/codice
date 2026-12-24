package android.net

import java.io.File
import java.net.URI

/** Dirección de un archivo del equipo (file://…) o de la web. */
class Uri private constructor(private val texto: String) {
    val archivo: File get() = if (texto.startsWith("file:")) File(URI(texto)) else File(texto)
    val path: String? get() = if (texto.startsWith("file:")) archivo.path else runCatching { URI(texto).path }.getOrNull()
    val lastPathSegment: String? get() = path?.trimEnd('/')?.substringAfterLast('/')
    override fun toString() = texto
    override fun equals(other: Any?) = other is Uri && other.texto == texto
    override fun hashCode() = texto.hashCode()

    companion object {
        fun parse(s: String) = Uri(s)
        fun fromFile(f: File) = Uri(f.absoluteFile.toURI().toString())
    }
}
