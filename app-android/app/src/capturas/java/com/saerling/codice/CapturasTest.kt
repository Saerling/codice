package com.saerling.codice

import com.saerling.codice.datos.NotaMargen
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.saerling.codice.datos.Biblioteca
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.saerling.codice.ui.AppRaiz
import com.saerling.codice.ui.Principal
import com.saerling.codice.ui.TEMAS
import com.saerling.codice.ui.TemaVisual
import com.saerling.codice.ui.VelaNoche
import com.saerling.codice.ui.conLuz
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
            "plantillas" to Ruta.Plantillas, "musa" to Ruta.Musa, "modelo" to Ruta.Modelo, "progreso" to Ruta.Progreso, "reparto" to Ruta.Reparto, "ajustes" to Ruta.Ajustes,
            "apariencia" to Ruta.Apariencia, "biblioteca" to Ruta.Biblioteca, "libro" to Ruta.Lectura(h, "e32", 0), "tarjetas" to Ruta.Lectura(h, "e32", 1),
            "novelavisual" to Ruta.Lectura(h, "e32", 2), "exportar" to Ruta.Exportar(h), "papelera" to Ruta.Papelera,
            "versiones" to Ruta.Versiones("e32"), "buscar" to Ruta.Buscar("Ilse"), "respaldos" to Ruta.Respaldos,
        )
    }

    private fun espera(n: Int = 12) = repeat(n) { avisa(); rule.mainClock.advanceTimeBy(200); Thread.sleep(30) }
    /** Lo que cambió un toque llega a la pantalla (las pruebas no dejan correr solo el hilo principal). */
    private fun avisa() = rule.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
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

    @Test fun luzDia() = recorrer("1-dia", "veladia")
    @Test fun luzNoche() = recorrer("1-noche", "velanoche")

    /** Los demás temas llevan la misma luz, cada uno con sus tonos. */
    @Test fun temas() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        var tema by mutableStateOf("nord")
        rule.setContent { TemaCodice(tema) { Principal(Ruta.Mundo) } }
        TEMAS.drop(3).forEach { tv -> rule.runOnUiThread { tema = tv.clave; Snapshot.sendApplyNotifications() }; espera(5); foto("3-${tv.clave}") }
    }

    @Test fun portada() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        var tema by mutableStateOf("veladia")
        rule.setContent { TemaCodice(tema) { Principal(enPortada = true) } }
        espera(3); foto("1-dia-portada")
        espera(11); foto("1-dia-portada-ojos")
        espera(22)
        rule.runOnUiThread { tema = "velanoche"; Snapshot.sendApplyNotifications() }
        espera(2); foto("1-noche-portada")
    }

    @Test fun bienvenida() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppRaiz() }
        espera(); foto("1-dia-bienvenida")
    }

    @Test @Config(qualifiers = "w1200dp-h750dp-land-240dpi") fun tablet() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        var actual by mutableStateOf<Ruta>(Ruta.Escritorio)
        rule.setContent { TemaCodice("veladia") { key(actual) { Principal(actual, enPortada = actual == Ruta.Escritorio) } } }
        espera(4); foto("4-dia-tablet-portada")
        rule.runOnUiThread { actual = Ruta.Editor("e32"); Snapshot.sendApplyNotifications() }
        espera(5); foto("4-dia-tablet-editor")
    }

    @Test @Config(qualifiers = "w800dp-h385dp-land-xhdpi") fun acostado() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        var actual by mutableStateOf<Ruta>(Ruta.Escritorio)
        rule.setContent { TemaCodice("veladia") { key(actual) { Principal(actual, enPortada = actual == Ruta.Escritorio) } } }
        espera(3); foto("5-dia-acostado-portada")
        rule.runOnUiThread { actual = Ruta.Editor("e32"); Snapshot.sendApplyNotifications() }
        espera()
        rule.onNodeWithContentDescription("Musa").performClick()
        espera(5); foto("5-dia-acostado-musa")
    }

    /** Lo que no tiene ruta propia: el diálogo de un evento, el tablero y la escaleta. */
    @Test fun sueltas() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        var actual by mutableStateOf<Ruta>(Ruta.Manuscrito)
        rule.setContent { TemaCodice("veladia") { key(actual) { Principal(actual) } } }
        espera()
        rule.onNodeWithText("Tablero").performClick(); avisa(); espera(8); foto("1-dia-tablero")
        rule.onNodeWithText("Escaleta").performClick(); avisa(); espera(8); foto("1-dia-escaleta")
        rule.runOnUiThread { actual = Ruta.LineaTiempo; Snapshot.sendApplyNotifications() }
        espera()
        rule.onNodeWithContentDescription("Nuevo evento").performClick()
        espera(5); rule.onNode(isDialog()).captureRoboImage("build/capturas/1-dia-evento.png")
    }

    /** El panel de la Musa crece desde su botón. */
    @Test fun panelMusa() {
        Muestra.llenar(app)
        rule.mainClock.autoAdvance = false
        rule.setContent { TemaCodice("veladia") { Principal(Ruta.Editor("e32")) } }
        espera()
        rule.onNodeWithContentDescription("Musa").performClick()
        espera(5); foto("1-dia-editormusa")
    }

    /** La búsqueda dentro de la escena y una ficha encima del texto. */
    @Test fun editorPiezas() {
        Muestra.llenar(app)
        app.repo.actualizar { it.copy(avisos = emptyList()) }
        rule.mainClock.autoAdvance = false
        var actual by mutableStateOf<Ruta>(Ruta.Editor("e32", "Ilse"))
        rule.setContent { TemaCodice("veladia") { key(actual) { Principal(actual) } } }
        espera()
        rule.onNodeWithContentDescription("Siguiente").performClick(); avisa(); espera(5)
        rule.onNodeWithText("Reemplazar").performClick(); avisa(); espera(5); foto("1-dia-editorbuscar")
        rule.runOnUiThread { actual = Ruta.Editor("e32"); Snapshot.sendApplyNotifications() }
        espera()
        rule.onNodeWithContentDescription("Ver una ficha").performClick(); avisa(); espera(6); foto("1-dia-editorfichas")
        rule.onAllNodesWithText("Ilse")[0].performClick(); avisa(); espera(6); foto("1-dia-editorficha")
    }

    /** Notas al margen, rayas, sinónimos y corrector dentro de la escena. */
    @Test fun editorRevision() = revision("1-dia", "veladia")
    @Test fun editorRevisionNoche() = revision("1-noche", "velanoche")
    private fun revision(pref: String, tema: String) {
        Muestra.llenar(app)
        app.repo.actualizar { it.copy(avisos = emptyList()) }
        val t = app.repo.texto("e32").replace("—dijo Ilse—. El", "- dijo Ilse-. El") + "\nLa runa se apagó de repente y el tayer quedó a oscuras."
        app.repo.guardarTexto("e32", t)
        app.repo.editarEscena("e32") { it.copy(notas = listOf(
            NotaMargen("n1", "¿Ya dije de qué color es la luz? Revisar el capítulo 1.", "hilo de luz azul", t.indexOf("hilo de luz azul"), 1, 1),
            NotaMargen("n2", "Alargar este silencio.", "lo miró como se mira algo", t.indexOf("lo miró como se mira algo"), 2, 2),
            NotaMargen("n3", "Cambiar el nombre de la runa", "patrón", t.indexOf("patrón"), 3, 3, hecha = true),
        )) }
        rule.mainClock.autoAdvance = false
        rule.setContent { TemaCodice(tema) { Principal(Ruta.Editor("e32")) } }
        fun toca(donde: String, mas: Int = 2) {
            rule.onNode(hasSetTextAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetSelection) { it(t.indexOf(donde) + mas, t.indexOf(donde) + mas, false) }
            avisa(); espera(20)
        }
        rule.onNode(hasSetTextAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
        espera(30)
        toca("- dijo", 1); foto("$pref-editorraya")
        toca("tayer"); foto("$pref-editorcorrector")
        toca("apagó"); rule.onNodeWithText("Sinónimos").performClick(); avisa(); espera(6); foto("$pref-editorsinonimos")
        toca("hilo de luz"); rule.onAllNodesWithContentDescription("Nota al margen")[0].performClick(); avisa(); espera(8); foto("$pref-editornotas")
    }

    /** Una familia de tres generaciones, la portada, la fecha límite y el reto a la medida. */
    @Test fun detalles() {
        Muestra.llenar(app)
        val foto = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF7A3B1E.toInt()) }.let { b -> java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }
        val gente = listOf("Abel", "Nora", "Tomás", "Ada", "Lía", "Bruno").map { com.saerling.codice.datos.Entidad("z$it", it, com.saerling.codice.datos.TipoEntidad.PERSONAJE) }
        fun v(a: String, t: String, b: String) = com.saerling.codice.datos.Relacion("$a$t$b", a, b, t)
        app.repo.actualizar { pr -> pr.copy(portada = app.repo.guardarImagen(foto, "png"), entidades = pr.entidades.map { if (it.id == "kaelen") it.copy(imagen = app.repo.guardarImagen(foto, "png")) else it } + gente,
            ajustes = pr.ajustes.copy(fechaLimite = java.time.LocalDate.now().plusDays(90).toString(), descanso = listOf(7)),
            relaciones = listOf(v("ilse", "Mentor de", "kaelen"), v("kaelen", "Rivales", "tobias"), v("tobias", "Amigos", "kaelen"), v("zAbel", "Pareja", "zNora"), v("zAbel", "Padre o madre de", "zTomás"), v("zNora", "Padre o madre de", "zTomás"), v("zAbel", "Padre o madre de", "zAda"), v("zNora", "Padre o madre de", "zAda"),
                v("zTomás", "Pareja", "zLía"), v("zTomás", "Padre o madre de", "kaelen"), v("zLía", "Padre o madre de", "kaelen"), v("zTomás", "Adoptó a", "zBruno"), v("zAda", "Maestro de", "kaelen"))) }
        rule.mainClock.autoAdvance = false
        var actual by mutableStateOf<Ruta>(Ruta.Relaciones(1))
        rule.setContent { TemaCodice("veladia") { key(actual) { Principal(actual) } } }
        espera(); foto("1-dia-arbolfamilia")
        fun ir(r: Ruta, n: String) { rule.runOnUiThread { actual = r; Snapshot.sendApplyNotifications() }; espera(); foto(n) }
        ir(Ruta.Relaciones(0), "1-dia-mapafotos"); ir(Ruta.Ficha("ilse"), "1-dia-fichavinculos"); ir(Ruta.Exportar(app.repo.actual.historia?.id.orEmpty()), "1-dia-exportarportada"); ir(Ruta.Progreso, "1-dia-progresometa")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollAction())[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 1300f) }; avisa(); espera(8); foto("1-dia-progresofecha")
        rule.onNodeWithText("Reto").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); avisa(); espera(5)
        rule.onNodeWithText("Uno a tu medida").performClick(); avisa(); espera(5); rule.onNode(isDialog()).captureRoboImage("build/capturas/1-dia-reto.png")
    }

    @Test fun ilegible() {
        Muestra.llenar(app)
        app.repo.guardarAhora()
        java.io.File(app.repo.base, "proyecto.anterior.json").delete()
        java.io.File(app.repo.base, "proyecto.json").writeText("roto")
        val b = Biblioteca(app.filesDir, app.alcance, app.almacen)
        assertTrue(b.repo.ilegible)
        CodiceApp::class.java.getDeclaredField("biblioteca").apply { isAccessible = true }.set(app, b)
        rule.mainClock.autoAdvance = false
        rule.setContent { AppRaiz() }
        espera(20); foto("1-dia-ilegible")
        rule.onNodeWithText("Rescatar mis escenas").assertExists()
    }

    /** Cuánto cuesta cada letra en un capítulo largo (unas 10 000 palabras). Sale en medida-editor.tsv. */
    @Test fun medidaEditor() {
        Muestra.llenar(app)
        val r = app.repo
        val base = r.actual.escenasOrdenadas().joinToString("\n") { r.texto(it.third.id) }
        val largo = buildString { while (length < 60_000) append(base).append('\n') }
        r.guardarTexto("e32", largo)
        rule.mainClock.autoAdvance = false
        rule.setContent { TemaCodice("veladia") { Principal(Ruta.Editor("e32")) } }
        espera(15)
        val campo = rule.onNode(hasSetTextAction())
        val ms = (1..40).map {
            val t0 = System.nanoTime()
            campo.performTextInput("a")
            repeat(2) { rule.mainClock.advanceTimeByFrame() }
            (System.nanoTime() - t0) / 1e6
        }.drop(10).sorted()
        java.io.File("build/capturas").mkdirs()
        java.io.File("build/capturas/medida-editor.tsv").writeText("letras\t${largo.length}\nmediana_ms\t%.1f\npeor_ms\t%.1f\n".format(ms[ms.size / 2], ms.last()))
    }

    /** Todas las letras de todos los temas se leen (4,5 o más) sobre lo peor que pueden tener detrás. */
    @Test fun contraste() {
        val malos = ArrayList<String>()
        val tabla = StringBuilder()
        fun c(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }
        for (tv in TEMAS + TemaVisual("vela-noche", "", VelaNoche)) {
            val p = tv.paleta.conLuz()
            mapOf("texto" to p.texto, "texto2" to p.texto2, "tenue" to p.tenue, "acento" to p.acento, "rojo" to p.rojo, "naranja" to p.naranja, "amarillo" to p.amarillo, "verde" to p.verde, "morado" to p.morado, "tinta" to p.tinta).forEach { (n, x) ->
                val m = p.peores.minOf { c(x, it) }
                tabla.append("${tv.clave}\t$n\t%.2f\n".format(m))
                if (m < 4.5f) malos.add("${tv.clave} $n %.2f".format(m))
            }
            val ll = c(p.lleno, p.sobreLleno)
            tabla.append("${tv.clave}\tboton\t%.2f\n".format(ll))
            if (ll < 4.5f) malos.add("${tv.clave} boton %.2f".format(ll))
        }
        java.io.File("build/capturas").mkdirs(); java.io.File("build/capturas/contraste.tsv").writeText(tabla.toString())
        if (malos.isNotEmpty()) error(malos.joinToString("\n"))
    }
}

/** En las pruebas WorkManager no arranca solo: se le da su configuración. */
class AppPrueba : CodiceApp(), Configuration.Provider {
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()
}
