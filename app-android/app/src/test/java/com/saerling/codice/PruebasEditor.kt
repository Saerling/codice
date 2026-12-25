package com.saerling.codice

import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.Posiciones
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Sincronizador
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.estilo.Menciones
import com.saerling.codice.util.Busqueda
import com.saerling.codice.util.Cambio
import com.saerling.codice.util.Historial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream

/** Buscar, deshacer, volver al punto, fichas en el cursor y proyectos que no se pueden leer. */
class PruebasEditor {
    private val alcance = CoroutineScope(Dispatchers.Default)
    private fun carpeta() = Files.createTempDirectory("codice").toFile()

    // ---- Buscar y reemplazar ----

    @Test fun buscaConYSinOpciones() {
        val t = "Kaelen miró a kaelen. KAELEN, Kaelensito y Kaélen."
        fun n(q: String, o: Busqueda.Opciones = Busqueda.Opciones()) = Busqueda.buscar(t, q, o).size
        assertEquals(4, n("kaelen"))
        assertEquals(3, n("kaelen", Busqueda.Opciones(entera = true)))
        assertEquals(2, n("Kaelen", Busqueda.Opciones(mayusculas = true)))
        assertEquals(5, n("kaelen", Busqueda.Opciones(sinTildes = true)))
        assertEquals(0, n(""))
        assertEquals("la ñ no es una n", 0, Busqueda.buscar("año", "ano", Busqueda.Opciones(sinTildes = true)).size)
        assertEquals("no se solapan", 2, Busqueda.buscar("aaaa", "aa").size)
        assertEquals(1, Busqueda.buscar("—¿Y tú?", "¿Y tú?", Busqueda.Opciones(entera = true)).size)
    }

    @Test fun reemplazaRespetandoMayusculas() {
        assertEquals("Hogar, hogar y HOGAR" to 3, Busqueda.cambiarTodo("Casa, casa y CASA", "casa", "hogar"))
        assertEquals("Con el nombre propio tal cual", "Ivo dijo" to 1, Busqueda.cambiarTodo("Kaelen dijo", "Kaelen", "Ivo"))
        assertEquals("" to 0, Busqueda.cambiarTodo("", "x", "y"))
        assertEquals("ab" to 2, Busqueda.cambiarTodo("a--b--", "--", ""))
        assertEquals("lo nuevo contiene lo viejo: no se repite", "aba baba" to 2, Busqueda.cambiarTodo("a ba", "a", "aba"))
    }

    @Test fun elTrozoSenalaLoHallado() {
        val t = "Primera línea.\n" + "palabra ".repeat(30) + "AQUÍ " + "otra ".repeat(40) + "\nÚltima."
        val r = Busqueda.buscar(t, "aquí").single()
        val (trozo, en) = Busqueda.trozo(t, r)
        assertEquals("AQUÍ", trozo.substring(en.first, en.last + 1))
        assertTrue(trozo.startsWith("…") && trozo.endsWith("…") && '\n' !in trozo)
        val (corto, enCorto) = Busqueda.trozo("hola", 0..3)
        assertEquals("hola", corto.substring(enCorto.first, enCorto.last + 1))
    }

    @Test fun reemplazarEnElLibroConservaQuienHablaYNoCuentaPalabras() {
        val r = Repositorio(carpeta(), alcance)
        val id = r.actual.escenasOrdenadas().first().third.id
        r.guardarTexto(id, "—Ven —dijo el hombre.\n—Kaelen, espera.\n—No.")
        val hoy = r.actual.palabrasHoy()
        r.asignarDialogo(id, Dialogos.huella("—Kaelen, espera."), "ilse")
        val (nuevo, _) = Busqueda.cambiarTodo(r.texto(id), "Kaelen", "Ivo de las Tres Torres")
        r.cambiarTexto(id, nuevo)
        assertEquals(nuevo, r.texto(id))
        assertEquals(hoy, r.actual.palabrasHoy())
        assertEquals("ilse", r.actual.escena(id)!!.dialogos[Dialogos.huella("—Ivo de las Tres Torres, espera.")])
        assertEquals("ilse", Dialogos.analizar(nuevo, r.actual.personajes(), r.actual.escena(id)!!.dialogos)[1].hablanteId)
    }

    // ---- Deshacer y rehacer ----

