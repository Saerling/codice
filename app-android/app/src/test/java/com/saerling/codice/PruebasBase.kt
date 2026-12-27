package com.saerling.codice

import com.saerling.codice.estilo.AnalizadorEstilo
import com.saerling.codice.estilo.TipoMarca
import com.saerling.codice.ia.Calculadora
import com.saerling.codice.ia.Fragmento
import com.saerling.codice.ia.Herramientas
import com.saerling.codice.ia.ProtocoloHerramientas
import com.saerling.codice.ia.Realismo
import com.saerling.codice.ia.RecuperadorPalabras
import com.saerling.codice.util.Json
import com.saerling.codice.util.Texto
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PruebasJson {
    @Test fun idaYVuelta() {
        val m = mapOf("a" to "tilde «á» \"comillas\"\n", "n" to 3L, "d" to 2.5, "l" to listOf(true, null, mapOf("x" to 1L)))
        val s = Json.stringify(m)
        assertEquals(m, Json.parse(s))
        assertEquals(m, Json.parse(Json.stringify(m, bonito = true)))
    }

    @Test fun extraeObjetoDeTextoSucio() {
        val salida = "Claro, aquí va:\n```json\n{\"avisos\": [{\"mensaje\": \"llaves } en texto\"}]}\n```\nEspero que sirva."
        val m = Json.objeto(salida)
        assertNotNull(m)
        assertEquals("llaves } en texto", m!!.objetos("avisos").first().texto("mensaje"))
    }

    @Test fun seLeeLoQueUnModeloEscribeMal() {
        fun m(t: String) = Json.deModelo(t)
        assertEquals("hola", m("""```json {"respuesta":"hola","citas":[E4.1 ¶2, [E1.1], "E2.1",],}```""")!!["respuesta"])
        assertEquals(listOf("E4.1 ¶2", listOf("E1.1"), "E2.1"), m("""{"respuesta":"hola","citas":[E4.1 ¶2, [E1.1], "E2.1",],}""")!!["citas"])
        assertEquals("Dijo \"no\" y se fue.", m("""{"respuesta":"Dijo "no" y se fue.","citas":[]}""")!!["respuesta"])
        // Se cortó a la mitad: vale lo que alcanzó a decir.
        val f = m("""{"fichas":[{"nombre":"Lázaro","campos":[{"campo":"edad","valor":50}]},{"nombre":"Reme""")!!["fichas"] as List<*>
        assertEquals(2, f.size); assertEquals("Lázaro", (f[0] as Map<*, *>)["nombre"])
        // La lista que nadie cerró antes de la clave siguiente.
        m("""{"respuesta":"r","citas":["E1.1","E2.1","solo_en_fichas":[]
]
}""")!!.let { assertEquals("r", it["respuesta"]); assertEquals(listOf("E1.1", "E2.1"), it["citas"]); assertEquals(emptyList<Any>(), it["solo_en_fichas"]) }
        // Cierres que faltan o que se cruzan.
        assertEquals(2, (m("""{"fichas":[{"nombre":"a","reglas":["x"},{"nombre":"b"}]}""")!!["fichas"] as List<*>).size)
        assertEquals("30 años antes", ((m("""{"eventos":[{"titulo":"t","momento":30 años antes}]}""")!!["eventos"] as List<*>)[0] as Map<*, *>)["momento"])
        assertNull(m("nada de nada")); assertNull(m("{}")); assertNull(m("{ roto"))
        // Lo que está bien se lee igual que siempre, y los archivos siguen siendo estrictos.
        assertEquals(Json.objeto("""{"a":[1,2.5,true,null,"x"]}"""), m("""{"a":[1,2.5,true,null,"x"]}"""))
        assertNull(Json.objeto("""{"a":[E1]}"""))
    }

    @Test fun objetoInvalidoDevuelveNulo() {
        assertNull(Json.objeto("no hay json aquí { roto"))
    }
}

class PruebasTexto {
    @Test fun normaliza() {
        assertEquals("animo niño", Texto.normalizar("Ánimo NIÑO"))
        assertEquals(5, Texto.contarPalabras("—No lo empujes —dijo Ilse—."))
    }
}

class PruebasEstilo {
    private val a = AnalizadorEstilo()

