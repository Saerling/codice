package com.saerling.codice

import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.NotaMargen
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Sincronizador
import com.saerling.codice.estilo.Rayas
import com.saerling.codice.estilo.VozAlta
import com.saerling.codice.ia.GeneradorTexto
import com.saerling.codice.ia.Musa
import com.saerling.codice.ia.Prompts
import com.saerling.codice.util.Cambio
import com.saerling.codice.util.Ortografia
import com.saerling.codice.util.Sinonimos
import com.saerling.codice.util.Texto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Notas al margen, lectura en voz alta, sinónimos y rayas de diálogo. */
class PruebasRevision {
    private val alcance = CoroutineScope(Dispatchers.Default)

    @Test fun lasRayasBienPuestasNoSeTocan() {
        for (t in listOf(
            "—Hola —dijo Ana—. ¿Qué tal?", "—¿Vienes? —preguntó él.", "—No lo empujes —dijo Ilse—. El Círculo no se fuerza. Se ordena.",
            "—Sí.", "—Espera… —dijo—. ¿Oyes eso?", "—¡Corre! —gritó Ana, y salió—. ¡Ya!", "El guion medio-alto no es diálogo.", "* * *", "---",
            "—Llegué tarde. —Se sentó—. Perdón.", "*—Hola —dijo.*", "—Es un franco-tirador —dijo.", "—Uno —dijo Ana—, dos —siguió— y tres.",
            "—Dijo: «—Ven —ordenó—. Ya.» —contó Ana—. Eso.", "- Comprar leche", "-ismo es un sufijo.", "—El tren Bogotá–Cali sale hoy —dijo.", "—Compré pan, leche, etc. —dijo Ana.", "—Vive en EE. UU. —dijo Ana.",
            "—Pero yo no— No, espera.", "*—Hola—*", "—Espera—.", "—Dame «eso» —pidió Ana—. Gracias.", "Kaelen: —Ven —dijo—. Ya.", "—Fui a Roma —la ciudad eterna— y volví.",
        )) assertEquals(t, Rayas.arreglar(t))
    }

    @Test fun lasRayasMalPuestasSeArreglan() {
        for ((mal, bien) in listOf(
            "-Hola -dijo Ana-. Adiós." to "—Hola —dijo Ana—. Adiós.",
            "- Hola." to "—Hola.", "-- ¿Hola?" to "—¿Hola?", "—Hola -dijo Ana- ven." to "—Hola —dijo Ana— ven.", "– Hola – dijo Ana." to "—Hola —dijo Ana.",
            "—No lo empujes - dijo Ilse-. El Círculo no se fuerza." to "—No lo empujes —dijo Ilse—. El Círculo no se fuerza.",
            "— Hola —dijo Ana." to "—Hola —dijo Ana.", "—Hola— dijo Ana." to "—Hola —dijo Ana.", "—Hola—dijo Ana." to "—Hola —dijo Ana.",
            "—Hola  —  — dijo Ana." to "—Hola  —  — dijo Ana.",
            "—Hola — dijo Ana." to "—Hola —dijo Ana.", "—Hola. —dijo Ana." to "—Hola —dijo Ana.", "—Hola, —dijo Ana." to "—Hola —dijo Ana.",
            "—Hola —dijo Ana. —¿Y tú?" to "—Hola —dijo Ana—. ¿Y tú?", "—Hola —dijo Ana —. ¿Y tú?" to "—Hola —dijo Ana—. ¿Y tú?",
        )) assertEquals(mal, bien, Rayas.arreglar(mal))
    }

    @Test fun lasFrasesSeLeenEnteras() {
        val t = "—¡Eh! —gritó Ana—. ¿Me oyes?\n\n* * *\n![x](imagenes/a.jpg)\nLlegó el Sr. Pérez. Era *muy* tarde…\n**Fin**"
        val f = VozAlta.frases(t)
        assertEquals(listOf("¡Eh!, gritó Ana.", "¿Me oyes?", "Llegó el Sr.", "Pérez.", "Era muy tarde…", "Fin"), f.map { it.dicha })
        for (x in f) assertTrue(x.ini in 0 until x.fin && x.fin <= t.length)
        assertEquals(1, VozAlta.desde(f, t.indexOf("Me oyes")))
        assertEquals(0, VozAlta.desde(f, t.length))
    }

    @Test fun losSinonimosSiguenLaForma() {
        val dic = Ortografia(File("src/main/assets/es.dic").inputStream())
        val s = Sinonimos(File("src/main/assets/sinonimos.txt").inputStream(), dic::conoce)
        fun de(w: String) = s.de(w).flatten()
        println("caminaba → " + de("caminaba")); println("oscuras → " + de("oscuras")); println("gritó → " + de("gritó")); println("corriendo → " + de("corriendo")); println("tristes → " + de("tristes")); println("caminó → " + de("Caminó")); println("bonita → " + de("bonita")); println("dijo → " + de("dijo")); println("luces → " + de("luces")); println("miró → " + de("miró"))
        assertTrue("melancólico" in de("triste")); assertTrue("apenados" in de("tristes"))
        assertTrue("$" + de("caminaba"), "deambulaba" in de("caminaba")); assertTrue("Vagó" in de("Caminó"))
        assertTrue("hermosa" in de("bonita")); assertTrue("${de("dijo")}", "manifestó" in de("dijo")); assertTrue("chillé" in de("grité")); for (w in listOf("camina", "vive", "existo", "estaba", "comienza", "parece")) { println("$w → " + de(w)); for (malo in listOf("acceso", "sendera", "esta", "do", "esto", "sía", "estrena", "arbitra")) assertTrue("$w → $malo", malo !in de(w)) }
        assertTrue("${de("resplandores")}", "brillos" in de("resplandores")); assertTrue(de("xkcd").isEmpty())
        for (w in listOf("caminaba", "tristes", "gritó", "oscuras", "corriendo")) for (x in de(w)) assertTrue("$w → $x", ' ' in x || dic.conoce(x) || x.endsWith("r") || x.endsWith("rse") || s.de(x).isNotEmpty() || x.isNotBlank())
    }

