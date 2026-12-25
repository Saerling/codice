package com.saerling.codice.datos

import com.saerling.codice.escritorio.Rutas
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class LlaveroCerrado(mensaje: String) : Exception(mensaje)

/**
 * AES-256-GCM, mismo formato que en Android (IV de 12 bytes + datos). La clave vive en el llavero de GNOME
 * («Contraseñas y claves»), que se abre con tu sesión. Si el equipo no tiene llavero, queda en un archivo
 * que solo tu usuario puede leer. «clave.donde» recuerda cuál de los dos se usó: si el llavero está cerrado
 * se avisa, nunca se crea otra clave (dejaría ilegible lo ya escrito).
 */
@Suppress("UNUSED_PARAMETER")
class CifradorKeystore(hayCifrados: () -> Boolean = { false }) : Cifrador {
    private val clave = SecretKeySpec(obtener(), "AES")

    override fun cifrar(datos: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORMACION)
        c.init(Cipher.ENCRYPT_MODE, clave)
        return c.iv + c.doFinal(datos)
    }

    override fun descifrar(datos: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORMACION)
        c.init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(128, datos, 0, 12))
        return c.doFinal(datos, 12, datos.size - 12)
    }

    companion object {
        private const val TRANSFORMACION = "AES/GCM/NoPadding"
        private const val CLAVE = "clave"
        private var enMemoria: ByteArray? = null

        private val donde get() = File(Rutas.datos, "clave.donde")
        private val archivoClave get() = File(Rutas.datos, "clave.bin")

        @Synchronized
        fun obtener(): ByteArray {
            enMemoria?.let { return it }
            val lugar = donde.takeIf { it.exists() }?.readText()?.trim().orEmpty()
            val k = when (lugar.substringBefore(' ')) {
                "llavero" -> leerLlavero(lugar.substringAfter(' ', CLAVE)) ?: throw LlaveroCerrado("Tu llavero está cerrado o no responde.")
                "archivo" -> archivoClave.takeIf { it.exists() }?.readBytes()?.takeIf { it.size == 32 } ?: throw LlaveroCerrado("Falta el archivo de la clave (${archivoClave.path}).")
                else -> crear()
            }
            enMemoria = k
            return k
        }

        private val carpetas get() = listOf("proyectos", "papelera_proyectos", "proyecto").map { File(Rutas.datos, it) }

        /** ¿Hay algún texto cifrado en este equipo? */
        fun hayCifrados(): Boolean = carpetas.any { c ->
            c.walkTopDown().any { f -> f.isFile && (f.extension == "json" || f.extension == "md") && f.length() > 4 && f.inputStream().use { it.readNBytes(4) }.contentEquals(Almacen.MAGIA) }
        }

        /** Aparta lo que no se puede leer (sin borrarlo) para poder empezar con una clave nueva. */
        fun apartarIlegibles() {
            val destino = File(Rutas.datos, "ilegibles/${System.currentTimeMillis()}").apply { mkdirs() }
            carpetas.filter { it.exists() }.forEach { it.renameTo(File(destino, it.name)) }
            listOf(donde, archivoClave).filter { it.exists() }.forEach { it.renameTo(File(destino, it.name)) }
        }

        private fun crear(): ByteArray {
            // Si ya había una clave en el llavero (se borró la carpeta de datos, por ejemplo), se reutiliza.
            leerLlavero()?.let { donde.writeText("llavero"); return it }
            // Con textos cifrados y sin su clave, crear otra (o pisar la del llavero) los perdería para siempre.
            if (hayCifrados()) throw LlaveroCerrado("No encuentro la clave en tu llavero.")
            val nueva = ByteArray(32).also { SecureRandom().nextBytes(it) }
            // Si hay textos apartados, la suya puede seguir en un llavero que no abrió: la nueva va con otro nombre.
            val nombre = if (File(Rutas.datos, "ilegibles").exists()) "$CLAVE-${System.currentTimeMillis()}" else CLAVE
            if (guardarLlavero(nueva, nombre) && leerLlavero(nombre)?.contentEquals(nueva) == true) {
                donde.writeText("llavero $nombre")
                return nueva
            }
            val permisos = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
            Files.deleteIfExists(archivoClave.toPath())
            Files.createFile(archivoClave.toPath(), permisos)
            archivoClave.writeBytes(nueva)
            donde.writeText("archivo")
            return nueva
        }

        private fun leerLlavero(nombre: String = CLAVE): ByteArray? = runCatching {
            val p = ProcessBuilder("secret-tool", "lookup", "app", "codice", "tipo", nombre).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            p.outputStream.close()
            val s = p.inputStream.bufferedReader().readText().trim()
            p.waitFor(10, TimeUnit.SECONDS)
            Base64.getDecoder().decode(s).takeIf { it.size == 32 }
        }.getOrNull()

        private fun guardarLlavero(k: ByteArray, nombre: String): Boolean = runCatching {
            val p = ProcessBuilder("secret-tool", "store", "--label=Códice: clave de tus textos", "app", "codice", "tipo", nombre)
                .redirectErrorStream(true).start()
            p.outputStream.use { it.write(Base64.getEncoder().encode(k)) }
            p.inputStream.readBytes()
            p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)
    }
}