    @Test fun detectaMuletillasYAdverbios() {
        val t = "Entonces la runa se encendió. De repente sintió el tirón. Lentamente, la luz se volvió densa."
        val r = a.analizar(t)
        val mul = r.marcas.filter { it.tipo == TipoMarca.MULETILLA }.map { t.substring(it.inicio, it.fin) }
        assertEquals(listOf("Entonces", "De repente"), mul)
        val adv = r.marcas.filter { it.tipo == TipoMarca.ADVERBIO_MENTE }.map { it.detalle }
        assertEquals(listOf("Lentamente"), adv)
        assertEquals(3, r.resumen.frases)
    }

    @Test fun noConfundeVerbosConAdverbios() {
        val r = a.analizar("Ojalá lo lamente y lo comente. Que lo complemente con su mente demente.")
        assertTrue(r.marcas.none { it.tipo == TipoMarca.ADVERBIO_MENTE })
    }

    @Test fun repeticionesCercanas() {
        val t = "La espada brillaba sobre la mesa. Él tomó la espada sin pensar."
        val r = a.analizar(t)
        assertEquals(2, r.marcas.count { it.tipo == TipoMarca.REPETICION })
        assertEquals(1, r.resumen.repeticiones)
    }

    @Test fun dialogoYFrasesLargas() {
        val larga = (1..40).joinToString(" ") { "palabra$it" } + "."
        val t = "—Hola —dijo ella.\nNarración normal.\n$larga"
        val r = a.analizar(t)
        assertEquals(33, r.resumen.porcentajeDialogo)
        assertEquals(1, r.resumen.frasesLargas)
    }
}

class PruebasHerramientas {
    @Test fun calcula() {
        assertEquals(150.0, Calculadora.evaluar("300 / 2"), 1e-9)
        assertEquals(14.0, Calculadora.evaluar("2 + 3 * 4"), 1e-9)
        assertEquals(20.0, Calculadora.evaluar("(2 + 3) * 4"), 1e-9)
        assertEquals(1024.0, Calculadora.evaluar("2^10"), 1e-9)
        assertEquals(5.0, Calculadora.evaluar("sqrt(25)"), 1e-9)
        assertEquals(-3.0, Calculadora.evaluar("-(1+2)"), 1e-9)
        assertEquals("33.3333", Calculadora.formatear(100.0 / 3))
        assertEquals("12", Calculadora.formatear(12.0))
    }

    @Test fun viajes() {
        assertTrue(Realismo.evaluar(300.0, 2.0, "caballo").startsWith("INVEROSÍMIL"))
        assertTrue(Realismo.evaluar(300.0, 7.0, "a caballo").startsWith("VEROSÍMIL"))
        assertTrue(Realismo.evaluar(300.0, 2.0, "caballos de posta").startsWith("VEROSÍMIL"))
        assertTrue(Realismo.evaluar(10.0, 1.0, "dragón").startsWith("Medio desconocido"))
    }

    @Test fun protocolo() {
        val ll = ProtocoloHerramientas.detectar("{\"herramienta\":\"viaje\",\"km\":300,\"dias\":2,\"medio\":\"caballo\"}")
        assertNotNull(ll)
        val r = Herramientas().ejecutar(ll!!, internet = false)
        assertTrue(r.texto.contains("km/día"))
        assertNull(ProtocoloHerramientas.detectar("{\"respuesta\":\"hola\"}"))
        val sinRed = Herramientas().ejecutar(ProtocoloHerramientas.detectar("{\"herramienta\":\"wikipedia\",\"consulta\":\"x\"}")!!, internet = false)
        assertTrue(sinRed.texto.startsWith("Internet desactivado"))
    }

    @Test fun recupera() {
        val r = RecuperadorPalabras()
        r.indexar(
            listOf(
                Fragmento("E1", "Kaelen despierta en una aldea junto al bosque."),
                Fragmento("E2", "Los aldeanos hablan del Miasma, la niebla que apaga el maná."),
                Fragmento("E3", "Ilse le enseña a trazar círculos con tiza."),
            ),
        )
        assertEquals("E2", r.buscar("¿Qué es el miasma?").first().first.id)
        assertFalse(r.buscar("zzz").isNotEmpty())
    }
}
