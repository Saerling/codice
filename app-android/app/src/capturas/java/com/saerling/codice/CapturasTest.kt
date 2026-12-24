package com.saerling.codice

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.saerling.codice.ui.AppRaiz
import com.saerling.codice.ui.Principal
import com.saerling.codice.ui.Ruta
import com.saerling.codice.ui.TemaCodice
import androidx.work.Configuration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Una captura por pantalla y por tema, con un proyecto inventado. Las publica .github/workflows/capturas.yml. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = AppPrueba::class, qualifiers = "w412dp-h915dp-xhdpi")
class CapturasTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = rule.activity.application as CodiceApp

    private val pantallas: List<Pair<String, Ruta>> get() {
        val h = app.repo.actual.historia?.id.orEmpty()
        return listOf(
            "escritorio" to Ruta.Escritorio, "manuscrito" to Ruta.Manuscrito, "editor" to Ruta.Editor("e32"), "mundo" to Ruta.Mundo,
            "personajes" to Ruta.ListaMundo("PERSONAJE"), "ficha" to Ruta.Ficha("kaelen"), "cronologia" to Ruta.LineaTiempo,
            "relaciones" to Ruta.Relaciones(0), "arbol" to Ruta.Relaciones(1), "romance" to Ruta.Relaciones(2), "estaturas" to Ruta.Estaturas,
            "plantillas" to Ruta.Plantillas, "musa" to Ruta.Musa, "modelo" to Ruta.Modelo, "progreso" to Ruta.Progreso, "ajustes" to Ruta.Ajustes,
            "apariencia" to Ruta.Apariencia, "biblioteca" to Ruta.Biblioteca, "libro" to Ruta.Lectura(h, "e32", 0), "tarjetas" to Ruta.Lectura(h, "e32", 1),
            "novelavisual" to Ruta.Lectura(h, "e32", 2), "exportar" to Ruta.Exportar(h), "papelera" to Ruta.Papelera,
            "versiones" to Ruta.Versiones("e32"), "respaldos" to Ruta.Respaldos,
        )
    }

    private fun espera(n: Int = 12) = repeat(n) { rule.mainClock.advanceTimeBy(200); Thread.sleep(30) }
    private fun foto(nombre: String) = rule.onRoot().captureRoboImage("build/capturas/$nombre.png")

    private fun recorrer(pref: String, tema: String, cuales: (String) -> Boolean = { true }) {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        val lista = pantallas.filter { cuales(it.first) }
        var actual by mutableStateOf(lista.first().second)
        rule.setContent { TemaCodice(tema) { key(actual) { Principal(actual) } } }
        val fallos = ArrayList<String>()
        lista.forEach { (nombre, ruta) ->
            try { rule.runOnUiThread { actual = ruta; Snapshot.sendApplyNotifications() }; espera(); foto("$pref-$nombre") } catch (e: Throwable) { fallos.add("$nombre: $e") }
        }
        if (fallos.isNotEmpty()) error("Capturas que fallaron: " + fallos.joinToString("\n"))
    }

    @Test fun hoyNoche() = recorrer("0-noche", "nord")
    @Test fun hoyDia() = recorrer("0-dia", "nieve")

    @Test fun hoyBienvenida() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppRaiz() }
        espera(); foto("0-noche-bienvenida")
    }
}

/** En las pruebas WorkManager no arranca solo: se le da su configuración. */
class AppPrueba : CodiceApp(), Configuration.Provider {
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()
}
