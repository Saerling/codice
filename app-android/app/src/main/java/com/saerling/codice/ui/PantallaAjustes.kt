package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.saerling.codice.estilo.AnalizadorEstilo
import com.saerling.codice.util.Actualizador
import com.saerling.codice.util.Idioma
import kotlinx.coroutines.launch

@Composable
fun PantallaAjustes(nav: Navegador) {
    if (enPc()) { AjustesConSecciones(nav); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val a = app()
        val prefs by a.preferencias.prefs.collectAsState()
        Encabezado(t("Ajustes"), volver = { nav.atras() }, textoVolver = t("Escritorio"))
        TarjetaProyecto(nav)
        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Apariencia e idioma"), Modifier.padding(bottom = 4.dp))
            FilaIr(Iconos.paleta, t("Tema, fuentes y texto"), "${temaDe(prefs.tema).nombre} · ${fuenteDe(prefs.fuente).nombre}") { nav.ir(Ruta.Apariencia) }
            FilaIdioma()
        }
        TarjetaEscritura()
        TarjetaIa(nav)
        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta(t("Datos y privacidad"), Modifier.padding(bottom = 4.dp))
            FilaIr(Iconos.sincronizar, t("Respaldos y sincronización"), if (prefs.carpetaSync.isNotBlank()) t("Sincronizando") else null) { nav.ir(Ruta.Respaldos) }
            FilaInterruptor(t("Cifrar mis textos"), t("AES-256, la clave no sale del teléfono"), Iconos.candado, prefs.cifrado) { a.cambiarCifrado(it) }
            FilaBienvenida()
        }
        TarjetaActualizaciones()
        Licencias()
    }
}

