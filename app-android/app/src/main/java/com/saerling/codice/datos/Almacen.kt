package com.saerling.codice.datos

import java.io.File
import java.io.FileOutputStream

/** Cifra y descifra bytes. En Android la clave vive en el Keystore; en pruebas no se cifra. */
interface Cifrador {
    fun cifrar(datos: ByteArray): ByteArray
    fun descifrar(datos: ByteArray): ByteArray
}

/**
 * Lee y escribe los textos del proyecto. Si hay cifrador, guarda "CDX1" + datos cifrados;
 * al leer reconoce los dos formatos, así los proyectos viejos (en claro) se abren igual.
 *
 * [lector] descifra lo que siga cifrado cuando el cifrado está apagado: apagarlo nunca deja textos ilegibles.
 */
class Almacen(@Volatile var cifrador: Cifrador? = null, private val lector: () -> Cifrador? = { null }) {

    fun leer(f: File): String? {
        if (!f.exists()) return null
        return descifrarSiHace(f.readBytes())?.toString(Charsets.UTF_8)
    }

    fun leerBytes(f: File): ByteArray? = if (f.exists()) descifrarSiHace(f.readBytes()) else null

    fun escribir(f: File, texto: String) = escribirBytes(f, texto.toByteArray(Charsets.UTF_8))

    /** Escritura atómica: primero a un temporal y luego se renombra. */
    @Synchronized
    fun escribirBytes(f: File, datos: ByteArray) {
        f.parentFile?.mkdirs()
        val c = cifrador
        // Si el cifrado falla (Keystore raro en algún equipo), se guarda en claro: nunca se pierde lo escrito.
        val bytes = if (c != null) runCatching { MAGIA + c.cifrar(datos) }.getOrElse { datos } else datos
        val tmp = File(f.parentFile, f.name + ".tmp")
        // El proyecto llega de verdad al disco antes de reemplazar al anterior: un apagón no deja un archivo a medias.
        FileOutputStream(tmp).use { it.write(bytes); if (f.extension == "json") runCatching { it.fd.sync() } }
        if (!tmp.renameTo(f)) {
            f.writeBytes(bytes)
            tmp.delete()
        }
    }

    fun estaCifrado(f: File): Boolean = f.exists() && f.length() >= 4 && f.inputStream().use { s -> ByteArray(4).also { s.read(it) } }.contentEquals(MAGIA)

    /** Reescribe una carpeta entera con el cifrado actual (al activarlo o quitarlo). Devuelve cuántos archivos no pudo leer. */
    fun recifrar(carpeta: File): Int {
        var ilegibles = 0
        carpeta.walkTopDown().filter { it.isFile && (it.extension == "json" || it.extension == "md") }.forEach { f ->
            // Leer y escribir de una vez: si no, lo que se guarde entre medias volvería a lo viejo.
            synchronized(this) { val datos = leerBytes(f); if (datos == null) ilegibles++ else escribirBytes(f, datos) }
        }
        return ilegibles
    }

    private fun descifrarSiHace(b: ByteArray): ByteArray? {
        if (b.size >= 4 && b.copyOfRange(0, 4).contentEquals(MAGIA)) {
            val c = cifrador ?: lector() ?: return null
            return runCatching { c.descifrar(b.copyOfRange(4, b.size)) }.getOrNull()
        }
        return b
    }

    companion object {
        val MAGIA = byteArrayOf('C'.code.toByte(), 'D'.code.toByte(), 'X'.code.toByte(), '1'.code.toByte())
    }
}
