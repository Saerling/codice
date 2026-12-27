package com.saerling.codice

import com.saerling.codice.datos.CampoFicha
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.Relacion
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Seccion
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.datos.TipoEntidad
import com.saerling.codice.ia.GeneradorTexto
import com.saerling.codice.ia.Musa
import com.saerling.codice.ia.Prompts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Simula el modelo: responde según la plantilla que reconoce en el prompt. */
private class ModeloFalso : GeneradorTexto {
    override val listo = true
    val prompts = ArrayList<String>()
    override suspend fun generar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String {
        prompts.add(prompt)
        return when {
            prompt.contains("Analiza la escena") -> """Aquí está: {"tarjeta":"Primer Círculo; el Núcleo responde solo.","resumen":"…","pov":"Kaelen","personajes":["Kaelen","Ilse"],"lugar":"El taller","eventos":[{"titulo":"Kaelen traza su primer Círculo","momento":"Año 6"}],"nuevas":[{"nombre":"Ilse","tipo":"personaje","descripcion":"maestra de runas con taller"},{"nombre":"Kaelen","tipo":"personaje","descripcion":"repetido"}]}"""
            prompt.contains("Extrae los hechos") -> """{"hechos":[{"entidad":"Kaelen","texto":"Lleva una década estudiando runas","cita":"Llevaba una década estudiando runas"},{"entidad":"Nadie","texto":"x","cita":""}]}"""
            prompt.contains("<canon>") -> """{"lineas":[{"n":1,"dice":"","choca":"no"},{"n":2,"dice":"Llevaba una década estudiando runas","choca":"quiza","mensaje":"En E1.1 Kaelen tiene 6 años y aquí lleva una década con las runas.","pregunta":"¿Hablas de su vida anterior?"}],"huecos":[]}"""
            prompt.contains("<resultado>") -> """{"respuesta":"300 km en 2 días a caballo es inverosímil; serían unos 5 a 9 días.","citas":[],"solo_en_fichas":[]}"""
            prompt.contains("<pregunta>") -> """{"herramienta":"viaje","km":300,"dias":2,"medio":"caballo"}"""
            else -> "{}"
        }
    }
}

class PruebasMusa {
    private lateinit var dir: File
    private lateinit var alcance: CoroutineScope