    private fun Historial.teclear(s: String, t0: Long, en: Int = texto.length): Long {
        var t = t0; var p = en
        for (c in s) { registrar(texto.substring(0, p) + c + texto.substring(p), p..p, p + 1..p + 1, t); p++; t += 100 }
        return t
    }

    @Test fun deshacePorPalabras() {
        val h = Historial("")
        h.teclear("Hola mundo cruel", 1000)
        assertEquals("Hola mundo ", h.deshacer()!!.texto)
        assertEquals("Hola ", h.deshacer()!!.texto)
        assertEquals("", h.deshacer()!!.texto)
        assertNull(h.deshacer())
        assertEquals("Hola ", h.rehacer()!!.texto)
        assertEquals("Hola mundo ", h.rehacer()!!.texto)
        h.teclear("feliz", 900_000)
        assertFalse("escribir borra lo que se podía rehacer", h.puedeRehacer)
        assertEquals("Hola mundo ", h.deshacer()!!.texto)
    }

    @Test fun deshacerDevuelveSiempreLoMismo() {
        val azar = java.util.Random(11)
        val h = Historial("Érase una vez")
        val vistos = arrayListOf(h.texto)
        repeat(400) { i ->
            val t = h.texto
            val a = azar.nextInt(t.length + 1); val b = (a + azar.nextInt(4)).coerceAtMost(t.length)
            val puesto = listOf("", "a", "é ", "\n", "—No", "palabra larga")[azar.nextInt(6)]
            h.registrar(t.substring(0, a) + puesto + t.substring(b), a..b, a + puesto.length..a + puesto.length, i * 300L, suelto = azar.nextInt(5) == 0)
            if (h.texto != vistos.last()) vistos.add(h.texto)
        }
        val ultimo = h.texto
        while (h.puedeDeshacer) assertTrue("cada paso pasa por algo que existió", h.deshacer()!!.texto in vistos)
        assertEquals("Érase una vez", h.texto)
        while (h.puedeRehacer) h.rehacer()
        assertEquals(ultimo, h.texto)
    }

    @Test fun borrarSeguidoSeJuntaYElReemplazoVaSolo() {
        val h = Historial("Uno dos tres")
        var t = 1000L
        repeat(4) { val x = h.texto; h.registrar(x.dropLast(1), x.length..x.length, x.length - 1..x.length - 1, t); t += 80 }
        assertEquals("Uno dos ", h.texto)
        h.registrar("Uno DOS ", 0..0, 0..0, t, suelto = true)
        h.teclear("x", t + 10)
        assertEquals("Uno DOS ", h.deshacer()!!.texto)
        assertEquals("Uno dos ", h.deshacer()!!.texto)
        assertEquals(12, h.deshacer()!!.let { assertEquals("Uno dos tres", it.texto); it.ini })
    }

    @Test fun loMarcadoSeCorreConElTexto() {
        val c = Cambio.entre("La kasa vieja", "La gran kasa vieja")
        assertEquals(8 to 12, c.mover(3, 7))
        assertEquals(0 to 2, c.mover(0, 2))
        assertNull(Cambio.entre("La kasa", "La kxsa").mover(3, 7))
    }

    // ---- Volver al punto ----

    @Test fun recuerdaDondeIbas() {
        val f = File(carpeta(), "posiciones.json")
        Posiciones(f).apply { poner("p/a", Posiciones.Lugar(120, 126, 90)); poner("p/b", Posiciones.Lugar(3)) }
        val otra = Posiciones(f)
        assertEquals(Posiciones.Lugar(120, 126, 90), otra.de("p/a"))
        assertNull(otra.de("p/c"))
        repeat(700) { otra.poner("x/$it", Posiciones.Lugar(it)) }
        assertNotNull(otra.de("x/699")); assertNull(otra.de("p/a"))
        f.writeText("{roto"); assertNull(Posiciones(f).de("p/a"))
    }

    // ---- Fichas en el cursor ----

    @Test fun reconoceElNombreEnElCursor() {
        val e = listOf(Entidad("k", "Kaelen", TipoEntidad.PERSONAJE), Entidad("l", "Luz", TipoEntidad.PERSONAJE), Entidad("i", "Ilse", TipoEntidad.PERSONAJE, alias = listOf("la herrera")), Entidad("p", "Kael", TipoEntidad.LUGAR, propuesta = true))
        val t = "Kaelen vio la luz. La herrera, no Luz, sonrió. Kaelensito."
        fun en(palabra: String, desde: Int = 0) = Menciones.enCursor(t, t.indexOf(palabra, desde) + 1, e)?.id
        assertEquals("k", en("Kaelen")); assertNull(en("luz")); assertEquals("i", en("herrera")); assertEquals("l", en("Luz")); assertNull(en("Kaelensito"))
        assertNull(Menciones.enCursor("", 0, e))
        assertEquals(listOf("k", "i", "l"), Menciones.en(t, e).map { it.id })
    }

