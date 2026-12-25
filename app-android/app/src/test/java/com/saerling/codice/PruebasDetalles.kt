package com.saerling.codice

import com.saerling.codice.datos.*
import com.saerling.codice.estilo.Genealogia
import com.saerling.codice.estilo.Reparto
import com.saerling.codice.formato.CapituloLibro
import com.saerling.codice.formato.Exportador
import com.saerling.codice.formato.Libro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

/** Exportar con partes y portada, certificado, árbol familiar, metas con fecha y reparto. */
class PruebasDetalles {
    private val png = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==")
    private val libro = Libro("Kaelen & Ilse", "Juan", listOf(
        CapituloLibro("Uno", "Parte I", listOf("Hola.")), CapituloLibro("Dos", "Parte I", listOf("Hola.")), CapituloLibro("Tres", "Parte <II>", listOf("Hola.")), CapituloLibro("Epílogo", "", listOf("Adiós.")),
    ), portada = png)

    private fun zip(b: ByteArray): Map<String, String> { val m = LinkedHashMap<String, String>(); ZipInputStream(ByteArrayInputStream(b)).use { z -> while (true) { val e = z.nextEntry ?: break; m[e.name] = String(z.readBytes()) } }; return m }
    private fun bienFormado(s: String) { javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }.newDocumentBuilder().parse(ByteArrayInputStream(s.toByteArray())) }

    @Test fun epubConPartesYPortada() {
        val m = zip(ByteArrayOutputStream().also { Exportador.epub(libro, it) }.toByteArray())
        m.filterKeys { it.endsWith(".xhtml") || it.endsWith(".opf") }.forEach { (n, s) -> runCatching { bienFormado(s) }.onFailure { throw AssertionError(n, it) } }
        val opf = m.getValue("OEBPS/content.opf")
        assertTrue("OEBPS/img/cubierta.png" in m && "properties=\"cover-image\"" in opf && "OEBPS/cubierta.xhtml" in m)
        assertTrue(opf.indexOf("idref=\"cubierta\"") < opf.indexOf("idref=\"portada\"") && opf.indexOf("idref=\"parte1\"") in 1 until opf.indexOf("idref=\"cap1\"") && opf.indexOf("idref=\"parte3\"") in opf.indexOf("idref=\"cap2\"") until opf.indexOf("idref=\"cap3\""))
        val nav = m.getValue("OEBPS/nav.xhtml")
        assertEquals(nav.split("<ol>").size, nav.split("</ol>").size)
        assertTrue("Parte &lt;II&gt;" in nav); assertTrue("el epílogo va fuera de la parte", Regex("</ol></li><li><a href=\"cap4.xhtml\"").containsMatchIn(nav))
        val sin = zip(ByteArrayOutputStream().also { Exportador.epub(libro.copy(portada = null, conPartes = false), it) }.toByteArray())
        assertTrue(sin.keys.none { "cubierta" in it || "parte" in it }); bienFormado(sin.getValue("OEBPS/nav.xhtml"))
    }

    @Test fun wordHtmlYTextoConPartes() {
        val m = zip(ByteArrayOutputStream().also { Exportador.docx(libro, it) }.toByteArray())
        val doc = m.getValue("word/document.xml"); bienFormado(doc); bienFormado(m.getValue("word/styles.xml"))
        assertEquals(2, doc.split("w:val=\"Parte\"").size - 1); assertTrue("word/media/cubierta.png" in m && "media/cubierta.png" in m.getValue("word/_rels/document.xml.rels"))
        val html = Exportador.html(libro); assertEquals(2, html.split("<h1 class=\"parte\">").size - 1); assertTrue("data:image/png;base64," in html)
        val md = Exportador.markdown(libro); assertTrue("# Parte I\n\n## Uno" in md); assertEquals(1, md.split("# Parte I\n").size - 1)
        assertTrue(Exportador.textoPlano(libro).contains("PARTE I\n")); assertFalse("Parte" in Exportador.markdown(libro.copy(conPartes = false)))
        assertNull("la misma parte no se repite", libro.copy(capitulos = libro.capitulos + CapituloLibro("x", "Parte <II>", emptyList())).parteEn(4))
    }

    @Test fun loPegadoEsLoQueSePego() {
        val a = "Uno. La lluvia caía."
        assertEquals(com.saerling.codice.util.Cambio(5, "", "La luna roja habló. "), com.saerling.codice.util.Cambio.enSeleccion(a, 5, 5, "Uno. La luna roja habló. La lluvia caía."))
        assertEquals(com.saerling.codice.util.Cambio(5, "La lluvia", "La luna"), com.saerling.codice.util.Cambio.enSeleccion(a, 5, 14, "Uno. La luna caía."))
        // Si el cambio no fue en la selección (el teclado corrigió otra cosa), se busca.
        assertEquals("Dos", com.saerling.codice.util.Cambio.enSeleccion(a, 5, 5, "Dos. La lluvia caía.").puesto)
    }

    @Test fun losVinculosInventadosTienenDireccion() {
        for (x in listOf("Odia", "Protege", "Rey de los", "Mentor de", "Amor no correspondido")) assertTrue(x, vinculoConSentido(x))
        for (x in listOf("Pareja", "Hermanos", "Rivales")) assertFalse(x, vinculoConSentido(x))
    }

    @Test fun elCertificadoDiceLoPegado() {
        val hoy = System.currentTimeMillis()
        fun c(p: Proyecto) = Exportador.certificadoAutoria(p, libro).joinToString("\n")
        val p = Proyecto("p", "K", creado = hoy, pegadasDesde = hoy)
        assertTrue("no detectó texto importado ni pegado" in c(p)); assertFalse("no hay registro" in c(p))
        val q = c(p.copy(palabrasPegadas = 320, palabrasImportadas = 50)); assertTrue("50 importadas" in q && "320 pegadas" in q); assertFalse("no detectó" in q)
        val viejo = c(p.copy(creado = hoy - 40L * 86_400_000)); assertTrue("no hay registro" in viejo); assertTrue("no hay registro" in c(p.copy(creado = 0)) && "no hay registro" in c(p.copy(pegadasDesde = 0)) && "no hay registro" in c(p.copy(rescatado = true))); assertFalse("1970" in c(p.copy(pegadasDesde = 0)))
    }

    private fun arbol(vararg r: Triple<String, String, String>) = Genealogia.armar(r.mapIndexed { i, (a, t, b) -> Relacion("$i", a, b, t) }) { it != "fantasma" }
    private fun revisar(a: Genealogia.Arbol) {
        a.lugar.entries.groupBy { it.value.second }.values.forEach { f -> f.map { it.value.first }.sorted().zipWithNext { x, y -> assertTrue("se pisan: $f", y - x >= 0.999f) } }
        assertTrue(a.lugar.values.all { it.first >= 0f && it.second >= 0 })
    }

    @Test fun elArbolPoneACadaQuienEnSuSitio() {
        val a = arbol(Triple("abuela", "Pareja", "abuelo"), Triple("abuela", "Padre o madre de", "mama"), Triple("abuelo", "Padre o madre de", "mama"), Triple("abuela", "Padre o madre de", "tio"),
            Triple("mama", "Pareja", "papa"), Triple("yo", "Hijo o hija de", "mama"), Triple("yo", "Hijo o hija de", "papa"), Triple("mama", "Padre o madre de", "hermana"), Triple("papa", "Adoptó a", "ivo"), Triple("fantasma", "Pareja", "yo"), Triple("yo", "Hermanos", "hermana"))
        revisar(a)
        assertEquals(setOf("abuela", "abuelo"), a.lugar.filterValues { it.second == 0 }.keys); assertEquals(setOf("mama", "papa", "tio"), a.lugar.filterValues { it.second == 1 }.keys); assertEquals(setOf("yo", "hermana", "ivo"), a.lugar.filterValues { it.second == 2 }.keys)
        assertEquals("la pareja va junta", 1f, kotlin.math.abs(a.lugar.getValue("mama").first - a.lugar.getValue("papa").first), 0.01f)
        assertTrue(a.descendencias.single { it.hijo == "ivo" }.adoptivo); assertTrue("ya cuelgan de mamá", a.hermanos.isEmpty()); assertEquals(3, a.alto)
    }

    @Test fun elArbolNoSeCuelgaConCirculosNiConFamiliasGrandes() {
        revisar(arbol(Triple("a", "Padre o madre de", "b"), Triple("b", "Padre o madre de", "c"), Triple("c", "Padre o madre de", "a"), Triple("a", "Pareja", "a")))
        revisar(arbol(Triple("a", "Pareja", "b"), Triple("b", "Expareja", "c"), Triple("c", "Pareja", "d"), Triple("d", "Pareja", "a"), Triple("a", "Padre o madre de", "d")))
        val muchos = (1..60).map { Triple("p${it / 2}", "Padre o madre de", "p$it") }.filter { it.first != it.third } + (1..20).map { Triple("p$it", "Pareja", "x$it") }
        revisar(arbol(*muchos.toTypedArray())); assertTrue(arbol().lugar.isEmpty())
    }

    @Test fun laFechaLimiteDiceCuantoTocaAlDia() {
        val hoy = LocalDate.of(2026, 12, 21) // lunes
        fun p(palabras: Int, limite: String, descanso: List<Int> = emptyList(), dias: Map<String, Int> = emptyMap()) = Proyecto("p", "K", palabrasPorDia = dias, ajustes = Ajustes(metaProyecto = 10_000, fechaLimite = limite, descanso = descanso),
            capitulos = listOf(Capitulo("c", "c", escenas = listOf(Escena("e", "e", palabras = palabras)))))
        assertNull(PlanMeta.de(p(0, ""), hoy)); assertNull(PlanMeta.de(p(0, "mañana"), hoy))
        PlanMeta.de(p(3000, "2026-12-30"), hoy)!!.let { assertEquals(10, it.dias); assertEquals(700, it.porDia); assertNull(it.fin) }
        assertEquals("sin sábado ni domingo", 8, PlanMeta.de(p(3000, "2026-12-30", listOf(6, 7)), hoy)!!.dias)
        // Lo escrito hoy no baja la cuota de hoy.
        PlanMeta.de(p(3500, "2026-12-30", dias = mapOf("2026-12-21" to 500)), hoy)!!.let { assertEquals(700, it.porDia); assertEquals(500, it.ritmo); assertEquals(LocalDate.of(2027, 1, 3), it.fin) }
        PlanMeta.de(p(3000, "2026-12-01"), hoy)!!.let { assertEquals(0, it.dias); assertEquals(0, it.porDia) }
        assertEquals(0, PlanMeta.de(p(12_000, "2026-12-30"), hoy)!!.faltan)
        assertEquals(1000, Reto("r", "r", "2026-12-01", "2026-12-30", 10_000).porDia(0, hoy = hoy))
        assertEquals("lo de hoy no baja la cuota", 1000, Reto("r", "r", "2026-12-01", "2026-12-30", 10_000).porDia(100, 100, hoy))
    }

    @Test fun elRepartoCuentaQuienHablaYQuienesCoinciden() {
        val k = Entidad("k", "Kaelen", TipoEntidad.PERSONAJE); val i = Entidad("i", "Ilse", TipoEntidad.PERSONAJE); val v = Entidad("v", "Ivo", TipoEntidad.PERSONAJE)
        val r = Reparto.calcular(listOf(
            Reparto.EscenaTexto("1", "E1.1", "—Uno dos tres —dijo Kaelen.\nIlse miró.", "k", emptyMap()),
            Reparto.EscenaTexto("2", "E1.2", "—Hola —dijo Ilse.\n—¿Y tú quién eres?", "", emptyMap()),
            Reparto.EscenaTexto("3", "E1.3", "", "v", emptyMap()),
        ), listOf(k, i, v))
        val f = r.filas.associateBy { it.id }
        assertEquals(3, f.getValue("k").dichas); assertEquals(1, f.getValue("i").dichas); assertEquals(4, r.sinHablante)
        assertEquals(setOf(0, 1), f.getValue("i").escenas); assertFalse("una escena vacía no cuenta", "v" in f)
        assertEquals(Triple("i", "k", 1), r.juntos.single()); assertEquals(r.total, r.dichas + r.narradas)
    }

    @Test fun lasMetasYLosPegadosSeGuardan() {
        val p = Proyecto("p", "K", palabrasPegadas = 7, pegadasDesde = 99, ajustes = Ajustes(fechaLimite = "2027-01-01", descanso = listOf(6, 7)))
        val q = Serializacion.desdeMapa(com.saerling.codice.util.Json.objeto(com.saerling.codice.util.Json.stringify(Serializacion.aMapa(p)))!!)
        assertEquals(p.ajustes, q.ajustes); assertEquals(7, q.palabrasPegadas); assertEquals(99L, q.pegadasDesde)
    }
}
