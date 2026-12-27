package com.saerling.codice

import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.Cifrador
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Sincronizador
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.estilo.FuenteHablante
import com.saerling.codice.formato.Bloque
import com.saerling.codice.formato.CapituloLibro
import com.saerling.codice.formato.Exportador
import com.saerling.codice.formato.Importador
import com.saerling.codice.formato.Libro
import com.saerling.codice.formato.Marcado
import com.saerling.codice.formato.Tramo
import com.saerling.codice.util.Idioma
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream

class PruebasNuevas {
    private val alcance = CoroutineScope(Dispatchers.Unconfined)
    private fun carpeta() = Files.createTempDirectory("codice").toFile()

    @Test fun marcadoNegritaCursivaYCortes() {
        val b = Marcado.bloques("Hola **mundo** y *cielo*.\n* * *\n\n![pie](imagenes/a.jpg)\nFin 2*3")
        val p = b[0] as Bloque.Parrafo
        assertEquals(listOf(Tramo("Hola "), Tramo("mundo", negrita = true), Tramo(" y "), Tramo("cielo", cursiva = true), Tramo(".")), p.tramos)
        assertEquals(Bloque.Corte, b[1])
        assertEquals(Bloque.Vacio, b[2])
        assertEquals(Bloque.Imagen("imagenes/a.jpg", "pie"), b[3])
        assertEquals("Fin 2*3", (b[4] as Bloque.Parrafo).texto)
    }

    @Test fun htmlParaAo3ConservaFormatoYEspacios() {
        val h = Exportador.ao3("Uno *dos*\n\nTres\n* * *\nCuatro")
        assertTrue(h.contains("<p>Uno <em>dos</em></p>"))
        assertTrue(h.contains("<p>&nbsp;</p>"))
        assertTrue(h.contains("* * *"))
    }

    @Test fun pegarHtmlConFormato() {
        val md = Marcado.desdeHtml("<p>Ella dijo <b>no</b> y <i>se fue</i>.</p><p>&nbsp;</p><p>Otro</p><hr><p>Final</p>")
        assertEquals("Ella dijo **no** y *se fue*.\n\nOtro\n* * *\nFinal", md)
    }

    @Test fun docxIdaYVuelta() {
        val l = Libro("Mi libro", "Ana", listOf(CapituloLibro("Capítulo uno", "", listOf("Era *de noche*.\nY **llovía**.")), CapituloLibro("Capítulo dos", "", listOf("Amaneció.", "Después."))))
        val out = ByteArrayOutputStream()
        Exportador.docx(l, out)
        val caps = Importador.importar("libro.docx", out.toByteArray())
        assertEquals(listOf("Capítulo uno", "Capítulo dos"), caps.filter { it.titulo.startsWith("Cap") }.map { it.titulo })
        val uno = caps.first { it.titulo == "Capítulo uno" }.texto
        assertTrue(uno, uno.contains("*de noche*") && uno.contains("**llovía**"))
        assertTrue(caps.first { it.titulo == "Capítulo dos" }.texto.contains("* * *"))
    }