/** El título, el autor… se guardan solos. En el celular queda además el botón de siempre. */
@Composable
internal fun TarjetaProyecto(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val repo = remember { a.repo }
    var titulo by remember { mutableStateOf(pr.titulo) }
    var genero by remember { mutableStateOf(pr.genero) }
    var resumen by remember { mutableStateOf(pr.resumen) }
    var autor by remember { mutableStateOf(pr.autor) }
    // Solo lo que tocaste aquí: lo que llegue de otro equipo mientras tanto no se pisa.
    var tocado by remember { mutableStateOf(false) }
    fun guardar() {
        if (!tocado) return
        tocado = false
        repo.datosProyecto(titulo.trim().ifBlank { repo.actual.titulo }, genero.trim(), resumen.trim(), autor.trim())
    }
    GuardarSolo(titulo, genero, resumen, autor) { guardar() }
    Tarjeta(Modifier.fillMaxWidth()) {
        Etiqueta(t("Proyecto"), Modifier.padding(bottom = 8.dp))
        Hallable("Título") { Campo(titulo, { titulo = it; tocado = true }, t("Título"), Modifier.fillMaxWidth(), rotulo = true) }
        Spacer(Modifier.height(8.dp))
        Hallable("Autor o seudónimo") { Campo(autor, { autor = it; tocado = true }, t("Autor o seudónimo"), Modifier.fillMaxWidth(), rotulo = true) }
        Spacer(Modifier.height(8.dp))
        Hallable("Género") { Campo(genero, { genero = it; tocado = true }, t("Género"), Modifier.fillMaxWidth(), rotulo = true) }
        Spacer(Modifier.height(8.dp))
        Hallable("Resumen (la Musa lo usa como contexto)") { Campo(resumen, { resumen = it; tocado = true }, t("Resumen (la Musa lo usa como contexto)"), Modifier.fillMaxWidth(), unaLinea = false, rotulo = true) }
        Spacer(Modifier.height(10.dp))
        if (ES_PC) Text("Se guarda solo mientras escribes.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 6.dp))
        else Boton("Guardar", principal = true, pequeno = true) { tocado = true; guardar(); a.avisarYa("Guardado.") }
        Spacer(Modifier.height(4.dp))
        Hallable("Proyectos e historias") { FilaIr(Iconos.carpeta, t("Proyectos e historias"), t("Cambiar de proyecto, AU, mover historias")) { nav.ir(Ruta.Biblioteca) } }
        Hallable("Papelera") { FilaIr(Iconos.basura, t("Papelera"), "${pr.papelera.size}") { nav.ir(Ruta.Papelera) } }
    }
}

@Composable
internal fun FilaIdioma() {
    val a = app()
    val p = nord
    val ctx = LocalContext.current
    val prefs by a.preferencias.prefs.collectAsState()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(Iconos.idioma, null, tint = p.acento, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Idioma.disponibles.forEach { (c, n) ->
            Chip(n, elegido(prefs.idioma == c)) { Idioma.cargar(ctx, c); a.preferencias.cambiar { it.copy(idioma = c) } }
        }
    }
}

@Composable
internal fun TarjetaEscritura() {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val prefs by a.preferencias.prefs.collectAsState()
    val repo = remember { a.repo }
    var muletillas by remember { mutableStateOf(pr.ajustes.muletillas.joinToString(", ")) }
    var tocado by remember { mutableStateOf(false) }
    fun guardar() {
        if (!tocado) return
        tocado = false
        repo.ajustes { it.copy(muletillas = muletillas.split(',').map { m -> m.trim() }.filter { m -> m.isNotBlank() }) }
    }
    GuardarSolo(muletillas) { guardar() }
    var misPalabras by remember { mutableStateOf(false) }
    if (misPalabras) DialogoElegir(t("Mis palabras"), prefs.diccionario.sortedBy { it.lowercase() }, { it }, { misPalabras = false }, extra = {
        Text(if (ES_PC) "Haz clic en una para quitarla de tu diccionario." else "Toca una para quitarla de tu diccionario.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 6.dp))
    }) { w -> a.preferencias.cambiar { it.copy(diccionario = it.diccionario - w) } }
    Tarjeta(Modifier.fillMaxWidth()) {
        Etiqueta(t("Escritura"), Modifier.padding(bottom = 4.dp))
        Hallable("Corrector ortográfico") { FilaInterruptor(t("Corrector ortográfico"), t("Con su propio diccionario de español, sin conexión; no marca los nombres de tu mundo"), Iconos.corrector, prefs.corrector) { v -> a.preferencias.cambiar { it.copy(corrector = v) } } }
        if (prefs.diccionario.isNotEmpty()) FilaIr(Iconos.libro, t("Mis palabras"), "${prefs.diccionario.size}") { misPalabras = true }
        Hallable("Rayas de diálogo") { FilaInterruptor(t("Rayas de diálogo"), t("Marca las que están mal puestas y dice cómo van"), Iconos.dialogo, prefs.rayas) { v -> a.preferencias.cambiar { it.copy(rayas = v) } } }
        Hallable("Modo máquina de escribir") { FilaInterruptor(t("Modo máquina de escribir"), t("La línea que escribes se queda a media altura"), Iconos.pluma, prefs.maquina) { v -> a.preferencias.cambiar { it.copy(maquina = v) } } }
        Hallable("Colorear diálogos") { FilaInterruptor(t("Colorear diálogos"), t("Cada personaje con su color en el editor"), Iconos.dialogo, prefs.colorDialogos) { v -> a.preferencias.cambiar { it.copy(colorDialogos = v) } } }
        Spacer(Modifier.height(6.dp))
        Hallable("Muletillas") { Campo(muletillas, { muletillas = it; tocado = true }, t("Muletillas que marca el editor, separadas por comas"), Modifier.fillMaxWidth(), unaLinea = false, rotulo = true) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!ES_PC) Boton("Guardar lista", pequeno = true) { tocado = true; guardar(); a.avisarYa("Guardado.") }
            Boton("Restablecer", pequeno = true) { muletillas = AnalizadorEstilo.MULETILLAS_POR_DEFECTO.joinToString(", "); tocado = true; guardar() }
        }
    }
}

@Composable
internal fun TarjetaIa(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val nivel = if (pr.ajustes.iaApagada) 0 else if (pr.ajustes.modoTaller) 2 else 1
    Tarjeta(Modifier.fillMaxWidth()) {
        Hallable("Inteligencia artificial (este proyecto)") { Etiqueta(t("Inteligencia artificial (este proyecto)"), Modifier.padding(bottom = 6.dp)) }
        Segmentado(listOf(t("Sin IA"), t("Musa lectora"), t("Musa + Taller")), nivel) { n -> a.repo.ajustes { it.copy(iaApagada = n == 0, modoTaller = n == 2) } }
        Text(
            when (nivel) {
                0 -> "Nada lee tu texto. La Musa desaparece de la app; quedan las herramientas sin IA."
                1 -> "La Musa lee y comenta (continuidad, hechos, lector beta). Nunca escribe en tu manuscrito."
                else -> "Además propone ideas y nombres, siempre aparte y marcados. Tampoco escribe en tu manuscrito."
            },
            style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(top = 6.dp),
        )
        if (nivel > 0) {
            Hallable("Consultar Wikipedia") { FilaInterruptor(t("Consultar Wikipedia"), t("Datos del mundo real cuando hace falta"), Iconos.mundo, pr.ajustes.internet) { v -> a.repo.ajustes { it.copy(internet = v) } } }
            Boton("Revisar ahora las escenas pendientes", Modifier.fillMaxWidth(), icono = Iconos.chispa) { a.conMusa { "Revisadas ${a.musa.revisarPendientes(limite = 20)} escenas." } }
            Spacer(Modifier.height(6.dp))
            Hallable("Modelo y rendimiento") { Boton("Modelo y rendimiento", Modifier.fillMaxWidth(), icono = Iconos.chip) { nav.ir(Ruta.Modelo) } }
        }
    }
}

/** La sección «Acerca de Códice» del PC. */
@Composable
internal fun TarjetasAcerca() {
    Hallable("Actualizaciones") { TarjetaActualizaciones() }
    Hallable("Ver la bienvenida otra vez") { Tarjeta(Modifier.fillMaxWidth()) { FilaBienvenida() } }
    Licencias()
}

@Composable
private fun FilaBienvenida() {
    val a = app()
    FilaIr(Iconos.deshacer, t("Ver la bienvenida otra vez")) { a.preferencias.cambiar { it.copy(bienvenidaVista = false, bienvenidaRepetida = true) } }
}

@Composable
private fun Licencias() = Text(
    "Códice ${Actualizador.nombreInstalado(LocalContext.current)} · Geist, Instrument Serif, Inter, Literata y fuentes del editor (SIL OFL 1.1) · Gemma 4 (Apache 2.0) · Wikipedia (CC BY-SA) · Diccionario del corrector: RLA-ES (MPL 1.1) con las palabras más comunes de wordfreq (CC BY-SA 4.0) · Sinónimos: OpenThesaurus-es (LGPL 2.1)",
    style = Tipo.diminuto, color = nord.tenue, modifier = Modifier.padding(top = 6.dp), traducir = false,
)

/** Tema, fuente del manuscrito y de la interfaz, tamaño, interlineado, sangría y ancho. */
@Composable
fun PantallaApariencia(nav: Navegador) {
    if (enPc()) { remember { AjustesPc.seccion = SeccionAjuste.APARIENCIA }; AjustesConSecciones(nav); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Encabezado(t("Apariencia"), volver = { nav.atras() })
        Muestra(Modifier.fillMaxWidth())
        ControlesApariencia()
    }
}

/** Unas líneas con tu letra, tamaño, interlineado, sangría y espacio entre párrafos. */
@Composable
internal fun Muestra(modifier: Modifier) {
    val p = nord
    val prefs by app().preferencias.prefs.collectAsState()
    val estilo = Tipo.prosa.copy(fontFamily = fuenteDe(prefs.fuente).familia, fontSize = prefs.tamano.sp, lineHeight = (prefs.tamano * prefs.interlineado).sp, color = p.tinta, textIndent = if (prefs.sangria) TextIndent((prefs.tamano * 1.15f).sp) else TextIndent.None)
    Tarjeta(modifier) {
        if (!ES_PC) { Text("—¿Y si el mapa miente? —preguntó Kaelen, sin apartar la vista de las runas.", traducir = false, style = estilo); return@Tarjeta }
        Text("Así se verá", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(if (prefs.espacioParrafos) (prefs.tamano * 0.9f).dp else 0.dp)) {
            listOf(
                "—¿Y si el mapa miente? —preguntó, sin apartar la vista de las runas.",
                "Nadie respondió. Afuera, la lluvia golpeaba los postigos *una y otra vez*, como quien cuenta los días.",
                "—Entonces **habrá que ir a verlo** —dijo al fin.",
            ).forEach { Text(tramosAnotados(com.saerling.codice.formato.Marcado.tramos(it)), style = estilo.copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))) }
        }
    }
}

