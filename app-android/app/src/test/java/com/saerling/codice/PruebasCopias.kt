package com.saerling.codice

import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.Drive
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.util.Json
import com.saerling.codice.util.Ortografia
import com.saerling.codice.util.texto
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder

/** El diccionario propio y la conversación con Google Drive (contra un servidor de mentira). */
class PruebasCopias {
    private val dic by lazy { Ortografia(File("src/main/assets/es.dic").inputStream()) }

    @Test fun conoceElEspanol() {
        for (w in listOf("casa", "Casa", "CASA", "Colombia", "COLOMBIA", "dándoselo", "tenés", "vosotros", "habláramos", "rehacer", "pingüino", "ñandú", "a", "volvérselas")) assertTrue(w, dic.conoce(w))
        for (w in listOf("kasa", "hezpejo", "huviera", "derepente", "exelente", "colombia", "casaa", "xq")) assertFalse(w, dic.conoce(w))
    }

    @Test fun sugiereLoQueSuenaIgual() {
        fun primera(w: String) = dic.sugerir(w).first()
        assertEquals("casa", primera("kasa")); assertEquals("espejo", primera("hezpejo")); assertEquals("hubiera", primera("huviera")); assertEquals("quizá", primera("quiza"))
        assertEquals("de repente", primera("derepente")); assertEquals("decisión", primera("desición")); assertEquals("excelente", primera("exelente")); assertEquals("llave", primera("yave"))
        assertEquals("queso", primera("keso")); assertEquals("necesario", primera("nesesario")); assertEquals("a través", "través", primera("travez")); assertEquals("vergüenza", primera("bergüenza"))
        assertEquals("Quiso", primera("Qiso")); assertEquals("CASA", primera("KASA"))
        assertTrue(dic.sugerir("x").isEmpty()); assertEquals(dic.sugerir("caza").size, dic.sugerir("caza").map { it.lowercase() }.distinct().size)
    }

    @Test fun marcaSoloLoDudoso() {
        val t = "—Kaelen dijo que Tobías hiba.\n*Qiso* hablar con **Ilse**. Miró a Valdehierro.\n![pie rraro](imagenes/x.jpg)\n* * *\nEran las 10h."
        val r = Ortografia.revisar(t, dic, setOf("kaelen"), HashMap()).map { t.substring(it.first, it.last + 1) }
        assertEquals("los nombres en mitad de la frase no se marcan", listOf("hiba", "Qiso"), r)
    }

    @Test fun revisarUnaNovelaEsRapido() {
        val base = File("src/main/java/com/saerling/codice/datos/Demo.kt").readText()
        val t = buildString { while (length < 400_000) append(base).append('\n') }
        val vistas = HashMap<String, Boolean>()
        Ortografia.revisar(t.take(1000), dic, emptySet(), vistas)
        val t0 = System.nanoTime(); Ortografia.revisar(t, dic, emptySet(), vistas); val ms = (System.nanoTime() - t0) / 1_000_000
        println("Corrector: ${t.length} letras en $ms ms"); assertTrue("$ms ms", ms < 3000)
    }

    @Test fun laCopiaDeTodosNoTapaUnaBuenaConUnaIncompleta() {
        val raiz = java.nio.file.Files.createTempDirectory("copias").toFile(); val al = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        val bib = Biblioteca(raiz, al, Almacen()); bib.crear("Uno"); val malo = bib.crear("Dos", abrirlo = false)
        val zip = ByteArrayOutputStream(); assertEquals(bib.lista().size, bib.exportarTodo(zip))
        File(bib.carpeta, "$malo/proyecto.json").writeText("roto"); File(bib.carpeta, "$malo/${Repositorio.ANTERIOR}").delete()
        val e = runCatching { bib.exportarTodo(ByteArrayOutputStream()) }.exceptionOrNull()
        assertTrue("$e", e is Biblioteca.CopiaIncompleta)
        raiz.deleteRecursively()
    }

