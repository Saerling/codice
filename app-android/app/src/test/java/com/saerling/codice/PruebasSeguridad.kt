package com.saerling.codice

import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.Cifrador
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Sincronizador
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Que nada de lo escrito se pierda ni salga de su sitio. */
class PruebasSeguridad {
    private val alcance = CoroutineScope(Dispatchers.Default)
    private fun carpeta() = Files.createTempDirectory("codice").toFile()
    private object Xor : Cifrador {
        override fun cifrar(datos: ByteArray) = datos.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun descifrar(datos: ByteArray) = cifrar(datos)
    }

    @Test fun apagarElCifradoNoDejaNadaIlegible() {
        val dir = carpeta()
        val almacen = Almacen(Xor) { Xor }
        val bib = Biblioteca(dir, alcance, almacen)
        val id = bib.repo.actual.capitulos.first().escenas.first().id
        val texto = bib.repo.texto(id)
        assertTrue(texto.length > 50)
        bib.repo.guardarAhora()
        almacen.cifrador = null
        assertEquals("se lee aunque el archivo siga cifrado", texto, bib.repo.texto(id))
        assertEquals(0, almacen.recifrar(bib.carpeta))
        val md = bib.carpeta.walkTopDown().first { it.name == "$id.md" }
        assertFalse(almacen.estaCifrado(md))
        assertEquals("sin clave ya", texto, Almacen().leer(md))
        // Y sin la clave no se toca lo que no se puede leer.
        almacen.cifrador = Xor; almacen.recifrar(bib.carpeta)
        val antes = md.readBytes()
        assertTrue(Almacen().recifrar(bib.carpeta) > 0)
        assertTrue(antes.contentEquals(md.readBytes()))
    }

    @Test fun unCodiceAjenoNoEscribeFueraDeSuCarpeta() {
        val dir = carpeta()
        val bib = Biblioteca(File(dir, "datos"), alcance, Almacen())
        val bueno = ByteArrayOutputStream().also { bib.exportarRespaldo(salida = it) }.toByteArray()
        val malo = ByteArrayOutputStream()
        ZipOutputStream(malo).use { z ->
            ZipInputStream(ByteArrayInputStream(bueno)).use { e ->
                generateSequence { e.nextEntry }.forEach { en ->
                    var b = e.readBytes()
                    if (en.name == "proyecto.json") b = String(b).replace(bib.repo.actual.id, "../../../fuera").toByteArray()
                    z.putNextEntry(ZipEntry(en.name)); z.write(b); z.closeEntry()
                }
            }
        }
        val id = bib.importarRespaldo(ByteArrayInputStream(malo.toByteArray()), abrirlo = false)
        assertTrue(Biblioteca.idValido(id))
        assertTrue(File(bib.carpeta, "$id/proyecto.json").exists())
        assertFalse(File(dir, "fuera").exists() || File(dir.parentFile, "fuera").exists())
        assertEquals(id, Repositorio(File(bib.carpeta, id), alcance, Almacen()).actual.id)
    }

    @Test fun lasDosVersionesDeUnaEscenaSobreviven() {
        val a = Repositorio(carpeta(), alcance)
        val zip = carpeta()
        a.base.copyRecursively(zip, overwrite = true)
        a.guardarAhora(); a.base.copyRecursively(zip, overwrite = true)
        val b = Repositorio(zip, alcance)
        val id = a.actual.capitulos.first().escenas.first().id
        a.guardarTexto(id, "Lo que escribí en el celular."); Thread.sleep(5)
        b.guardarTexto(id, "Lo que escribí en el PC.")
        Sincronizador.fusionar(a, b, ultimaSync = 1)
        assertEquals("Lo que escribí en el PC.", a.texto(id))
        val versiones = File(a.base, "versiones/$id").listFiles().orEmpty().map { it.readText() }
        assertTrue(versiones.toString(), "Lo que escribí en el celular." in versiones)
    }
}
