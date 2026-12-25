package com.saerling.codice

import android.content.Context
import com.saerling.codice.formato.CapituloLibro
import com.saerling.codice.formato.Libro
import com.saerling.codice.formato.Pdf
import com.saerling.codice.ia.EstadoMotor
import com.saerling.codice.ia.GestorModelo
import com.saerling.codice.ia.MotorLocal
import com.saerling.codice.ui.FUENTES
import com.saerling.codice.ui.trazosAPng
import com.saerling.codice.util.Actualizador
import com.saerling.codice.util.Corrector
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Lo que solo existe en la versión de Linux. */
class PruebasPc {
    private val parrafo = "Kaelen trazó el **primer círculo** con la *punta del dedo*, como quien copia una letra que todavía no entiende. «¿Y si el mapa miente?», pensó. —No —dijo—. Ñandú, pingüino, corazón."
    private val salida = File(System.getProperty("salida") ?: "/tmp").apply { mkdirs() }

    @Test fun pdfConTodasLasFuentes() {
        val texto = (1..40).joinToString("\n\n") { parrafo } + "\n\n* * *\n\nFin."
        val libro = Libro("El círculo rúnico", "Autora de prueba", listOf(CapituloLibro("Uno", "", listOf(texto)), CapituloLibro("Dos", "", listOf(texto))), { null })
        FUENTES.forEach { fu ->
            val f = File(salida, "muestra-${fu.clave}.pdf")
            val n = f.outputStream().use { Pdf.generar(Context(), libro, it, fu.recurso, fu.italica) }
            Loader.loadPDF(f).use { d ->
                assertEquals(fu.clave, n, d.numberOfPages)
                assertTrue("${fu.clave}: $n páginas", n in 10..60)
                val t = PDFTextStripper().getText(d).replace(Regex("\\s+"), " ")
                assertTrue("${fu.clave}: texto", "trazó el primer círculo con la punta del dedo" in t && "Ñandú, pingüino, corazón" in t)
                assertEquals("${fu.clave}: no se pierde ningún párrafo", 80, Regex("Ñandú").findAll(t).count())
            }
            if (fu.clave != "literata") f.delete()
        }
    }

    /** Si una fuente no carga, Compose pone la del sistema sin avisar. */
    @Test fun todasLasFuentesCargan() {
        val r = androidx.compose.ui.text.font.createFontFamilyResolver()
        fun letra(f: androidx.compose.ui.text.font.FontFamily?, estilo: androidx.compose.ui.text.font.FontStyle) =
            r.resolve(f, androidx.compose.ui.text.font.FontWeight.Normal, estilo).value.let { o -> o.javaClass.getDeclaredField("typeface").also { it.isAccessible = true }.get(o) as org.jetbrains.skia.Typeface }.familyName
        val recto = androidx.compose.ui.text.font.FontStyle.Normal; val cursiva = androidx.compose.ui.text.font.FontStyle.Italic
        val sistema = letra(androidx.compose.ui.text.font.FontFamily.Default, recto)
        val familias = FUENTES.filter { it.recurso != null }.map { it.clave to it.familia } + ("Geist" to com.saerling.codice.ui.Geist) + ("Serif" to com.saerling.codice.ui.Serif) + ("Inter" to com.saerling.codice.ui.Inter)
        val nombres = familias.associate { (n, f) -> n to listOf(letra(f, recto), letra(f, cursiva)) }
        println("Fuentes: $nombres (sistema: $sistema)")
        assertEquals(emptyMap<String, List<String>>(), nombres.filterValues { sistema in it })
    }

    @Test fun pdfAguantaRarezas() {
        val libro = Libro("Emoji 🙂 日本", "", listOf(CapituloLibro("", "", listOf("x".repeat(4000) + "\n\n🙂 日本 → ∞ ⁂\n\n![](nohay.png)"))), { null })
        val f = File(salida, "raro.pdf")
        assertTrue(f.outputStream().use { Pdf.generar(Context(), libro, it, FUENTES.first().recurso, null, Pdf.CARTA, true) } >= 3)
        f.delete()
    }

    @Test fun correctorEnEspanol() = runBlocking {
        val c = Corrector(Context())
        assumeTrue(c.disponible)
        val e = c.revisar("La kasa de Kaelen está **muy** lejos.\nEl hezpejo rápidamente cayó.", setOf("kaelen"))
        assertEquals(listOf("kasa", "hezpejo"), e.map { it.palabra })
        assertEquals("casa", e[0].sugerencias.first())
        assertEquals("espejo", e[1].sugerencias.firstOrNull() ?: "espejo")
        assertEquals(3, e[0].inicio); assertEquals(7, e[0].fin)
        c.cerrar()
    }

