package com.saerling.codice

import com.saerling.codice.datos.EstadoHecho
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.TipoAviso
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
            prompt.contains("Compara los hechos NUEVOS") -> """{"avisos":[{"veredicto":"duda","mensaje":"En E1.1 Kaelen tiene 6 años y aquí lleva una década con las runas.","pregunta":"¿Hablas de su vida anterior?","hecho":"Lleva una década estudiando runas","citas":["E1.1","E3.2"]}]}"""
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
        val cont = modelo.prompts.first { it.contains("Compara los hechos NUEVOS") }
        assertTrue(cont.contains("Recuerda su vida anterior"))
        assertTrue(cont.contains("[R:Círculos#1]"))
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

    @Test fun moverEscenaEntreCapitulos() {
        val r = Repositorio(dir, alcance)
        r.moverEscena("e21", 1) // baja: pasa a ser la primera del capítulo 3
        assertEquals(listOf("e21", "e31", "e32", "e33"), r.actual.capitulos[2].escenas.map { it.id })
        assertTrue(r.actual.capitulos[1].escenas.isEmpty())
        r.moverEscena("e32", -1)
        assertEquals(listOf("e21", "e32", "e31", "e33"), r.actual.capitulos[2].escenas.map { it.id })
    }
}
