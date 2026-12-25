package com.saerling.codice

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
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
    private fun espera(n: Int = 10) = repeat(n) { rule.mainClock.advanceTimeBy(100); Thread.sleep(20) }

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
    }

    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w412dp-h915dp-xhdpi")
    fun telefono() = recorrido()

    @Test @Config(sdk = [34], application = AppPrueba::class, qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tablet() = recorrido()
}
