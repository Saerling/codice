package com.saerling.codice

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.saerling.codice.ui.EditorAbierto
import com.saerling.codice.ui.Navegador
import com.saerling.codice.ui.Principal
import com.saerling.codice.ui.Ruta
import com.saerling.codice.ui.TemaCodice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pasar de una escena a otra con el editor abierto nunca mezcla ni borra textos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorSeguroTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = rule.activity.application as CodiceApp
    private fun espera(n: Int = 10) = repeat(n) { avisa(); rule.mainClock.advanceTimeBy(100); Thread.sleep(20) }
    /** Lo que cambió un toque llega a la pantalla (las pruebas no dejan correr solo el hilo principal). */
    private fun avisa() = rule.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }

    private fun recorrido() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        val r = app.repo
        val ids = r.actual.escenasOrdenadas().map { it.third.id }.filter { r.texto(it).length > 40 }.take(3)
        assertEquals(3, ids.size)
        val antes = ids.associateWith { r.texto(it) }
        rule.setContent { TemaCodice("veladia") { Principal(Ruta.Editor(ids[0])) } }
        espera()
        fun ir(id: String) { rule.runOnUiThread { Navegador.principal!!.reemplazar(Ruta.Editor(id)) }; espera() }
        // De ida y vuelta sin escribir: nada cambia.
        for (id in listOf(ids[1], ids[2], ids[0], ids[1], ids[0])) ir(id)
        ids.forEach { assertEquals(it, antes[it], r.texto(it)) }
        // Teclear y saltar enseguida a otra: lo último queda en la suya, y la otra intacta.
        rule.onNode(hasSetTextAction() and hasText(antes.getValue(ids[0]).take(20), substring = true)).performTextInput("ZZZ")
        rule.mainClock.advanceTimeByFrame()
        ir(ids[1])
        assertTrue(r.texto(ids[0]).contains("ZZZ"))
        assertEquals(antes[ids[0]], r.texto(ids[0]).replace("ZZZ", ""))
        assertEquals(antes[ids[1]], r.texto(ids[1]))
        // Lo recién tecleado llega al disco al salir de la app.
        rule.onNode(hasSetTextAction() and hasText(antes.getValue(ids[1]).take(20), substring = true)).performTextInput("YYY")
        rule.mainClock.advanceTimeByFrame()
        rule.runOnUiThread { EditorAbierto.guardar!!.invoke() }
        assertTrue(r.texto(ids[1]).contains("YYY"))
        // Las fichas igual: lo último queda aunque salgas sin esperar, y borrar una no la revive.
        val ficha = r.actual.entidades.first { it.descripcion.length > 20 }
        rule.runOnUiThread { Navegador.principal!!.reemplazar(Ruta.Ficha(ficha.id)) }; espera()
        rule.onNode(hasSetTextAction() and hasText(ficha.descripcion.take(15), substring = true)).performTextInput("WWW")
        rule.mainClock.advanceTimeByFrame()
        rule.runOnUiThread { Navegador.principal!!.reemplazar(Ruta.Mundo) }; espera()
        assertTrue(r.actual.entidad(ficha.id)!!.descripcion.contains("WWW"))
        rule.runOnUiThread { Navegador.principal!!.reemplazar(Ruta.Ficha(ficha.id)) }; espera()
        rule.runOnUiThread { r.eliminarEntidad(ficha.id) }; espera()
        assertEquals(null, r.actual.entidad(ficha.id))
    }

    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w412dp-h915dp-xhdpi")
    fun telefono() = recorrido()

    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tablet() = recorrido()

    /** Girar el teléfono en mitad de una escena: misma escena, mismo cursor, mismo punto a la vista, y deshacer sigue ahí. */
    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w412dp-h600dp-xhdpi")
    fun girarNoSacaDeLaEscena() {
        Muestra.llenar(app)
        val r = app.repo
        val largo = (1..120).joinToString("\n") { "Párrafo número $it de una escena larga para probar." }
        r.guardarTexto("e32", largo)
        app.posiciones.poner("${r.base.name}/e32", com.saerling.codice.datos.Posiciones.Lugar(largo.indexOf("número 80 "), arriba = largo.indexOf("Párrafo número 78 ")))
        val estado = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        rule.mainClock.autoAdvance = false
        estado.setContent { com.saerling.codice.ui.AppRaiz() }
        espera()
        rule.runOnUiThread { Navegador.principal!!.raiz(Ruta.Manuscrito); Navegador.principal!!.ir(Ruta.Editor("e32")) }
        espera(20)
        val campo = { rule.onNode(hasSetTextAction() and hasText("Párrafo número 79", substring = true)) }
        campo().performTextInput("AQUÍ")
        espera(4)
        assertEquals(largo.replace("número 80 ", "AQUÍnúmero 80 "), textoDe(campo()))
        val clave = "${r.base.name}/e32"
        rule.runOnUiThread { EditorAbierto.guardar!!.invoke() }
        assertEquals("se anota el cursor", largo.indexOf("número 80 ") + 4, app.posiciones.de(clave)!!.ini)
        estado.emulateSavedInstanceStateRestore()
        espera(20)
        assertEquals(Ruta.Editor("e32"), Navegador.principal!!.actual)
        assertEquals(2, Navegador.principal!!.pila.size)
        val lugar = app.posiciones.de(clave)!!
        assertEquals(largo.indexOf("número 80 ") + 4, lugar.ini)
        assertTrue("a la vista: ${lugar.arriba}", lugar.arriba in largo.indexOf("número 60 ")..largo.indexOf("número 81 "))
        // Sigue escribiendo donde iba.
        campo().performTextInput("!")
        espera(4)
        assertTrue("AQUÍ!número 80 " in textoDe(campo()))
        rule.onNodeWithContentDescription("Deshacer").performClick(); avisa(); espera(4)
        rule.onNodeWithContentDescription("Deshacer").performClick(); avisa(); espera(4)
        assertEquals(largo, textoDe(campo()))
        rule.onNodeWithContentDescription("Rehacer").performClick(); avisa(); espera(4)
        assertTrue("AQUÍ" in textoDe(campo()))
    }

    /** Reemplazar todo dentro de la escena, y deshacerlo con un toque. */
    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w412dp-h915dp-xhdpi")
    fun reemplazarTodoYDeshacer() {
        Muestra.llenar(app)
        val r = app.repo
        val antes = r.texto("e32")
        rule.mainClock.autoAdvance = false
        rule.setContent { TemaCodice("veladia") { Principal(Ruta.Editor("e32", "Ilse")) } }
        espera()
        rule.onNodeWithText("Reemplazar").performClick(); avisa(); espera(4)
        rule.onNode(hasSetTextAction() and hasText("")).performTextInput("Berta")
        espera(4)
        rule.onNodeWithText("Todo").performClick(); avisa(); espera(14)
        assertEquals(antes.replace("Ilse", "Berta"), r.texto("e32"))
        assertTrue(r.versiones("e32").any { it.nota == "antes de cambiar" })
        rule.onNodeWithContentDescription("Deshacer").performClick(); avisa(); espera(14)
        assertEquals(antes, r.texto("e32"))
    }

    /** Una nota sigue a su trozo cuando se escribe antes, y se guarda en su sitio nuevo. */
    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w412dp-h915dp-xhdpi")
    fun laNotaSigueAlTexto() {
        Muestra.llenar(app)
        val r = app.repo
        val t = r.texto("e32"); val cita = "hilo de luz azul"
        r.editarEscena("e32") { it.copy(notas = listOf(com.saerling.codice.datos.NotaMargen("n1", "ojo", cita, t.indexOf(cita), 1, 1))) }
        rule.mainClock.autoAdvance = false
        rule.setContent { TemaCodice("veladia") { Principal(Ruta.Editor("e32")) } }
        espera()
        rule.onNode(hasSetTextAction() and hasText(cita, substring = true)).performTextInput("Antes de todo. ")
        espera(4)
        rule.runOnUiThread { EditorAbierto.guardar!!.invoke() }
        val n = r.actual.escena("e32")!!.notas.single()
        assertEquals(cita, n.cita); assertEquals(r.texto("e32").indexOf(cita), n.pos); assertEquals("ojo", n.texto)
    }

    private fun textoDe(n: androidx.compose.ui.test.SemanticsNodeInteraction) = n.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
}