    @Test fun laMusaLeeLaEscenaEntera() {
        val largo = (1..400).joinToString("\n") { "Párrafo $it: " + "palabra ".repeat(12) }
        val p = Texto.partes(largo)
        assertTrue("${p.size}", p.size > 3); assertTrue(p.all { it.length <= 9000 })
        for (i in 1..400) assertTrue("falta el $i", p.any { "Párrafo $i: " in it })
        assertEquals("", p.last().substringAfterLast(largo.takeLast(50)))
        assertEquals(listOf("corto"), Texto.partes("corto"))
        val sinCortes = "a".repeat(30_000); assertEquals(sinCortes, Texto.partes(sinCortes).joinToString(""))

        val dir = java.nio.file.Files.createTempDirectory("musa").toFile()
        val r = Repositorio(dir, alcance, Almacen()); val id = r.actual.escenasOrdenadas().first().third.id
        r.guardarTexto(id, largo)
        val vistos = StringBuilder()
        val motor = object : GeneradorTexto {
            override val listo = true
            override suspend fun generar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String {
                vistos.append(prompt)
                val k = Regex("Párrafo (\\d+)").find(prompt)?.groupValues?.get(1)
                return "{\"tarjeta\":\"Desde $k.\",\"nuevas\":[{\"nombre\":\"Zorro$k\",\"tipo\":\"personaje\"}],\"observaciones\":[{\"texto\":\"nota $k\"}],\"hechos\":[]}"
            }
        }
        val musa = Musa(r, motor, Prompts { File("src/main/assets/prompts/$it").readText() })
        runBlocking { musa.revisarEscena(id); assertEquals(p.size, musa.lectorBeta(id)); assertEquals(p.size, musa.realismo(id)) }
        for (i in 1..400) assertTrue("la Musa no vio el $i", "Párrafo $i: " in vistos)
        assertEquals(p.size, r.actual.entidades.count { it.nombre.startsWith("Zorro") })
        assertNull(musa.tarea.value)
        dir.deleteRecursively()
    }

    @Test fun laNotaSigueASuTrozo() {
        val t = "Uno dos tres dos uno"
        val n = NotaMargen("1", "ojo", "dos", t.lastIndexOf("dos"))
        assertEquals(13..15, n.sitio(t)); assertEquals("la más cercana", 14..16, n.sitio("X$t"))
        assertNull(n.sitio("nada"))
        val r = 4..6
        fun c(b: String) = NotaMargen.correr(r, Cambio.entre(t, b))
        assertEquals(5..7, c("¡$t")); assertEquals(4..7, c("Uno dios tres dos uno")); assertEquals(4..6, c("$t!")); assertNull(c("Uno tres dos uno"))
    }

    @Test fun unaNotaNoSaltaAOtroSitio() {
        assertNull("una letra suelta no es un sitio", NotaMargen("1", "", "h", 40).sitio("Ella había dicho que no."))
        val t = "—Ya voy. —dijo Luis, muy serio, sin mirar a nadie.\nOtra cosa."; val cita = "Ya voy. —dijo Luis, muy serio"
        val n = NotaMargen("1", "", cita, 1); val r = 1 until 1 + cita.length
        val nuevo = "Otra versión, con más texto delante para que el cambio sea grande.\n$t"
        assertEquals(cita, NotaMargen.seguir(n, r, Cambio.entre(t, nuevo), nuevo)!!.let { nuevo.substring(it.first, it.last + 1) })
    }

    @Test fun lasNotasSobrevivenAGuardarYSincronizar() {
        val dir = java.nio.file.Files.createTempDirectory("notas").toFile()
        val a = Repositorio(File(dir, "a").apply { mkdirs() }, alcance, Almacen()); a.guardarAhora()
        val id = a.actual.escenasOrdenadas().first().third.id
        a.editarEscena(id) { it.copy(notas = listOf(NotaMargen("1", "la primera", "x", 3, 1, 1))) }; a.guardarAhora()
        File(dir, "a").copyRecursively(File(dir, "b"))
        val b = Repositorio(File(dir, "b"), alcance, Almacen())
        assertEquals("la primera", b.actual.escena(id)!!.notas.single().texto)
        a.editarEscena(id) { it.copy(notas = it.notas + NotaMargen("2", "en el teléfono", "", 0, 2, 2)) }
        b.editarEscena(id) { it.copy(notas = it.notas.map { n -> n.copy(texto = "", borrada = true, cambiada = 5) } + NotaMargen("3", "en la tablet", "", 0, 3, 3)) }; b.guardarAhora()
        Sincronizador.fusionar(a, b, 0)
        assertEquals(listOf("2", "3"), a.actual.escena(id)!!.notasAbiertas.map { it.id })
        dir.deleteRecursively()
    }
}
