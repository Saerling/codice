package com.saerling.codice

import com.saerling.codice.datos.Historia
import com.saerling.codice.datos.Proyecto
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.formato.Documentos
import com.saerling.codice.formato.Importador
import com.saerling.codice.formato.Organizador
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PruebasSubir {
    private val apuntes = """
        # Mi mundo
        El Miasma cubre el norte.

        ## Personajes
        - Ilse: herrera del pueblo
        ### Kaelen
        Edad: 6
        Un niño reencarnado.

        ## Magia
        ### Círculos
        - Se dibujan con el dedo.

        ## Lugares
        - Aldea Alta: donde vive Kaelen

        ## Cronología
        - Año 0: Nace Kaelen
    """.trimIndent()

    /** Sin el proyecto de ejemplo, que ya trae a Kaelen. */
    private fun vacio() = Repositorio(Files.createTempDirectory("subir").toFile(), CoroutineScope(Dispatchers.Unconfined), inicial = {
        Proyecto("p", "Prueba", historias = listOf(Historia("h", "Prueba")), historiaActual = "h") to emptyMap()
    })

    private fun zip(entrada: String, xml: String) = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { it.putNextEntry(ZipEntry(entrada)); it.write(xml.toByteArray()); it.closeEntry() }
    }.toByteArray()

    @Test
    fun ordenaElContextoPorSusTitulos() {
        val m = Organizador.organizar(apuntes)
        val porNombre = m.fichas.associateBy { it.nombre }
        assertEquals(setOf("Kaelen", "Ilse", "Círculos", "Aldea Alta"), porNombre.keys)
        assertEquals(TipoEntidad.PERSONAJE, porNombre["Ilse"]!!.tipo)
        assertEquals(TipoEntidad.LUGAR, porNombre["Aldea Alta"]!!.tipo)
        assertEquals(listOf("Edad" to "6"), porNombre["Kaelen"]!!.campos)
        assertEquals(listOf("Se dibujan con el dedo."), porNombre["Círculos"]!!.reglas)
        assertEquals(listOf("Nace Kaelen" to "Año 0"), m.eventos)
    }

    @Test
    fun unaFichaSueltaUsaElNombreDelArchivoOElQueTraiga() {
        val a = Organizador.organizar("Edad: 30\nOjos: grises", "Maren" to TipoEntidad.PERSONAJE)
        assertEquals("Maren", a.fichas.single().nombre)
        assertEquals(2, a.fichas.single().campos.size)
        val b = Organizador.organizar("Nombre: Tobías\nRol: rival", "ficha3" to TipoEntidad.PERSONAJE)
        assertEquals("Tobías", b.fichas.single().nombre)
    }

    @Test
    fun leeWordOdtYRtf() {
        val docx = zip("word/document.xml", """<w:document xmlns:w="x"><w:body><w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Personajes</w:t></w:r></w:p><w:p><w:r><w:t>Hola </w:t></w:r><w:r><w:t>mundo</w:t></w:r></w:p></w:body></w:document>""")
        assertEquals("# Personajes\nHola mundo", Documentos.texto("a.docx", docx))
        val odt = zip("content.xml", """<office:document-content xmlns:office="o" xmlns:text="t"><office:body><office:text><text:h text:outline-level="2">Lugares</text:h><text:p>Aldea <text:span>Alta</text:span></text:p></office:text></office:body></office:document-content>""")
        assertEquals("## Lugares\nAldea Alta", Documentos.texto("a.odt", odt))
        val rtf = """{\rtf1\ansi{\fonttbl{\f0 Arial;}}\f0 Ni\'f1o\par Segundo\par}"""
        assertEquals("Niño\nSegundo", Documentos.texto("a.rtf", rtf.toByteArray()))
        assertTrue(Importador.importar("a.rtf", rtf.toByteArray()).single().texto.contains("Niño"))
    }

    @Test
    fun loSubidoNoPisaLoQueYaHabia() {
        val r = vacio()
        val m = Organizador.organizar(apuntes)
        assertEquals(4 to 0, r.importarMundo(m, propuesta = true, archivo = "mundo.md"))
        assertTrue(r.actual.entidades.all { it.propuesta })
        // Otra vez lo mismo: no se duplica ni se toca nada.
        assertEquals(0 to 0, r.importarMundo(m, propuesta = true, archivo = "mundo.md"))
        r.importarMundo(Organizador.organizar("Edad: 7\nOtra historia.", "Kaelen" to TipoEntidad.PERSONAJE), propuesta = false, archivo = "kaelen.txt")
        val k = r.actual.entidadPorNombre("Kaelen")!!
        assertEquals("Un niño reencarnado.", k.descripcion)
        assertEquals(listOf("6", "7", "Otra historia."), k.secciones.flatMap { it.campos }.map { it.valor })
        assertEquals(1, r.actual.eventos.size)
    }

    @Test
    fun unaFichaCompletaNoSeParteEnDos() {
        val hoja = "# Kaelen\n## Datos\nNombre: Kaelen Voss\nEdad: 6\nHabilidades:\n- Ver maná\nArmas:\nNinguna\n## Historia\nNació dos veces."
        val f = Organizador.organizar(hoja, "ficha_kaelen" to TipoEntidad.PERSONAJE).fichas.single()
        assertEquals("Kaelen Voss", f.nombre)
        assertEquals(listOf("Edad", "Habilidades", "Armas", "Historia"), f.campos.map { it.first })
    }

    @Test
    fun losSeparadoresNoRompenYLasSangriasNoCreanFichas() {
        val m = Organizador.organizar("## Personajes\n____\n- Kaelen: niño\n  - Edad: 6\n****\n---")
        assertEquals("Kaelen", m.fichas.single().nombre)
        assertEquals(listOf("Edad" to "6"), m.fichas.single().campos)
    }

    @Test
    fun unDocumentoNoRecibeLaFichaYSubirlaApruebaLaPropuesta() {
        val r = vacio()
        r.guardarDocumento("Ilse", "Apuntes sueltos")
        val ilse = Organizador.organizar("Edad: 40", "Ilse" to TipoEntidad.PERSONAJE)
        assertEquals(1 to 0, r.importarMundo(ilse, propuesta = true, archivo = "a.txt"))
        assertEquals(0 to 1, r.importarMundo(ilse, propuesta = false, archivo = "a.txt"))
        assertTrue(r.actual.entidades.none { it.propuesta })
        // La Musa no toca lo que ya aprobaste.
        val otra = Organizador.organizar("Edad: 99", "Ilse" to TipoEntidad.PERSONAJE)
        assertEquals(0 to 0, r.importarMundo(otra, propuesta = true, archivo = "a.txt", deMusa = true))
    }

    @Test
    fun rtfDeWordYDeMacConservanRayasYParrafos() {
        val rtf = "{\\rtf1\\ansi\\uc0 \\emdash  Hola \\u8212Adi\\'f3s\\\nFin}"
        assertEquals("— Hola —Adiós\nFin", Documentos.texto("m.rtf", rtf.toByteArray()))
    }

    @Test
    fun losApartadosDeUnPersonajeNoSeComenALosDemas() {
        val m = Organizador.organizar("## Personajes\n### Kaelen\nHabilidades:\n- Ver maná\n### Ilse\nEdad: 40\n\nEl  reino")
        assertEquals(listOf("Kaelen", "Ilse"), m.fichas.map { it.nombre }.take(2))
        assertTrue(m.fichas.all { it.tipo == TipoEntidad.PERSONAJE })
    }
}