    @Before fun preparar() {
        dir = Files.createTempDirectory("codice").toFile()
        alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After fun limpiar() {
        alcance.cancel()
        dir.deleteRecursively()
    }

    private fun prompts() = Prompts { nombre -> File("src/main/assets/prompts/$nombre").readText() }

    @Test fun proyectoDeEjemploSeCreaYSeRelee() {
        val r = Repositorio(dir, alcance)
        assertEquals("Kaelen", r.actual.titulo)
        assertTrue(r.texto("e32").contains("Círculo"))
        r.guardarTexto("e33", "Kaelen guardó silencio durante la cena.")
        r.guardarAhora()
        val otra = Repositorio(dir, alcance)
        assertEquals(6, otra.actual.escena("e33")!!.palabras)
        assertTrue(otra.actual.palabrasHoy() >= 6)
        assertEquals(1, otra.actual.racha())
    }

    @Test fun revisionCompletaCreaSinopsisEntidadesHechosYAvisos() = runBlocking {
        val r = Repositorio(dir, alcance)
        val modelo = ModeloFalso()
        val musa = Musa(r, modelo, prompts())
        val res = musa.revisarEscena("e32")
        val p = r.actual
        assertEquals("Primer Círculo; el Núcleo responde solo.", p.escena("e32")!!.sinopsis)
        assertEquals(1, res.nuevas) // Ilse sí, Kaelen ya existía
        assertTrue(p.entidades.any { it.nombre == "Ilse" && it.propuesta })
        assertEquals(1, res.hechos)
        assertTrue(p.hechos.any { it.texto == "Lleva una década estudiando runas" && it.estado == EstadoHecho.PROPUESTO })
        val aviso = p.avisos.single { it.tipo == TipoAviso.DUDA }
        assertTrue(p.eventos.any { it.titulo == "Kaelen traza su primer Círculo" && it.deMusa })
        // El prompt de continuidad llevó el canon de otra escena y las reglas de magia.
        val cont = modelo.prompts.first { it.contains("<canon>") }
        assertTrue(cont.contains("Recuerda su vida anterior"))
        assertTrue(cont.contains("Círculos: Hechizos clásicos"))
        // "Sí, de su otra vida" -> el hecho pasa a intencional y el aviso se cierra.
        r.avisoIntencional(aviso.id)
        assertTrue(r.actual.hechos.any { it.texto == "Lleva una década estudiando runas" && it.estado == EstadoHecho.INTENCIONAL })
        assertTrue(r.actual.avisosAbiertos.none { it.id == aviso.id })
    }

    @Test fun chatUsaHerramientaDeViaje() = runBlocking {
        val r = Repositorio(dir, alcance)
        val musa = Musa(r, ModeloFalso(), prompts())
        musa.preguntar("¿Puede Kaelen ir 300 km a caballo en dos días?")
        val resp = musa.chat.value.last()
        assertTrue(resp.texto.contains("inverosímil"))
        assertEquals(1, resp.herramientas.size)
    }

    /** Lo que la Musa llega a ver: sin esto, ningún modelo puede contestar bien. */
    @Test fun laMusaVeLaFichaEnteraYLosCapitulosQueLePiden() = runBlocking {
        val r = Repositorio(dir, alcance)
        r.actualizar { p -> p.copy(
            entidades = p.entidades.map { if (it.id == "kaelen") it.copy(rol = "Protagonista", estatura = 118.0, secciones = listOf(Seccion("Datos", listOf(CampoFicha("Ojos", "Grises"))))) else it } +
                Entidad("ilse", "Ilse", TipoEntidad.PERSONAJE, "Maestra de runas."),
            relaciones = listOf(Relacion("r1", "ilse", "kaelen", "Maestro de")),
        ) }
        val modelo = ModeloFalso()
        val musa = Musa(r, modelo, prompts())
        suspend fun ve(q: String): String { modelo.prompts.clear(); musa.preguntar(q); return modelo.prompts.first() }
        ve("¿De qué color tiene los ojos Kaelen?").let {
            assertTrue(it, "Ojos: Grises" in it && "Estatura: 118 cm" in it && "Rol: Protagonista" in it && "Discípulo de → Ilse" in it)
        }
        // El capítulo entero, no solo los párrafos que comparten palabras con la pregunta.
        for (q in listOf("¿Qué pasa en el capítulo 2?", "resume el cap. 2", "¿Qué tal el segundo capítulo?", "¿Qué pasa en el capítulo «Lo que dicen en la aldea»?")) ve(q).let {
            assertTrue(q, "[E2.1]" in it && "juntaban piedras" in it); assertTrue(q, "olía a hierro" !in it)
        }
        ve("¿Qué pasa en los capítulos 1 y 2?").let { assertTrue("contando las vigas" in it && "juntaban piedras" in it) }
        ve("¿Cómo va este capítulo?").let { assertTrue("[E3.2]" in it && "hilo de luz azul" in it) }
        // La historia en general: todo, si cabe; si no, el recorrido y el final.
        ve("Resume la historia hasta ahora").let { assertTrue("contando las vigas" in it && "hilo de luz azul" in it) }
        val relleno = (1..300).joinToString("\n") { "Relleno $it " + "palabra ".repeat(10) }
        r.guardarTexto("e21", relleno)
        ve("Resume la historia hasta ahora").let { assertTrue("${it.length}", it.length < 14_000); assertTrue("hilo de luz azul" in it && "[E1.1]" in it) }
        ve("¿Qué pasa en el capítulo 2?").let { assertTrue("${it.length}", it.length < 14_000); assertTrue("Relleno 1 " in it && "Relleno 300 " in it) }
        // Una pregunta corta sigue el hilo de la anterior.
        musa.limpiarChat(); musa.preguntar("¿Quién es Ilse?")
        ve("¿Y qué enseña?").let { assertTrue("[F:Ilse]" in it) }
        // La revisión compara con la ficha y con el texto mismo.
        modelo.prompts.clear(); musa.revisarEscena("e32")
        modelo.prompts.first { "<canon>" in it }.let { assertTrue("Kaelen: Ojos: Grises" in it && "Rol: Protagonista" !in it && "hilo de luz azul" in it) }
    }

    @Test fun corregirNoMezclaElLibroYLasFichasSalenDeLosApuntes() = runBlocking {
        val r = Repositorio(dir, alcance)
        val vistos = ArrayList<String>()
        val modelo = object : GeneradorTexto {
            override val listo = true
            override suspend fun generar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String {
                vistos.add(prompt)
                return when {
                    "<pedido>" in prompt -> """{"corregido":"Kaelen subió con Ines. Habían doce escalones y todos habían dormido, el viento soplaba.","cambios":["subio → subió: tilde"]}"""
                    "<apuntes>" in prompt -> """{"fichas":[{"nombre":"Kaelen","tipo":"personaje","descripcion":"está en la lista"},{"nombre":"Remedios","tipo":"personaje","descripcion":"boticaria"}]}"""
                    "<canon>" in prompt -> """{"lineas":[
                        {"n":1,"dice":"una frase que nadie escribió jamás en la escena","choca":"si","mensaje":"inventado"},
                        {"n":2,"dice":"Llevaba una década estudiando runas","choca":"quiza","mensaje":"La edad coincide con la ficha"},
                        {"n":99,"dice":"Llevaba una década estudiando runas","choca":"si","mensaje":"línea que no existe"},
                        {"n":2,"dice":"llevaba una decada estudiando runas","choca":"si","mensaje":"Una década no cabe en seis años"}]}"""
                    "Extrae los hechos" in prompt -> """{"hechos":[{"entidad":"Kaelen","texto":"Es zurdo","cita":""},{"entidad":"Kaelen","texto":"Lleva una década con las runas","cita":"Llevaba una década estudiando runas"}]}"""
                    else -> """{"respuesta":"Tiene 6 años [E3.2 ¶1], y lo sabe [F:Kaelen], [E1.1] y [F:Ilse]. Al final de [E3.2] habla con [F:Ilse] (ver [E1.1]).","citas":["E3.2 ¶1"]}"""
                }
            }
        }
        val musa = Musa(r, modelo, prompts())
        r.actualizar { p -> p.copy(entidades = p.entidades + Entidad("ines", "Inés", TipoEntidad.PERSONAJE)) }
        musa.preguntar("Corrige este párrafo sin cambiar mi estilo y dime qué cambiaste: «Kaelen subio con Ines. Habian doce escalones y todos habían dormido, el viento, soplaba.»")
        assertEquals("Kaelen subió con Inés. Había doce escalones y todos habían dormido, el viento soplaba.\n\nQué cambié:\n• subio → subió\n• Ines → Inés\n• Habian → Había\n• viento, → viento", musa.chat.value.last().texto)
        assertTrue("runa se encendió" !in vistos.single())
        vistos.clear(); musa.preguntar("Hola, ¿qué puedes hacer?"); assertTrue("runa se encendió" !in vistos.single())
        // Los códigos van aparte, no en medio de la frase.
        musa.chat.value.last().let { assertEquals("Tiene 6 años, y lo sabe. Al final del capítulo 3 habla con Ilse (ver el capítulo 1).", it.texto); assertEquals(listOf("E3.2 ¶1", "F:Kaelen", "E1.1", "F:Ilse", "E3.2"), it.citas) }
        val fichas = ArrayList<String>()
        musa.organizar("remedios, boticaria del puerto", "notas.txt") { m -> fichas.addAll(m.fichas.map { it.nombre }) }
        assertEquals(listOf("Remedios"), fichas)
        musa.revisarEscena("e32")
        r.actual.avisos.single().let { assertEquals("Una década no cabe en seis años", it.mensaje); assertTrue("E3.2" in it.citas); assertEquals("Lleva una década con las runas", it.hecho) }
        assertTrue(r.actual.hechos.none { it.texto == "Es zurdo" })
    }

    @Test fun moverEscenaEntreCapitulos() {
        val r = Repositorio(dir, alcance)
        r.moverEscena("e21", 1) // baja: pasa a ser la primera del capítulo 3
        assertEquals(listOf("e21", "e31", "e32", "e33"), r.actual.capitulos[2].escenas.map { it.id })
        assertTrue(r.actual.capitulos[1].escenas.isEmpty())
        r.moverEscena("e32", -1)
        assertEquals(listOf("e21", "e32", "e31", "e33"), r.actual.capitulos[2].escenas.map { it.id })
    }

    /** Un motor que guarda lo que le piden y contesta lo que le digan. */
    private class Eco(val responde: (String) -> String) : GeneradorTexto {
        override val listo = true
        val vistos = ArrayList<String>()
        override suspend fun generar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String { vistos.add(prompt); return responde(prompt) }
    }

    /** Un capítulo entero en una sola hoja, fichas larguísimas y sesenta hechos: todo cabe en la memoria del modelo, y nada se queda sin mirar. */
    @Test fun loLargoCabeYNadaSeQuedaSinRevisar() = runBlocking {
        val parrafo = "Kaelen siguió contando las vigas del techo mientras Ilse repasaba las runas del taller, una por una, sin decir nada. "
        for (memoria in listOf(4096, 8192, 16384)) {
            val r = Repositorio(Files.createTempDirectory("musa").toFile(), alcance)
            r.actualizar { p -> p.copy(
                resumen = "Resumen largo. ".repeat(300),
                ajustes = p.ajustes.copy(maxTokens = memoria),
                capitulos = p.capitulos.take(1).map { c -> c.copy(escenas = c.escenas.take(1).map { it.copy(id = "larga") }) },
                entidades = p.entidades + (1..8).map { n -> Entidad("x$n", if (n == 1) "Ilse" else "Runa$n", TipoEntidad.PERSONAJE, "Descripción. ".repeat(120), secciones = listOf(Seccion("Datos", (1..15).map { CampoFicha("Campo $it", "valor ".repeat(20)) }))) },
                hechos = (1..60).map { n -> com.saerling.codice.datos.Hecho("h$n", "kaelen", "Dato número $n", "", "", EstadoHecho.CONFIRMADO) },
            ) }
            r.guardarTexto("larga", (1..160).joinToString("\n") { "$it. $parrafo" + "Runa${it % 7 + 2} brilló." })
            val eco = Eco { if ("<pregunta>" in it) """{"respuesta":"Sí."}""" else """{"hechos":[],"lineas":[],"fichas":[],"observaciones":[]}""" }
            val musa = Musa(r, eco, prompts())
            for (q in listOf("¿De qué trata la historia?", "¿Qué te parece el final?", "¿Quién es Ilse?", "¿Qué pasa en el capítulo 1?", "¿Dónde están las runas?", "Cuéntame: " + parrafo.repeat(200))) {
                musa.preguntar(q)
                // Si no leyó entero lo que le pasaste, lo dice.
                assertEquals(q.take(40), if (q.length > 20_000 && memoria < 16384) "Sí.\n\nOjo: tu mensaje era muy largo y solo leí el comienzo. Pásame el resto aparte." else "Sí.", musa.chat.value.last().texto)
            }
            musa.revisarEscena("larga"); musa.realismo("larga"); musa.lectorBeta("larga")
            val salida = 700
            eco.vistos.forEach { assertTrue("$memoria: ${it.length} letras · ${it.take(60)}", it.length / 3.2 + 600 + salida <= memoria) }
            // Continuidad: cada hecho sale en alguna pasada, y lo que se escribe de vuelta también cabe.
            val cont = eco.vistos.filter { "<canon>" in it }
            (1..60).forEach { n -> assertTrue("$memoria: hecho $n", cont.any { "Dato número $n\n" in it || "Dato número $n<" in it || Regex("Dato número $n\\b").containsMatchIn(it) }) }
            cont.forEach { c -> val lineas = Regex("(?m)^\\d+\\. (Kaelen|Ilse|Runa|Círculos).*").findAll(c.substringBefore("<escena")).map { it.value }.toList(); assertTrue("${lineas.size}", lineas.size <= 30); assertTrue(c.length / 3.2 + 600 + lineas.sumOf { it.length + 150 } / 3.2 <= memoria) }
        }
    }

    @Test fun corregirEsSoloCuandoLePasasUnTexto() = runBlocking {
        val r = Repositorio(dir, alcance)
        val largo = "Kaelen subio al taller y conto las vigas del techo una por una sin decirle nada a nadie."
        var corregido: (String) -> String = { it }
        val eco = Eco { q -> if ("<pedido>" in q) """{"corregido":"${corregido(q.substringBefore("</pedido>").substringAfter("«").substringBeforeLast("»"))}"}""" else """{"respuesta":"Del libro."}""" }
        val musa = Musa(r, eco, prompts())
        suspend fun va(q: String): Boolean { eco.vistos.clear(); musa.limpiarChat(); musa.preguntar(q); return "<pedido>" in eco.vistos.first() }
        for (q in listOf("Corrige: «$largo»", "¿Me corriges esto? «$largo»", "«$largo» Corrígelo por favor", "Hola, ¿puedes corregir este párrafo?\n$largo", "Revisa la ortografía de esto: $largo", "Te paso un texto para corregir: $largo", "Necesito corregir esto: $largo", "Oye, corrige esto: $largo", "¿Podrías ayudarme a corregir este párrafo?\n$largo", "$largo\nCorrígelo", "Corrige las tildes y la coherencia de los tiempos: $largo", "Por favor corrige: $largo", "Corrige: Kaelen subió al taller. «No volveré a bajar nunca más por esa escalera vieja», dijo, y se fue.", "¿Me corriges «$largo» y me dices qué cambiaste?", "Corrige este capítulo: $largo", "Corrige este capítulo:\n" + (largo + "\n").repeat(8), "Corrígeme este trozo:\n\n$largo")) assertTrue(q, va(q))
        for (q in listOf(
            "¿Qué debería corregir del capítulo 2 para que se entienda mejor por qué la aldea le tiene tanto miedo a Kaelen desde el comienzo?",
            "En el capítulo 2, cuando la maestra corrige a Kaelen por contar mal las vigas delante de todos: ¿qué le dice ella exactamente?",
            "Revisa este capítulo y dime si hay contradicciones con lo que dice la ficha de Kaelen: su edad, sus ojos, su estatura y todo lo demás",
            "¿Por qué la maestra corrige a Kaelen cuando él dice «$largo»?",
            "Al final llega la maestra y corrige a Kaelen: no entiendo por qué lo hace delante de toda la aldea",
            "Corrígeme si estoy equivocado: Kaelen recuerda su otra vida desde el primer día y nadie más lo sabe",
            "Quiero corregir el tono de Ilse: suena muy moderna para una maestra de runas. ¿Qué me sugieres?",
            "¿Cómo hago para corregir esta escena?\nSiento que va muy lenta y que Kaelen no hace nada importante",
            "Revisa este párrafo, ¿tiene sentido?\n$largo",
            "Corrígeme si me equivoco: Kaelen recuerda su otra vida desde el primer día y nadie más lo sabe",
            "Quiero corregir el capítulo 2: no se entiende por qué la aldea le tiene miedo a Kaelen",
        )) assertTrue(q, !va(q))
        // Una respuesta cortada a la mitad no se da por corrección.
        corregido = { it.take(it.length / 2) }
        val parrafos = (1..260).joinToString("\n") { "$it $largo" }
        musa.preguntar("Corrige: «$parrafos»"); assertTrue(musa.chat.value.last().texto.startsWith("No pude corregirlo entero"))
        corregido = { it.take(it.length * 85 / 100) }
        musa.preguntar("Corrige: «$parrafos»"); assertTrue(musa.chat.value.last().texto.startsWith("No pude corregirlo entero"))
        val carta = Musa(r, Eco { q -> """{"corregido":"${q.substringAfter("Corrige: ").substringBefore("\n</pedido>").replace("\n", "\\n")}"}""" }, prompts())
        carta.preguntar("Corrige: $largo\n«${"Querida Ilse, te escribo desde la aldea. ".repeat(4)}»\nY firmó la carta sin temblar.")
        carta.chat.value.last().texto.let { assertTrue(it, it.startsWith(largo) && "Y firmó la carta sin temblar.\n\nNo encontré nada que corregir." in it) }
        // Varios párrafos entre comillas, con el pedido delante, detrás o a los dos lados: no se pierde ninguno.
        for (d in listOf("Volvió —dijo Ilse— con «la carta».", "Volvió y dijo “no hay nadie”.", "Volvió y dijo \"no hay nadie\" otra vez.")) {
            val varios = (1..5).joinToString("\n") { "Párrafo $it. $largo $d" }
            for (q in listOf("¿Me corriges esto? «$varios»", "Corrige «$varios» y dime qué cambió", "Corrige este texto: «$varios» y dime qué cambiaste", "«$varios» Corrígelo", "$varios\nCorrígelo", "Corrige: $varios", "Corrige:\n$varios")) {
                val fiel = Musa(r, Eco { """{"corregido":"${varios.replace("subio", "subió").replace("\"", "\\\"").replace("\n", "\\n")}"}""" }, prompts())
                fiel.preguntar(q)
                val sale = fiel.chat.value.last().texto
                assertEquals(q.take(60) + d, varios.replace("subio", "subió"), sale.substringBefore("\n\nQué cambié"))
                assertTrue(sale, "• subio → subió" in sale && "Párrafo" !in sale.substringAfter("Qué cambié"))
            }
        }
        // Un diálogo entre comillas a la mitad del capítulo no recorta lo demás.
        corregido = { it }
        val conDialogo = (1..60).joinToString("\n") { if (it == 20 || it == 50) "$it «Hola», dijo Ilse, y siguió caminando hacia la casa." else "$it $largo" }
        for (pedido in listOf("Corrige:\n", "Corrige: ")) {
            var visto = ""
            corregido = { it }
            val propio = Eco { q -> visto += q.substringAfter("<pedido>").substringBefore("</pedido>"); "{}" }
            Musa(r, propio, prompts()).preguntar(pedido + conDialogo)
            (1..60).forEach { n -> assertTrue("$pedido$n", "$n $largo" in visto || n == 20 || n == 50) }
        }
        // Un capítulo entero va por partes y vuelve completo, con sus saltos de línea.
        corregido = { it.replace("subio", "subió").replace("conto", "contó").replace("\n", "\\n") }
        eco.vistos.clear(); musa.preguntar("Corrige: «$parrafos»")
        assertTrue(eco.vistos.size > 1)
        musa.chat.value.last().texto.let { assertEquals(parrafos.replace("subio", "subió").replace("conto", "contó"), it.substringBefore("\n\nQué cambié")); assertTrue("Esto lo leí como tu pedido" in it); assertTrue("• subio → subió" in it) }
    }

    @Test fun loIntencionalNoVuelveYDesdeUnAuSeVeElCanon() = runBlocking {
        val r = Repositorio(dir, alcance)
        var mensaje = "Una década con las runas no cabe en los seis años de Kaelen"
        val eco = Eco { q -> when {
            "<canon>" in q -> """{"lineas":[{"n":1,"dice":"Llevaba una década estudiando runas","choca":"si","mensaje":"$mensaje"},{"n":2,"dice":"","choca":"si","mensaje":"regla 99999999999 rota"}],"reglas":[],"huecos":[{"dice":"Llevaba una década estudiando runas","mensaje":"Nadie explica cómo se estudian"}]}"""
            "Extrae los hechos" in q -> """{"hechos":[{"entidad":"Kaelen","texto":"Lleva una década con las runas","cita":"Llevaba una década estudiando runas"}]}"""
            else -> """{"respuesta":"Sí."}"""
        } }
        val musa = Musa(r, eco, prompts())
        musa.revisarEscena("e32")
        assertTrue(r.actual.avisos.any { it.tipo == TipoAviso.HUECO })
        val a = r.actual.avisos.first { it.mensaje == mensaje }
        assertEquals("Lleva una década con las runas", a.hecho)
        r.avisoIntencional(a.id)
        val antes = r.actual.avisos.size
        mensaje = "Kaelen tiene seis años: no pudo estudiar tanto"
        musa.revisarEscena("e32")
        assertEquals(antes, r.actual.avisos.size)
        // Un AU recién abierto: la Musa sigue viendo lo que pasó en la historia de siempre.
        val au = r.nuevaHistoria("AU de prueba", true)
        r.elegirHistoria(au)
        eco.vistos.clear(); musa.preguntar("¿Quién dejó el hilo de luz azul?")
        assertTrue("hilo de luz azul" in eco.vistos.first().substringBefore("<pregunta>"))
    }

    @Test fun avisosParecidosPeroDistintosYNovelasDeMuchosCapitulos() = runBlocking {
        val r = Repositorio(dir, alcance)
        val mensajes = listOf("Kaelen tiene 16 años en la ficha y aquí 20", "Kaelen tiene 3 hermanos en la ficha y aquí 2", "La década no coincide con la edad de Kaelen", "La edad coincide con la ficha")
        val eco = Eco { q -> if ("<canon>" in q) """{"lineas":[${mensajes.joinToString(",") { """{"n":1,"dice":"Llevaba una década estudiando runas","choca":"si","mensaje":"$it"}""" }}]}""" else """{"respuesta":"Sí.","hechos":[]}""" }
        val musa = Musa(r, eco, prompts())
        musa.revisarEscena("e32"); musa.revisarEscena("e32")
        assertEquals(mensajes.take(3), r.actual.avisos.map { it.mensaje })
        r.actualizar { p -> p.copy(
            ajustes = p.ajustes.copy(maxTokens = 4096),
            entidades = p.entidades.map { if (it.tipo == TipoEntidad.SISTEMA) it.copy(reglas = listOf("Una regla larguísima. ".repeat(1200))) else it },
            capitulos = (1..30).map { c -> com.saerling.codice.datos.Capitulo("c$c", "Capítulo $c", escenas = (1..10).map { com.saerling.codice.datos.Escena("c${c}_$it", "Escena $it", sinopsis = "Aquí pasa algo importante. ".repeat(14)) }) },
        ) }
        r.actual.capitulos.flatMap { it.escenas }.forEach { r.guardarTexto(it.id, "Kaelen camina por la aldea y cuenta las vigas del techo.\n".repeat(30)) }
        eco.vistos.clear()
        for (q in listOf("¿Qué pasa en los capítulos 1 al 21?", "Resume la historia", "¿Qué pasa en los capítulos 3 y 4?")) { musa.preguntar(q); assertEquals("Sí.", musa.chat.value.last().texto) }
        musa.revisarEscena("c1_1"); musa.realismo("c1_1")
        eco.vistos.forEach { assertTrue("${it.length}: ${it.take(60)}", it.length / 3.2 + 1300 <= 4096) }
        // Con espacio de sobra, el resumen ve todos los capítulos.
        r.actualizar { p -> p.copy(ajustes = p.ajustes.copy(maxTokens = 8192), capitulos = p.capitulos.map { it.copy(escenas = it.escenas.take(1)) }) }
        eco.vistos.clear(); musa.preguntar("Resume la historia")
        (1..30).forEach { n -> assertTrue("cap $n", "[E$n.1]" in eco.vistos.first()) }
    }
}