@Composable
internal fun ControlesApariencia() {
    val a = app()
    val p = nord
    val prefs by a.preferencias.prefs.collectAsState()
    fun cambiar(f: (com.saerling.codice.datos.Prefs) -> com.saerling.codice.datos.Prefs) = a.preferencias.cambiar(f)
    val texto: @Composable () -> Unit = {
        Tarjeta(Modifier.fillMaxWidth()) {
            Hallable("Tamaño") { Ajuste(t("Tamaño"), "${prefs.tamano.toInt()} pt", prefs.tamano, 12f..28f) { v -> cambiar { it.copy(tamano = v) } } }
            Hallable("Interlineado") { Ajuste(t("Interlineado"), "%.2f".format(prefs.interlineado), prefs.interlineado, 1.2f..2.4f) { v -> cambiar { it.copy(interlineado = v) } } }
            Hallable("Ancho del texto en tablet") { Ajuste(t("Ancho del texto en tablet"), "${prefs.anchoTexto} dp", prefs.anchoTexto.toFloat(), 480f..960f) { v -> cambiar { it.copy(anchoTexto = v.toInt()) } } }
            Hallable("Sangría de primera línea") { FilaInterruptor(t("Sangría de primera línea"), null, Iconos.lineas, prefs.sangria) { v -> cambiar { it.copy(sangria = v) } } }
            Hallable("Espacio entre párrafos al exportar y leer") { FilaInterruptor(t("Espacio entre párrafos al exportar y leer"), t("Como en la web y en AO3"), Iconos.lineas, prefs.espacioParrafos) { v -> cambiar { it.copy(espacioParrafos = v) } } }
        }
    }
    Hallable("Tema") { Etiqueta(t("Tema")) }
    SelectorTema(prefs.tema) { c -> cambiar { it.copy(tema = c) } }
    val interfaz: @Composable () -> Unit = {
        Hallable("Fuente de la interfaz") { Etiqueta(t("Fuente de la interfaz"), Modifier.padding(top = 6.dp)) }
        FilaDeChips(espacio = 6.dp) {
            listOf("geist", "inter", "nunito", "quicksand", "lexend", "atkinson", "sans", "jetbrains").map { fuenteDe(it) }.forEach { f ->
                Chip(f.nombre, elegido(prefs.fuenteInterfaz == f.clave)) { cambiar { it.copy(fuenteInterfaz = f.clave) } }
            }
        }
    }
    val manuscrito: @Composable () -> Unit = {
        Hallable("Fuente del manuscrito") { Etiqueta(t("Fuente del manuscrito"), Modifier.padding(top = 6.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(if (ES_PC) 2.dp else 10.dp)) {
            FUENTES.forEach { f ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (prefs.fuente == f.clave) p.tarjeta else Color.Transparent).clickable { cambiar { it.copy(fuente = f.clave) } }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.nombre, style = Tipo.prosa.copy(fontFamily = f.familia, fontSize = 17.sp, color = p.texto), modifier = Modifier.weight(1f))
                    Text(tramosAnotados(com.saerling.codice.formato.Marcado.tramos("Aa *Bb*")), style = Tipo.prosa.copy(fontFamily = f.familia, color = p.tenue))
                }
            }
        }
    }
    // En el PC, primero lo que más se toca: la lista de letras es larga.
    if (ES_PC) { texto(); interfaz(); manuscrito() } else { manuscrito(); interfaz(); texto() }
}