    // ---- Un proyecto que no se puede leer ----

    @Test fun unProyectoDanadoNoSePisaYSeRecuperaDeSuCopia() {
        val dir = carpeta()
        val r = Repositorio(dir, alcance)
        val id = r.actual.escenasOrdenadas().first().third.id
        val texto = r.texto(id)
        r.guardarAhora()
        Repositorio(dir, alcance) // al abrirlo bien queda la copia
        // Después se creó otra escena que la copia no conoce, y el archivo se dañó.
        val r2 = Repositorio(dir, alcance)
        val nueva = r2.nuevaEscena(r2.actual.capitulos.first().id, "Nueva"); r2.guardarTexto(nueva, "Esto lo escribí hoy y no se puede perder."); r2.guardarAhora()
        File(dir, "proyecto.json").writeText("{\"titulo\": \"a med")
        val r3 = Repositorio(dir, alcance)
        assertTrue(r3.recuperado); assertFalse(r3.ilegible)
        assertEquals(r.actual.titulo, r3.actual.titulo)
        assertEquals(texto, r3.texto(id))
        assertEquals("Escenas recuperadas", r3.actual.capituloDe(nueva)!!.titulo)
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("proyecto.dañado") })
        assertFalse(Repositorio(dir, alcance).recuperado)
    }

    @Test fun sinCopiaSeAvisaYNoSeTocaNada() {
        val raiz = carpeta()
        val bib = Biblioteca(raiz, alcance, Almacen())
        val id = bib.repo.actual.escenasOrdenadas().first().third.id
        val texto = bib.repo.texto(id); val n = bib.repo.actual.escenasOrdenadas().count { bib.repo.texto(it.third.id).isNotBlank() }
        bib.repo.guardarAhora()
        val base = bib.repo.base
        val f = File(base, "proyecto.json"); File(base, Repositorio.ANTERIOR).delete(); f.writeText("roto")
        val b2 = Biblioteca(raiz, alcance, Almacen())
        assertTrue(b2.repo.ilegible)
        b2.repo.actualizar { it.copy(titulo = "X") }; b2.repo.guardarAhora()
        assertEquals("roto", f.readText())
        assertTrue("sale en la lista en vez de desaparecer", b2.lista().single().ilegible)
        // Ni sincronizar ni respaldar mezclan un proyecto que se ve vacío.
        assertTrue(runCatching { Sincronizador.fusionar(b2.repo, Repositorio(carpeta(), alcance), 0) }.isFailure)
        assertTrue(runCatching { Sincronizador.fusionar(Repositorio(carpeta(), alcance), b2.repo, 0) }.isFailure)
        b2.repo.rescatar("Rescatado"); b2.reabrir()
        assertFalse(b2.repo.ilegible)
        assertEquals("Rescatado", b2.repo.actual.titulo)
        assertEquals(texto, b2.repo.texto(id))
        assertEquals(n, b2.repo.actual.capitulos.sumOf { it.escenas.size })
    }

    @Test fun laCopiaInternaNoViajaYUnRespaldoRotoSeRechaza() {
        val bib = Biblioteca(carpeta(), alcance, Almacen())
        bib.repo.guardarAhora(); bib.reabrir()
        val zip = ByteArrayOutputStream().also { bib.exportarRespaldo(salida = it) }.toByteArray()
        ZipInputStream(ByteArrayInputStream(zip)).use { z -> assertTrue(generateSequence { z.nextEntry }.none { it.name == Repositorio.ANTERIOR }) }
        val roto = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(roto).use { z -> z.putNextEntry(java.util.zip.ZipEntry("proyecto.json")); z.write("{no".toByteArray()); z.closeEntry() }
        val antes = bib.lista().size
        assertTrue(runCatching { bib.importarRespaldo(ByteArrayInputStream(roto.toByteArray())) }.isFailure)
        assertEquals(antes, bib.lista().size)
        assertTrue(bib.carpeta.parentFile!!.listFiles()!!.none { it.name.startsWith("importando_") })
    }
}