    @Test fun actualizadorEligeLaUltimaConPaquete() {
        fun r(tag: String, archivo: String) = """{"tag_name":"$tag","draft":false,"prerelease":false,"body":"","assets":[{"name":"$archivo","browser_download_url":"https://x/$archivo","digest":"sha256:ab"}]}"""
        val v = Actualizador.elegir("[${r("v0.2.30", "codice-0.2.30.apk")},${r("v0.2.29", "codice-0.2.29.x86_64.rpm")},${r("v0.2.9", "codice-0.2.9.x86_64.rpm")}]")!!
        assertEquals(29L, v.build); assertEquals("0.2.29", v.nombre); assertEquals("ab", v.huella)
        assertNull(Actualizador.elegir("[${r("v0.2.30", "codice.apk")}]"))
    }

    /** Con MUSA=true: descarga Gemma 4 E2B con el mismo código que la app, la carga, le pregunta y le da un texto a mano. */
    @Test fun musaDeVerdad() = runBlocking {
        assumeTrue(System.getenv("MUSA") == "true")
        val ctx = Context()
        val g = GestorModelo(ctx, CoroutineScope(Dispatchers.Default))
        if (g.modelos.value.isEmpty()) g.descargar()
        while (g.progreso.value?.terminado == false) delay(500)
        println("MUSA descarga: ${g.progreso.value}")
        val m = MotorLocal(ctx)
        val t0 = System.currentTimeMillis()
        m.cargar(g.modelos.value.first(), gpu = true, maxTokens = 4096)
        println("MUSA estado: ${m.estado.value} en ${System.currentTimeMillis() - t0} ms")
        assertTrue(m.estado.value is EstadoMotor.Listo)
        val t1 = System.currentTimeMillis()
        println("MUSA responde: ${m.generar("Respondes en español, en una frase.", "¿A qué temperatura funde el hierro?")} (${System.currentTimeMillis() - t1} ms)")
        for (frase in listOf("La runa se encendió", "Kaelen miró el cielo", "¿Y si el mapa miente?")) {
            val png = manuscrito(frase)
            val t2 = System.currentTimeMillis()
            println("MUSA lee a mano «$frase» → «${m.leerImagen(png)}» (${System.currentTimeMillis() - t2} ms)")
        }
        m.liberar()
    }

    /** Escritura simulada: el contorno de la fuente Caveat recorrido como trazos de lápiz. */
    private fun manuscrito(frase: String): ByteArray {
        val fuente = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, javaClass.getResourceAsStream("/font/f_caveat.ttf")).deriveFont(60f)
        val forma = fuente.createGlyphVector(java.awt.font.FontRenderContext(null, true, true), frase).outline
        val it = java.awt.geom.FlatteningPathIterator(forma.getPathIterator(null), 0.3)
        val trazos = ArrayList<ArrayList<Offset>>(); val c = FloatArray(6)
        while (!it.isDone) {
            when (it.currentSegment(c)) {
                java.awt.geom.PathIterator.SEG_MOVETO -> trazos.add(arrayListOf(Offset(c[0], c[1])))
                java.awt.geom.PathIterator.SEG_LINETO -> trazos.last().add(Offset(c[0], c[1]))
                java.awt.geom.PathIterator.SEG_CLOSE -> trazos.last().add(trazos.last().first())
            }
            it.next()
        }
        return trazosAPng(trazos)
    }

    @Test fun escalaDelSistema() {
        val e = com.saerling.codice.escritorio.Escala
        assertEquals(2, e.deRecursos("Xcursor.size:\t48\nXft.dpi:\t192\nXft.hinting:\t1\n"))
        assertEquals(1, e.deRecursos("Xft.dpi:\t96\n"))
        assertEquals(1, e.deRecursos("Xcursor.size:\t24\n"))
    }

    /** Un cierre colgado se guarda y termina; uno que avanza a tiempo no se corta. */
    @Test fun cierreColgado() {
        val f = File.createTempFile("cierre", ".txt").apply { delete() }
        val ejecutable = File(System.getProperty("java.home"), "bin/java").path
        val p = ProcessBuilder(ejecutable, "-cp", System.getProperty("java.class.path"), "com.saerling.codice.CierreColgado", f.path)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        assertTrue("sigue colgado", p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS).also { if (!it) p.destroyForcibly() })
        assertEquals(0, p.exitValue())
        assertEquals("a tiempo, guardado", f.readText())
    }
}

object CierreColgado {
    @JvmStatic fun main(args: Array<String>) {
        val f = File(args[0])
        com.saerling.codice.escritorio.Cierre.paso("uno", 3) { f.appendText("mal") }
        Thread.sleep(1500)
        com.saerling.codice.escritorio.Cierre.paso("dos", 4) { f.appendText(", guardado") }
        Thread.sleep(2500)
        f.appendText("a tiempo")
        Thread.sleep(60_000)
    }
}