    @Test fun epubValido() {
        val out = ByteArrayOutputStream()
        Exportador.epub(Libro("T", "A", listOf(CapituloLibro("C1", "", listOf("hola")))), out)
        val nombres = ArrayList<String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> var e = z.nextEntry; while (e != null) { nombres.add(e.name); e = z.nextEntry } }
        assertEquals("mimetype", nombres.first())
        assertTrue(nombres.containsAll(listOf("META-INF/container.xml", "OEBPS/content.opf", "OEBPS/nav.xhtml", "OEBPS/cap1.xhtml")))
    }

    @Test fun importarAo3() {
        val html = """<html><body><div id="preface"><div class="meta"><h1>Obra</h1></div></div><div id="chapters" class="userstuff">
            <div class="meta group"><h2 class="heading">Chapter 1: Inicio</h2></div><div class="userstuff"><p>Hola <em>tú</em>.</p><p>Adiós.</p></div>
            <div class="meta group"><h2 class="heading">Chapter 2: Fin</h2></div><div class="userstuff"><p>Se acabó.</p></div></div></body></html>"""
        val caps = Importador.importar("obra.html", html.toByteArray())
        assertEquals(2, caps.size)
        assertEquals("Chapter 1: Inicio", caps[0].titulo)
        assertEquals("Hola *tú*.\nAdiós.", caps[0].texto)
    }

    @Test fun importarTextoPorCapitulos() {
        val caps = Importador.importar("x.txt", "Capítulo 1\n\nUno.\n\nDos.\n\nCapítulo 2\n\nTres.".toByteArray())
        assertEquals(2, caps.size)
        assertEquals("Uno.\nDos.", caps[0].texto)
    }

    @Test fun dialogosPorIncisoYTurnos() {
        val pjs = listOf(Entidad("k", "Kaelen", TipoEntidad.PERSONAJE), Entidad("m", "Mira", TipoEntidad.PERSONAJE))
        val texto = "—¿Vienes? —preguntó Kaelen.\n—No —dijo Mira—. Hoy no.\n—¿Por qué?\n—Porque no quiero."
        val l = Dialogos.analizar(texto, pjs, emptyMap())
        assertEquals(listOf("k", "m", "k", "m"), l.map { it.hablanteId })
        assertEquals(FuenteHablante.ALTERNANCIA, l[2].fuente)
        assertEquals("No. Hoy no.", l[1].dicho)
        val manual = Dialogos.analizar(texto, pjs, mapOf(l[3].huella to "k"))
        assertEquals("k", manual[3].hablanteId)
    }

    @Test fun papeleraYRestaurar() {
        val r = Repositorio(carpeta(), alcance)
        val e = r.actual.escenasOrdenadas().first().third
        val texto = r.texto(e.id)
        r.eliminarEscena(e.id)
        assertEquals(null, r.actual.escena(e.id))
        r.restaurar(r.actual.papelera.first().id)
        assertNotNull(r.actual.escena(e.id))
        assertEquals(texto, r.texto(e.id))
        assertTrue(r.actual.papelera.isEmpty())
    }

    @Test fun cifradoTransparente() {
        val dir = carpeta()
        val falso = object : Cifrador {
            override fun cifrar(datos: ByteArray) = datos.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
            override fun descifrar(datos: ByteArray) = cifrar(datos)
        }
        val r = Repositorio(dir, alcance, Almacen(falso))
        r.guardarAhora()
        val bytes = java.io.File(dir, "proyecto.json").readBytes()
        assertTrue(bytes.copyOfRange(0, 4).contentEquals(Almacen.MAGIA))
        assertFalse(String(bytes).contains("Kaelen"))
        val otra = Repositorio(dir, alcance, Almacen(falso))
        assertEquals(r.actual.titulo, otra.actual.titulo)
    }

    @Test fun respaldoIdaYVueltaYMoverHistoria() {
        val raiz = carpeta()
        val bib = Biblioteca(raiz, alcance, Almacen())
        val origen = bib.repo.base.name
        val palabras = bib.repo.actual.palabrasTotales
        val zip = ByteArrayOutputStream().also { bib.exportarRespaldo(origen, it) }.toByteArray()
        val id = bib.importarRespaldo(ByteArrayInputStream(zip), abrirlo = false)
        assertTrue(id != origen)
        assertEquals(2, bib.lista().size)
        bib.abrir(id)
        assertEquals(palabras, bib.repo.actual.palabrasTotales)
        // Mover la historia del proyecto restaurado al original.
        val h = bib.repo.actual.historias.first().id
        bib.moverHistoria(h, origen, copiar = true)
        bib.abrir(origen)
        assertEquals(2, bib.repo.actual.historias.size)
        assertEquals(palabras * 2, bib.repo.actual.palabrasTotales)
    }

    @Test fun sincronizarGanaLoMasReciente() {
        val a = Repositorio(carpeta(), alcance)
        val dirB = carpeta()
        a.base.copyRecursively(dirB, overwrite = true)
        val b = Repositorio(dirB, alcance)
        val e = a.actual.escenasOrdenadas().first().third.id
        Thread.sleep(5)
        b.guardarTexto(e, "Texto nuevo en la tablet.")
        b.guardarAhora()
        val r = Sincronizador.fusionar(a, Repositorio(dirB, alcance), 0)
        assertEquals("Texto nuevo en la tablet.", a.texto(e))
        assertTrue(r.escenasDelOtro >= 1)
    }

    @Test fun traduccionConPartesVariables() {
        Idioma.cargarLineas(listOf("Personajes\tCharacters", "{} palabras\t{} words", "Solo en «{}»\tOnly in “{}”"))
        assertEquals("Characters", Idioma.t("Personajes"))
        assertEquals("1.200 words", Idioma.t("1.200 palabras"))
        assertEquals("Only in “Canon”", Idioma.t("Solo en «Canon»"))
        assertEquals("Kaelen", Idioma.t("Kaelen"))
        Idioma.cargarLineas(emptyList())
    }
}
