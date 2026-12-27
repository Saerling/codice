package com.saerling.codice.escritorio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.saerling.codice.CodiceApp
import com.saerling.codice.ui.ListaDeAtajos
import com.saerling.codice.ui.Navegador
import com.saerling.codice.ui.Pc
import com.saerling.codice.ui.Ruta
import com.saerling.codice.ui.Text
import com.saerling.codice.ui.Tipo
import com.saerling.codice.ui.nord
import com.saerling.codice.ui.t

/** Lo que «atrás» debe hacer ahora mismo; el último en registrarse va primero. */
object Atras {
    val pila = mutableStateListOf<() -> Unit>()
    fun ir(): Boolean { val f = pila.lastOrNull() ?: return false; f(); return true }
}

private val NAVEGAN = setOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.K, Key.E, Key.L, Key.Comma, Key.O)

/** Atajos que valen en toda la ventana. Los del editor están en ui/Teclado.kt. */
class Atajos(private val app: CodiceApp, private val v: Ventana) {
    fun tecla(e: KeyEvent): Boolean {
        // La letra que Java manda aparte después de un atajo (Ctrl + «+» escribía un «+» en la hoja).
        if (e.type == KeyEventType.Unknown && e.isCtrlPressed && !e.isAltPressed) return true
        if (e.type != KeyEventType.KeyDown) return false
        if (Pc.saltar && e.key == Key.Escape) { Pc.cerrarSalto(); return true }
        if (v.ayuda) { if (e.key == Key.Escape || e.key == Key.F1) v.ayuda = false; return true }
        when (e.key) {
            Key.F1 -> { v.ayuda = true; return true }
            Key.F11 -> { v.alternarPantallaCompleta(); return true }
            Key.DirectionLeft -> if (e.isAltPressed) return Atras.ir()
        }
        if (!e.isCtrlPressed || e.isAltPressed) return false
        val nav = Navegador.principal?.takeIf { app.preferencias.actual.bienvenidaVista }
        when (e.key) {
            Key.Q -> { v.salir(); return true }
            Key.Plus, Key.Equals, Key.NumPadAdd -> { v.zoom(+0.1f); return true }
            Key.Minus, Key.NumPadSubtract -> { if (e.isShiftPressed) return false; v.zoom(-0.1f); return true }
            Key.Zero, Key.NumPad0 -> { v.zoom(null); return true }
        }
        if (nav == null) return false
        // Con un menú o una ventanita encima no se cambia de pantalla por debajo: se perdería lo que tiene escrito.
        if (Pc.capas > 0) return e.key in NAVEGAN
        when (e.key) {
            Key.One -> { nav.portada = false; nav.raiz(Ruta.Escritorio) }
            Key.Two -> nav.raiz(Ruta.Manuscrito)
            Key.Three -> nav.raiz(Ruta.Mundo)
            Key.Four -> { nav.raiz(Ruta.Mundo); nav.ir(Ruta.Relaciones()) }
            Key.Five -> if (app.repo.actual.ajustes.iaApagada) return false else nav.raiz(Ruta.Musa)
            Key.Six -> { nav.raiz(Ruta.Manuscrito); nav.ir(Ruta.Lectura(app.repo.actual.historia?.id.orEmpty())) }
            Key.K -> Pc.saltar = true
            Key.E -> if (e.isShiftPressed) nav.ir(Ruta.Exportar(app.repo.actual.historia?.id.orEmpty())) else seguir(nav)
            Key.L -> nav.ir(Ruta.Lectura(app.repo.actual.historia?.id.orEmpty()))
            Key.Comma -> if (nav.actual != Ruta.Ajustes) nav.ir(Ruta.Ajustes)
            Key.O -> v.elegirYAbrir()
            // El editor guarda su texto; esto lleva también el proyecto al disco.
            Key.S -> { app.repo.guardarAhora(); return nav.actual !is Ruta.Editor }
            else -> return false
        }
        return true
    }

    private fun seguir(nav: Navegador) {
        val r = app.repo.actual
        val id = r.ultimaEscenaId.takeIf { r.escena(it) != null } ?: r.escenasDe(r.historia?.id.orEmpty()).firstOrNull()?.third?.id ?: return
        if ((nav.actual as? Ruta.Editor)?.escenaId != id) nav.ir(Ruta.Editor(id))
    }

    /** `codice --ir=…`: las acciones del ícono de la app (clic derecho) y quien quiera su propio atajo en Fedora. */
    fun irA(donde: String) {
        val nav = Navegador.principal?.takeIf { app.preferencias.actual.bienvenidaVista } ?: return
        val hid = app.repo.actual.historia?.id.orEmpty()
        when (donde) {
            "inicio" -> { nav.portada = false; nav.raiz(Ruta.Escritorio) }
            "escribir" -> seguir(nav)
            "manuscrito" -> nav.raiz(Ruta.Manuscrito)
            "mundo" -> nav.raiz(Ruta.Mundo)
            "relaciones" -> nav.ir(Ruta.Relaciones())
            "arbol" -> nav.ir(Ruta.Relaciones(1))
            "cronologia" -> nav.ir(Ruta.LineaTiempo)
            "musa" -> if (!app.repo.actual.ajustes.iaApagada) nav.raiz(Ruta.Musa)
            "leer" -> nav.ir(Ruta.Lectura(hid))
            "exportar" -> nav.ir(Ruta.Exportar(hid))
            "progreso" -> nav.ir(Ruta.Progreso)
            "ajustes" -> nav.ir(Ruta.Ajustes)
            "apariencia" -> nav.ir(Ruta.Apariencia)
            "proyectos" -> nav.ir(Ruta.Biblioteca)
            else -> if (donde.startsWith("ficha:") && app.repo.actual.entidades.any { it.id == donde.substringAfter(':') }) nav.ir(Ruta.Ficha(donde.substringAfter(':')))
        }
    }
}

@Composable
fun AyudaAtajos(alCerrar: () -> Unit) {
    val p = nord
    // Con ancho de sobra va en dos columnas: cabe entera, sin tener que bajar.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null, onClick = alCerrar), contentAlignment = Alignment.Center) {
        val dos = maxWidth >= 860.dp
        Column(
            Modifier.padding(24.dp).widthIn(max = if (dos) 940.dp else 560.dp).clip(RoundedCornerShape(28.dp)).background(p.solido).border(1.dp, p.linea, RoundedCornerShape(28.dp))
                .verticalScroll(rememberScrollState()).padding(24.dp),
            
        ) {
            Text(t("Atajos de teclado"), style = Tipo.titulo, color = p.texto, modifier = Modifier.padding(bottom = 6.dp))
            ListaDeAtajos(dos)
            Text(t("También puedes soltar archivos sobre la ventana y volver con el botón lateral del ratón."), style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