    @Test fun restaurarSigueAunqueUnoVengaDanado() {
        val zip = ByteArrayOutputStream()
        val raiz = java.nio.file.Files.createTempDirectory("copias").toFile(); val al = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        val bib = Biblioteca(raiz, al, Almacen()); val uno = bib.crear("Uno")
        java.util.zip.ZipOutputStream(zip).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("a.codice")); z.write("basura".toByteArray()); z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("b.codice")); z.write(ByteArrayOutputStream().also { bib.exportarRespaldo(uno, it) }.toByteArray()); z.closeEntry()
        }
        val antes = bib.lista().size
        bib.importarRespaldo(java.io.ByteArrayInputStream(zip.toByteArray()))
        assertEquals(antes + 1, bib.lista().size); assertEquals(1, bib.danadosAlRestaurar)
        raiz.deleteRecursively()
    }

    @Test fun lasTildesSueltasNoSeMarcan() {
        assertTrue(Ortografia.revisar(java.text.Normalizer.normalize("La canción de mañana.", java.text.Normalizer.Form.NFD), dic, emptySet(), HashMap()).isEmpty())
    }

    /** Lo mínimo de Drive v3: carpeta, lista, subida reanudable, reemplazo, bajada y borrado. */
    private class DriveFalso : AutoCloseable {
        val archivos = LinkedHashMap<String, Pair<Map<String, Any?>, ByteArray>>()
        var permiso = true
        private val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base get() = "http://127.0.0.1:${s.address.port}"
        private var pendiente = Triple("", emptyMap<String, Any?>(), "")

        init {
            s.createContext("/") { x ->
                val ruta = x.requestURI.path; val q = URLDecoder.decode(x.requestURI.rawQuery.orEmpty(), "UTF-8")
                val metodo = x.requestHeaders.getFirst("X-HTTP-Method-Override") ?: x.requestMethod
                val cuerpo = x.requestBody.readBytes()
                fun responde(n: Int, v: Any?) { val b = if (v is ByteArray) v else Json.stringify(v).toByteArray(); x.sendResponseHeaders(n, if (b.isEmpty()) -1 else b.size.toLong()); if (b.isNotEmpty()) x.responseBody.write(b); x.close() }
                when {
                    !permiso || x.requestHeaders.getFirst("Authorization") != "Bearer abc" -> responde(401, mapOf("error" to "x"))
                    ruta == "/sesion" -> { val (id, m, _) = pendiente; archivos[id] = (archivos[id]?.first.orEmpty() + m) to cuerpo; responde(200, mapOf("id" to id)) }
                    ruta.startsWith("/upload") -> {
                        val id = ruta.substringAfter("/files", "").trim('/').ifEmpty { "f${archivos.size + 1}" }
                        pendiente = Triple(id, Json.objeto(String(cuerpo))!!, ""); x.responseHeaders.add("Location", "$base/sesion"); responde(200, emptyMap<String, Any>())
                    }
                    metodo == "POST" -> { val id = "c${archivos.size + 1}"; archivos[id] = Json.objeto(String(cuerpo))!! to ByteArray(0); responde(200, mapOf("id" to id)) }
                    metodo == "DELETE" -> { archivos.remove(ruta.substringAfterLast('/')); responde(204, ByteArray(0)) }
                    "alt=media" in q -> responde(200, archivos.getValue(ruta.substringAfterLast('/')).second)
                    else -> {
                        val quiere = if ("value='carpeta'" in q) "carpeta" else "copia"
                        responde(200, mapOf("files" to archivos.filterValues { (it.first["appProperties"] as Map<*, *>)["codice"] == quiere }.map { (id, v) -> v.first + mapOf("id" to id, "modifiedTime" to "2026-12-24T10:00:00Z") }))
                    }
                }
            }
            s.start()
        }
        override fun close() = s.stop(0)
    }

    @Test fun subeReemplazaBajaYBorraEnDrive() = DriveFalso().use { g ->
        val d = Drive(g.base) { "abc" }
        assertTrue(d.listar().isEmpty())
        val f = File.createTempFile("copia", ".codice"); f.writeBytes(ByteArray(200_000) { it.toByte() })
        d.subir(f, "Kaelen · 2026-12-24.codice", "p1", "2026-12-24")
        val c = d.listar().single()
        assertEquals("p1", c.proyecto); assertEquals("2026-12-24", c.dia); assertEquals("Kaelen · 2026-12-24.codice", c.nombre)
        assertEquals("va dentro de la carpeta Códice", "Códice", g.archivos.getValue((g.archivos.getValue(c.id).first["parents"] as List<*>).single() as String).first.texto("name"))
        f.writeBytes("nuevo".toByteArray()); d.subir(f, c.nombre, "p1", c.dia, c.id)
        assertEquals("la del mismo día se reemplaza", 1, d.listar().size)
        val b = ByteArrayOutputStream(); d.bajar(c.id, b); assertArrayEquals("nuevo".toByteArray(), b.toByteArray())
        d.subir(f, "otra", "p1", "2026-12-25"); assertEquals("una sola carpeta", 1, g.archivos.values.count { it.first["name"] == "Códice" })
        d.borrar(c.id); assertEquals("otra", d.listar().single().nombre)
        g.permiso = false
        assertTrue(runCatching { d.listar() }.exceptionOrNull() is Drive.SinPermiso)
        f.delete(); Unit
    }
}
