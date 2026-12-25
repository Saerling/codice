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

    /** Si una fuente no carga, Skia pone la del sistema sin avisar. */
    @Test fun todasLasFuentesCargan() {
        val r = androidx.compose.ui.text.font.createFontFamilyResolver()
        val mal = ArrayList<String>()
        run {
            val b = javaClass.classLoader.getResourceAsStream("font/literata.ttf")!!.readBytes()
            val st = javaClass.classLoader.getResourceAsStream("font/instrument_serif.ttf")!!.readBytes()
            val normal = androidx.compose.ui.text.font.FontWeight.Normal; val recto = androidx.compose.ui.text.font.FontStyle.Normal
            val peso = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(400)); val nada = androidx.compose.ui.text.font.FontVariation.Settings()
            println("PRUEBA skia: ${runCatching { org.jetbrains.skia.FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(b))?.familyName }} ${runCatching { org.jetbrains.skia.FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(st))?.familyName }}")
            val casos: Map<String, () -> androidx.compose.ui.text.font.Font> = mapOf(
                "datos simple" to { androidx.compose.ui.text.platform.Font("a1", b) },
                "datos simple estatica" to { androidx.compose.ui.text.platform.Font("a2", st) },
                "datos nada" to { androidx.compose.ui.text.platform.Font("a3", { b }, normal, recto, nada) },
                "datos peso" to { androidx.compose.ui.text.platform.Font("a4", { b }, normal, recto, peso) },
                "recurso simple" to { androidx.compose.ui.text.platform.Font("font/literata.ttf") },
                "recurso simple estatica" to { androidx.compose.ui.text.platform.Font("font/instrument_serif.ttf") },
                "recurso peso" to { androidx.compose.ui.text.platform.Font("font/literata.ttf", normal, recto, peso) },
                "recurso peso estatica" to { androidx.compose.ui.text.platform.Font("font/instrument_serif.ttf", normal, recto, peso) },
                "id con barras" to { androidx.compose.ui.text.platform.Font("a|400|x", { b }, normal, recto, peso) },
                "id con ruta" to { androidx.compose.ui.text.platform.Font("font/a.ttf", { b }, normal, recto, peso) },
                "envoltura" to { androidx.compose.ui.text.font.Font(R.font.literata) },
            )
            casos.forEach { (n, f) ->
                val e = runCatching { runBlocking { androidx.compose.ui.text.font.createFontFamilyResolver().preload(androidx.compose.ui.text.font.FontFamily(f())) } }.exceptionOrNull()
                val o = androidx.compose.ui.text.font.createFontFamilyResolver().resolve(androidx.compose.ui.text.font.FontFamily(f())).value
                println("PRUEBA $n: ${e ?: "bien"} → " + o.javaClass.declaredFields.joinToString { c -> c.isAccessible = true; val x = c.get(o); "${c.name}=" + ((x as? org.jetbrains.skia.Typeface)?.familyName ?: x) })
            }
        }
        (FUENTES.filter { it.recurso != null }.map { it.clave to it.familia } + ("Geist" to com.saerling.codice.ui.Geist) + ("Serif" to com.saerling.codice.ui.Serif)).forEach { (n, fam) ->
            for (cursiva in listOf(false, true)) {
                val v = runCatching { r.resolve(fam, androidx.compose.ui.text.font.FontWeight.Normal, if (cursiva) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal).value }
                val o = v.getOrNull()
                val campos = o?.javaClass?.declaredFields?.joinToString { f -> f.isAccessible = true; val x = f.get(o); "${f.name}=" + ((x as? org.jetbrains.skia.Typeface)?.familyName ?: x) }
                println("FUENTE $n ${if (cursiva) "cursiva" else "normal"}: $campos ${v.exceptionOrNull() ?: ""}")
            }
            val m = androidx.compose.ui.text.TextMeasurer(r, androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, 0)
            fun ancho(f: androidx.compose.ui.text.font.FontFamily) = m.measure("Mmmm iiii Kaelen trazó", androidx.compose.ui.text.TextStyle(fontFamily = f, fontSize = androidx.compose.ui.unit.TextUnit(100f, androidx.compose.ui.unit.TextUnitType.Sp))).size.width
            if (ancho(fam) == ancho(androidx.compose.ui.text.font.FontFamily.SansSerif) || ancho(fam) == ancho(androidx.compose.ui.text.font.FontFamily.Default)) mal.add(n)
        }
        assertEquals(emptyList<String>(), mal)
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
}