/** Cada tema se enseña con su propia luz y sus propias letras. */
@Composable
fun SelectorTema(actual: String, alElegir: (String) -> Unit) {
    val p = nord
    val noche = androidx.compose.foundation.isSystemInDarkTheme()
    TEMAS.chunked(3).forEach { fila ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fila.forEach { tv ->
                val suya = remember(tv, noche) { (if (tv.clave == "vela" && noche) VelaNoche else tv.paleta).conLuz() }
                val este = actual == tv.clave
                Column(Modifier.weight(1f).toque(androidx.compose.ui.semantics.Role.RadioButton) { alElegir(tv.clave) }.then(if (este) Modifier.border(2.dp, p.texto, RoundedCornerShape(20.dp)).padding(4.dp) else Modifier.padding(4.dp))) {
                    CompositionLocalProvider(LocalPaleta provides suya) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).luz(0f).padding(12.dp)) {
                            Signo(28.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(tv.nombre, style = Tipo.diminuto, color = suya.texto, minLines = 2, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Ajuste(titulo: String, valor: String, actual: Float, rango: ClosedFloatingPointRange<Float>, alCambiar: (Float) -> Unit) {
    val p = nord
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
        Text(valor, style = Tipo.pequeno, color = p.tenue, traducir = false)
    }
    Slider(actual, alCambiar, valueRange = rango, colors = SliderDefaults.colors(thumbColor = p.lleno, activeTrackColor = p.lleno, inactiveTrackColor = p.borde))
}

@Composable
private fun TarjetaActualizaciones() {
    val ctx = LocalContext.current
    val p = nord
    val alcance = rememberCoroutineScope()
    var estado by remember { mutableStateOf("Versión instalada: ${Actualizador.nombreInstalado(ctx)}") }
    var nueva by remember { mutableStateOf<Actualizador.Version?>(null) }
    var progreso by remember { mutableStateOf<Float?>(null) }
    var ocupado by remember { mutableStateOf(false) }

    Tarjeta(Modifier.fillMaxWidth()) {
        Etiqueta("Actualizaciones", Modifier.padding(bottom = 6.dp))
        Text(estado, style = Tipo.pequeno, color = p.tenue)
        nueva?.notas?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it.take(600), style = Tipo.pequeno, color = p.texto2)
        }
        progreso?.let { Spacer(Modifier.height(8.dp)); Barra(it, Modifier.fillMaxWidth()) }
        Spacer(Modifier.height(10.dp))
        val v = nueva
        if (v == null) {
            Boton(if (ocupado) "Buscando…" else "Buscar actualizaciones", Modifier.fillMaxWidth(), icono = Iconos.nube) {
                if (ocupado) return@Boton
                ocupado = true
                estado = "Buscando…"
                alcance.launch {
                    estado = try {
                        val u = Actualizador.ultima()
                        when {
                            u == null -> "Todavía no hay versiones publicadas."
                            u.build > Actualizador.buildInstalado(ctx) -> { nueva = u; "Hay una versión nueva: ${u.nombre}" }
                            else -> "Ya tienes la última versión (${Actualizador.nombreInstalado(ctx)})."
                        }
                    } catch (e: Exception) {
                        "No se pudo buscar: ${e.message ?: "sin conexión"}"
                    }
                    ocupado = false
                }
            }
        } else {
            Boton(if (ocupado) "Descargando…" else "Descargar e instalar ${v.nombre}", Modifier.fillMaxWidth(), principal = true, icono = Iconos.abajo) {
                if (ocupado) return@Boton
                if (!Actualizador.puedeInstalar(ctx)) {
                    estado = "Permite a Códice instalar apps y vuelve a tocar el botón."
                    Actualizador.pedirPermiso(ctx)
                    return@Boton
                }
                ocupado = true
                progreso = 0f
                alcance.launch {
                    try {
                        val apk = Actualizador.descargar(ctx, v) { f -> progreso = f }
                        estado = "Descargada. Confirma la instalación."
                        Actualizador.instalar(ctx, apk)
                    } catch (e: Exception) {
                        estado = "Falló la descarga: ${e.message ?: "error"}"
                    }
                    progreso = null
                    ocupado = false
                }
            }
        }
    }
}
