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

    // ---- Lo que encontró la auditoría ----

    private fun danar(dir: File, copia: Boolean = true) { File(dir, "proyecto.json").writeText("roto"); if (copia) File(dir, Repositorio.ANTERIOR).delete() }

    @Test fun rescatarNoAplanaElProyectoDelOtroEquipo() {
        val a = Repositorio(carpeta(), alcance); a.guardarAhora()
        val otro = carpeta(); a.base.copyRecursively(otro, overwrite = true)
        val b = Repositorio(otro, alcance)
        val id = a.actual.escenasOrdenadas().first().third.id
        a.guardarTexto(id, "Lo último, solo en el teléfono."); a.guardarAhora()
        val orden = b.actual.capitulos.map { c -> c.titulo to c.escenas.map { it.id } }
        danar(a.base)
        Repositorio(a.base, alcance).rescatar("Rescatado")
        val r = Repositorio(a.base, alcance)
        assertTrue(r.actual.rescatado)
        r.abrirEscena(id) // tocarlo lo hace «más nuevo», y aun así manda el orden del otro
        Sincronizador.fusionar(r, b, 0)
        assertEquals(b.actual.titulo, r.actual.titulo)
        assertEquals(orden, r.actual.capitulos.map { c -> c.titulo to c.escenas.map { it.id } })
        assertEquals("Lo último, solo en el teléfono.", r.texto(id))
        assertFalse(r.actual.rescatado)
        assertEquals(b.actual.entidades.size, r.actual.entidades.size)
        // Y del otro lado pasa lo mismo.
        Sincronizador.fusionar(b, Repositorio(a.base, alcance), 0)
        assertEquals(orden, b.actual.capitulos.map { c -> c.titulo to c.escenas.map { it.id } })
    }

    @Test fun alRecuperarDeLaCopiaElTextoNuevoGanaAlSincronizar() {
        val a = Repositorio(carpeta(), alcance); a.guardarAhora()
        val id = a.actual.escenasOrdenadas().first().third.id
        Repositorio(a.base, alcance) // copia de hoy
        a.guardarTexto(id, "T1 que ya se había sincronizado."); a.guardarAhora()
        val otro = carpeta(); a.base.copyRecursively(otro, overwrite = true)
        Thread.sleep(20)
        a.guardarTexto(id, "T2, lo más nuevo de todo."); a.guardarAhora()
        danar(a.base, copia = false)
        val r = Repositorio(a.base, alcance)
        assertTrue(r.recuperado)
        Sincronizador.fusionar(r, Repositorio(otro, alcance), 0)
        assertEquals("T2, lo más nuevo de todo.", r.texto(id))
        assertEquals(6, r.actual.escena(id)!!.palabras)
    }

    @Test fun unirUnCapituloNoPierdeNadaYSePuedeDeshacer() {
        val r = Repositorio(carpeta(), alcance)
        val cap = r.actual.capitulos.first()
        val una = cap.escenas.first().id
        cap.escenas.drop(1).forEach { r.eliminarEscena(it.id) }
        val dos = r.nuevaEscena(cap.id, "B")
        r.guardarTexto(una, "Primera parte."); r.guardarTexto(dos, "Segunda parte.")
        val hoja = r.unirCapitulo(cap.id)!!
        assertEquals("Primera parte.\n\n* * *\n\nSegunda parte.", r.texto(hoja))
        assertEquals(listOf(hoja), r.actual.capitulos.first().escenas.map { it.id })
        // Un editor de una parte que se cierra tarde no la resucita.
        r.guardarTexto(dos, "tarde")
        assertEquals("", r.texto(dos))
        assertTrue(r.desunirCapitulo(cap.id))
        assertEquals(listOf("Primera parte.", "Segunda parte."), r.actual.capitulos.first().escenas.map { r.texto(it.id) })
    }

    @Test fun sincronizarDespuesDeUnirNoDuplicaYConservaLoEscritoEnElOtroEquipo() {
        val a = Repositorio(carpeta(), alcance)
        val cap = a.actual.capitulos.first()
        val una = cap.escenas.first().id
        cap.escenas.drop(1).forEach { a.eliminarEscena(it.id) }
        val dos = a.nuevaEscena(cap.id, "B")
        a.guardarTexto(una, "Primera parte."); a.guardarTexto(dos, "Segunda parte."); a.guardarAhora()
        val otro = carpeta(); a.base.copyRecursively(otro, overwrite = true)
        val hoja = a.unirCapitulo(cap.id)!!
        Thread.sleep(20)
        val b = Repositorio(otro, alcance)
        Sincronizador.fusionar(a, b, 0)
        assertEquals(listOf(hoja), a.actual.capitulos.first().escenas.map { it.id })
        Thread.sleep(20)
        b.guardarTexto(dos, "Segunda parte, cambiada en el celular."); b.guardarAhora()
        Sincronizador.fusionar(a, b, 0)
        val partes = a.actual.capitulos.first().escenas.map { a.texto(it.id) }
        assertTrue(partes.contains("Segunda parte, cambiada en el celular."))
        assertTrue(partes.contains("Primera parte.\n\n* * *\n\nSegunda parte."))
    }

    @Test fun sinProyectoJsonNoApareceElEjemplo() {
        val raiz = carpeta()
        val bib = Biblioteca(raiz, alcance, Almacen())
        val id = bib.crear("Mi novela"); bib.repo.guardarTexto(bib.repo.actual.ultimaEscenaId, "Texto mío."); bib.repo.guardarAhora(); bib.reabrir()
        File(bib.repo.base, "proyecto.json").delete()
        val b2 = Biblioteca(raiz, alcance, Almacen())
        assertEquals(id, b2.repo.base.name); assertTrue(b2.repo.recuperado); assertEquals("Mi novela", b2.repo.actual.titulo)
        // Sin copia tampoco: se avisa.
        File(b2.repo.base, "proyecto.json").delete(); File(b2.repo.base, Repositorio.ANTERIOR).delete()
        assertTrue(Biblioteca(raiz, alcance, Almacen()).repo.ilegible)
    }

    @Test fun unProyectoIlegibleEnLaPapeleraSeVeYNoSeBorraSolo() {
        val raiz = carpeta()
        val bib = Biblioteca(raiz, alcance, Almacen())
        val id = bib.crear("Uno", abrirlo = false); bib.crear("Dos")
        danar(File(bib.carpeta, id))
        bib.eliminar(id)
        assertEquals(id, bib.papelera().single().id); assertTrue(bib.papelera().single().ilegible)
        val d = bib.carpetaPapelera.listFiles()!!.single(); d.renameTo(File(bib.carpetaPapelera, "${id}__1000"))
        val b2 = Biblioteca(raiz, alcance, Almacen())
        assertEquals("treinta días después sigue ahí", 1, b2.papelera().size)
        b2.restaurarProyecto(id); assertTrue(File(b2.carpeta, id).exists())
    }

    @Test fun rescatarConUnaEscenaIlegibleDejaRespaldar() {
        val raiz = carpeta()
        val r = Biblioteca(raiz, alcance, Almacen()).let { it.crear("X"); it.repo }
        val otra = r.nuevaEscena(r.actual.capitulos.first().id, "B"); r.guardarTexto(r.actual.ultimaEscenaId, "Se lee."); r.guardarTexto(otra, "No se leerá"); r.guardarAhora()
        File(r.base, "escenas/$otra.md").writeBytes(Almacen.MAGIA + ByteArray(40))
        danar(r.base)
        val bib = Biblioteca(raiz, alcance, Almacen())
        assertTrue(bib.repo.ilegible); assertEquals(1 to 2, bib.repo.escenasLegibles())
        bib.repo.rescatar("X"); bib.reabrir()
        assertEquals("los dos proyectos se copian", 2, bib.exportarTodo(ByteArrayOutputStream()))
        assertTrue("lo ilegible sigue en el disco", File(r.base, "escenas").listFiles()!!.any { ".ilegible-" in it.name })
    }

    @Test fun laPapeleraNoSePierdeAlRecuperar() {
        val r = Repositorio(carpeta(), alcance); r.guardarAhora()
        val ids = r.actual.escenasOrdenadas().map { it.third.id }.filter { r.texto(it).isNotBlank() }
        r.eliminarEscena(ids[0]); r.guardarAhora()
        Repositorio(r.base, alcance) // la copia sabe que ids[0] está en la papelera
        r.restaurar(r.actual.papelera.last().id); val t1 = r.texto(ids[1]); r.eliminarEscena(ids[1]); r.guardarAhora()
        danar(r.base, copia = false)
        val r2 = Repositorio(r.base, alcance)
        assertNotNull("restaurada después de la copia", r2.actual.escena(ids[0]))
        assertTrue(r2.actual.papelera.isEmpty())
        assertEquals("borrada después de la copia: vuelve con su texto", t1, r2.texto(ids[1]))
    }

    @Test fun recuperarNoPisaLaCopiaBuenaConLoDanado() {
        val r = Repositorio(carpeta(), alcance); r.guardarAhora(); Repositorio(r.base, alcance)
        val copia = File(r.base, Repositorio.ANTERIOR)
        copia.setLastModified(System.currentTimeMillis() - 5 * 3600_000L)
        danar(r.base, copia = false)
        assertTrue(Repositorio(r.base, alcance).recuperado)
        assertNotNull("la copia sigue sana", Repositorio.leerProyecto(copia, Almacen()))
    }

    @Test fun unCapituloDeLaPapeleraNoDuplicaLasEscenasRecuperadas() {
        val r = Repositorio(carpeta(), alcance)
        val cap = r.actual.capitulos.first { c -> c.escenas.any { r.texto(it.id).isNotBlank() } }
        r.eliminarCapitulo(cap.id); r.guardarAhora(); Repositorio(r.base, alcance)
        val el = r.actual.papelera.last { it.tipo == "capitulo" }
        r.restaurar(el.id); r.guardarAhora()
        danar(r.base, copia = false)
        val r2 = Repositorio(r.base, alcance)
        assertTrue(r2.recuperado)
        r2.actual.papelera.firstOrNull { it.id == el.id }?.let { r2.restaurar(it.id) }
        val ids = r2.actual.capitulos.flatMap { it.escenas }.map { it.id }
        assertEquals("ninguna dos veces", ids.distinct(), ids)
        assertTrue(ids.containsAll(cap.escenas.filter { r2.texto(it.id).isNotBlank() }.map { it.id }))
    }

    @Test fun unJsonVacioNoPisaLaCopia() {
        val r = Repositorio(carpeta(), alcance); r.guardarAhora(); Repositorio(r.base, alcance)
        for (malo in listOf("{}", "{\"titulo\":\"x\"}", "[]", "")) {
            File(r.base, "proyecto.json").writeText(malo)
            val r2 = Repositorio(r.base, alcance)
            assertTrue(malo, r2.recuperado); assertEquals(r.actual.titulo, r2.actual.titulo); assertEquals(r.actual.capitulos.size, r2.actual.capitulos.size)
        }
    }

    @Test fun dosLineasIgualesConservanAQuienHabla() {
        val r = Repositorio(carpeta(), alcance)
        val id = r.actual.escenasOrdenadas().first().third.id
        r.guardarTexto(id, "—Kaelen.\nX\n—Kaelen."); r.asignarDialogo(id, Dialogos.huella("—Kaelen."), "ilse")
        r.trasladarDialogos(id, "—Kaelen.\nX\n—Kaelen.", "—Ivo.\nX\n—Kaelen.")
        assertEquals(setOf(Dialogos.huella("—Ivo."), Dialogos.huella("—Kaelen.")), r.actual.escena(id)!!.dialogos.keys)
        r.trasladarDialogos(id, "—Ivo.\nX\n—Ivo.", "—Kaelen.\nX\n—Kaelen.")
        assertEquals(setOf(Dialogos.huella("—Kaelen.")), r.actual.escena(id)!!.dialogos.keys)
    }

    @Test fun unaCopiaConTodosLosProyectosSeRestauraEntera() {
        val bib = Biblioteca(carpeta(), alcance, Almacen())
        bib.crear("Uno"); bib.repo.guardarTexto(bib.repo.actual.ultimaEscenaId, "Primero."); bib.crear("Dos"); bib.repo.guardarTexto(bib.repo.actual.ultimaEscenaId, "Segundo.")
        val zip = ByteArrayOutputStream(); val n = bib.exportarTodo(zip)
        val otro = Biblioteca(carpeta(), alcance, Almacen()); val antes = otro.lista().size
        otro.importarRespaldo(ByteArrayInputStream(zip.toByteArray()))
        assertEquals(antes + n, otro.lista().size)
        assertTrue(otro.lista().map { it.titulo }.containsAll(listOf("Uno", "Dos")))
    }
}
