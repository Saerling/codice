package com.saerling.codice.ui

/* Las novelas como libros (estante, Inicio, Mis novelas), la ventanita de novela nueva y lo que se abre desde «Crear».
   Solo se usa en el PC. */

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.EstadoEscena
import com.saerling.codice.datos.ResumenProyecto
import com.saerling.codice.datos.TipoEntidad
import java.io.File

/** Los colores de los libros sin foto: claro arriba, oscuro abajo. Todos dejan leer la crema encima. */
val LOMOS = listOf(
    Color(0xFFC07A24) to Color(0xFF8A4A10), Color(0xFF5F7FAC) to Color(0xFF344F74), Color(0xFF6F8B5E) to Color(0xFF405937), Color(0xFFA9505C) to Color(0xFF6B2634),
    Color(0xFF85709A) to Color(0xFF513E63), Color(0xFF4A8587) to Color(0xFF27504F), Color(0xFFB9715E) to Color(0xFF7D4434), Color(0xFF5C4838) to Color(0xFF261910),
)

fun lomoDe(id: String, color: Int): Pair<Color, Color> = LOMOS[if (color in 1..LOMOS.size) color - 1 else Math.floorMod(id.hashCode(), LOMOS.size)]

/** Un libro de verdad: tapa con su color (o su foto), lomo y el canto de las hojas. */
@Composable
fun Libro(rotulo: String, tono: Pair<Color, Color>, ancho: Dp, alto: Dp, modifier: Modifier = Modifier, foto: File? = null, estilo: TextStyle = Tipo.subtitulo, centrado: Boolean = false) {
    val forma = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = ancho * 0.11f, bottomEnd = ancho * 0.11f)
    val canto = (ancho.value * 0.045f).coerceIn(2f, 6f).dp
    // La palabra más larga manda en el tamaño: así ninguna se parte por la mitad en la tapa.
    val regla = androidx.compose.ui.text.rememberTextMeasurer()
    val densidad = androidx.compose.ui.platform.LocalDensity.current
    val letra = remember(rotulo, estilo, ancho, densidad) {
        val mayor = rotulo.split(Regex("\\s+")).maxOfOrNull { regla.measure(it, estilo, softWrap = false).size.width } ?: 0
        val cabe = with(densidad) { (ancho * 0.84f - 7.dp).toPx() }
        val k = if (centrado || mayor <= cabe) 1f else (cabe / mayor).coerceAtLeast(0.55f)
        if (k == 1f) estilo else estilo.copy(fontSize = estilo.fontSize * k, lineHeight = if (estilo.lineHeight.isSp) estilo.lineHeight * k else estilo.lineHeight)
    }
    Box(
        modifier.size(ancho, alto).drawBehind {
            val c = canto.toPx()
            val r = CornerRadius(ancho.toPx() * 0.11f)
            drawRoundRect(Color(0x26000000), Offset(c * 1.6f, c * 1.6f), size, r)
            drawRoundRect(Color(0xFFF7E9CA), Offset(c, c), size, r)
        }.clip(forma),
    ) {
        if (foto != null) ImagenArchivo(foto, Modifier.fillMaxSize(), lado = (ancho.value * 3).toInt())
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(tono.first, tono.second))))
        Box(
            Modifier.fillMaxSize().drawBehind {
                val l = size.width * 0.085f
                drawRect(Color(0x2B000000), size = Size(l, size.height))
                drawRect(Color(0x2EFFFFFF), Offset(l, 0f), Size(1.5.dp.toPx(), size.height))
            },
        )
        if (foto == null) TextoPropio(
            rotulo, style = letra, color = Color(0xFFFFF6E4), maxLines = 4,
            modifier = if (centrado) Modifier.align(Alignment.Center).padding(start = ancho * 0.07f) else Modifier.align(Alignment.BottomStart).padding(start = ancho * 0.16f, end = 6.dp, bottom = 8.dp),
        )
    }
}

@Composable
fun Libro(n: ResumenProyecto, ancho: Dp, alto: Dp, modifier: Modifier = Modifier, inicial: Boolean = false, estilo: TextStyle = Tipo.subtitulo) =
    Libro(if (inicial) n.titulo.trim().take(1).uppercase() else n.titulo, lomoDe(n.id, n.color), ancho, alto, modifier, n.portada, estilo, centrado = inicial)

/** Sube un poco al pasar el ratón. */
@Composable
fun Modifier.asoma(origen: MutableInteractionSource, cuanto: Dp = 3.dp): Modifier {
    val encima by origen.collectIsHoveredAsState()
    val sube by animateFloatAsState(if (encima) 1f else 0f, spring(0.72f, 420f), label = "asoma")
    return aroSi(origen, 6.dp).hoverable(origen).graphicsLayer { translationY = -cuanto.toPx() * sube }
}

/** Borde a rayas: aquí se puede poner algo nuevo. */
fun Modifier.punteado(color: Color, radio: Dp): Modifier = drawBehind {
    val g = 1.5.dp.toPx()
    drawRoundRect(color, Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(radio.toPx()), style = Stroke(g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
}

/** Siempre en el mismo sitio, sin importar cuál se abrió de último. */
fun List<ResumenProyecto>.enEstante(): List<ResumenProyecto> = filter { !it.ilegible }.sortedWith(compareBy({ it.creado }, { it.id }))

private fun abrirNovela(a: CodiceApp, nav: Navegador, n: ResumenProyecto) { if (n.id == a.repo.base.name) { nav.portada = false; nav.raiz(Ruta.Escritorio) } else a.biblioteca.abrir(n.id) }

/** Manda la novela a la papelera y deja «Deshacer» a la mano. */
fun eliminarNovela(a: CodiceApp, n: ResumenProyecto) {
    val volver = a.biblioteca.eliminar(n.id)
    if (ES_PC) avisarConBoton(a, t("«{}» está en la papelera").replace("{}", n.titulo), accion = volver) else a.avisarYa("Proyecto en la papelera.")
}

/** El estante de la izquierda. */
@Composable
fun Estante(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val version by a.biblioteca.version.collectAsState()
    val novelas = remember(version, pr.titulo, pr.portada, pr.colorPortada) { a.biblioteca.lista().enEstante() }
    var editar by remember { mutableStateOf<ResumenProyecto?>(null) }
    novelas.forEach { n ->
        val abierta = n.id == a.repo.base.name
        val origen = remember { MutableInteractionSource() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Pista(n.titulo) {
                ConMenu({ listOf(Opcion("Abrir", Iconos.libro) { abrirNovela(a, nav, n) }, Opcion("Título y portada", Iconos.pluma) { editar = n }) }) {
                    Libro(
                        n, if (abierta) 50.dp else 42.dp, if (abierta) 70.dp else 58.dp, inicial = true,
                        modifier = Modifier.asoma(origen).semantics { contentDescription = n.titulo }.clickable(origen, null, onClickLabel = n.titulo) { abrirNovela(a, nav, n) },
                    )
                }
            }
            if (abierta) Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(p.texto))
        }
    }
    Pista("Nueva novela") {
        Box(Modifier.toque { Pc.crear = "novela" }.size(44.dp).punteado(p.tenue, 12.dp), contentAlignment = Alignment.Center) {
            Icon(Iconos.mas, t("Nueva novela"), tint = p.texto, modifier = Modifier.size(18.dp))
        }
    }
    editar?.let { DialogoNovela(it) { editar = null } }
}

/** Todas las novelas en Inicio, con su género y cuánto llevan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EstanteGrande(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val version by a.biblioteca.version.collectAsState()
    val novelas = remember(version, pr.titulo, pr.portada, pr.colorPortada, pr.genero, pr.palabrasTotales) { a.biblioteca.lista().enEstante() }
    var editar by remember { mutableStateOf<ResumenProyecto?>(null) }
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        novelas.forEach { n ->
            val origen = remember { MutableInteractionSource() }
            val abierta = n.id == a.repo.base.name
            ConMenu({ listOf(Opcion("Abrir", Iconos.libro) { abrirNovela(a, nav, n) }, Opcion("Título y portada", Iconos.pluma) { editar = n }, Opcion("Ver todas", Iconos.carpeta) { nav.ir(Ruta.Biblioteca) }) }) {
                Row(Modifier.clickable(origen, null, onClickLabel = n.titulo) { if (abierta) nav.raiz(Ruta.Manuscrito) else abrirNovela(a, nav, n) }, verticalAlignment = Alignment.CenterVertically) {
                    Libro(n, 92.dp, 132.dp, Modifier.asoma(origen, 5.dp), estilo = Tipo.pestana)
                    Column(Modifier.padding(start = 18.dp).widthIn(max = 170.dp)) {
                        TextoPropio(n.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 2)
                        TextoPropio(n.genero.ifBlank { t("Novela") }, style = Tipo.pequeno, color = p.texto2, maxLines = 1)
                        Text(if (abierta) "${miles(n.palabras)} ${t("de")} ${miles(pr.ajustes.metaProyecto)} ${t("palabras")}" else "${miles(n.palabras)} ${t("palabras")}", style = Tipo.pequeno, color = p.texto2, traducir = false)
                        if (abierta && pr.historias.size > 1 && pr.historia?.titulo != n.titulo) TextoPropio((if (pr.historia?.au == true) "AU · " else "") + pr.historia?.titulo.orEmpty(), style = Tipo.pequeno, color = p.acento, maxLines = 1)
                        if (n.ejemplo) Text("Proyecto de ejemplo", style = Tipo.pequeno, color = p.texto2)
                    }
                }
            }
        }
        Column(Modifier.toque { Pc.crear = "novela" }.size(124.dp, 132.dp).punteado(p.tenue, 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Iconos.mas, null, tint = p.texto, modifier = Modifier.size(20.dp))
            Text("Nueva novela", style = Tipo.pequeno, color = p.texto)
        }
    }
    editar?.let { DialogoNovela(it) { editar = null } }
}

/** Novela nueva, o el título y la portada de una que ya está: el libro se forma mientras escribes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogoNovela(editar: ResumenProyecto? = null, alCerrar: () -> Unit) {
    val a = app()
    val p = nord
    var titulo by remember { mutableStateOf(editar?.titulo.orEmpty()) }
    var genero by remember { mutableStateOf(editar?.genero.orEmpty()) }
    var color by remember { mutableIntStateOf(editar?.color?.takeIf { it in 1..LOMOS.size } ?: editar?.let { LOMOS.indexOf(lomoDe(it.id, 0)) + 1 } ?: (Math.floorMod(System.currentTimeMillis(), LOMOS.size) + 1)) }
    var foto by remember { mutableStateOf(editar?.portada) }
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    val elegir = rememberElegirImagen { b -> bytes = b; foto = File(a.cacheDir.also { it.mkdirs() }, "portada_${System.nanoTime()}.jpg").also { it.writeBytes(b); it.deleteOnExit() } }
    fun guardar(archivo: Boolean = false) {
        val nombre = titulo.trim().ifEmpty { if (editar != null) return; t("Mi historia") }
        val id = editar?.id ?: a.biblioteca.crear(nombre, abrirlo = false, genero = genero.trim(), color = color)
        if (editar != null || bytes != null) a.biblioteca.editar(id) { r ->
            val portada = bytes?.let { r.guardarImagen(it) } ?: if (foto == null) "" else r.actual.portada
            r.actualizar { x ->
                // La historia que se llamaba igual que la novela la sigue.
                x.copy(titulo = nombre, genero = genero.trim(), colorPortada = color, portada = portada, historias = x.historias.map { if (it.titulo == x.titulo) it.copy(titulo = nombre) else it })
            }
        }
        alCerrar()
        if (editar == null) { a.biblioteca.abrir(id); if (archivo) Subida.abrir(a) else a.avisarYa("Novela creada.") }
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = {
            Column {
                Text(if (editar == null) "Nueva novela" else "Título y portada", style = Tipo.subtitulo, color = p.texto)
                Text("Así se verá en tu estante", style = Tipo.pequeno, color = p.texto2)
            }
        },
        text = {
            Row(Modifier.width(512.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Libro(titulo.ifBlank { t("Mi historia") }, LOMOS[color - 1], 142.dp, 204.dp, foto = foto)
                Column(Modifier.weight(1f)) {
                    Text("Título", style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(bottom = 4.dp))
                    Campo(titulo, { titulo = it }, t("Mi historia"), Modifier.fillMaxWidth(), alEntrar = true, alEnter = { guardar() })
                    Text("Género", style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    Campo(genero, { genero = it }, t("Fantasía, romance…"), Modifier.fillMaxWidth(), alEnter = { guardar() })
                    Text("Color de la portada", style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LOMOS.forEachIndexed { i, tono ->
                            Box(
                                Modifier.toque { color = i + 1; foto = null; bytes = null }.size(34.dp).then(if (foto == null && color == i + 1) Modifier.border(2.dp, p.texto, CircleShape) else Modifier).padding(4.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(tono.first, tono.second))).semantics { contentDescription = "${t("Color")} ${i + 1}" },
                            )
                        }
                    }
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Boton(if (foto == null) "Poner una foto" else "Cambiar la foto", pequeno = true, icono = Iconos.imagen) { elegir() }
                        if (editar == null) Boton("Empezar desde un archivo", pequeno = true, icono = Iconos.importar) { guardar(archivo = true) }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar", color = p.texto2) } },
        confirmButton = { Boton(if (editar == null) "Crear novela" else "Guardar", principal = true, pequeno = true, habilitado = editar == null || titulo.isNotBlank()) { guardar() } },
    )
}

/** Una ficha nueva, abierta y con el cursor en el nombre. Si no se escribe nada, al salir no queda. */
fun crearFicha(a: CodiceApp, nav: Navegador, tipo: TipoEntidad, tipoPropio: String = "") {
    val e: Entidad = nuevaFicha(a.repo.actual, tipo, tipoPropio)
    a.repo.guardarEntidad(e)
    nav.ir(Ruta.Ficha(e.id))
}

fun crearCapitulo(a: CodiceApp, nav: Navegador) {
    val cid = a.repo.nuevoCapitulo()
    nav.raiz(Ruta.Manuscrito)
    nav.ir(Ruta.Editor(a.repo.hojaDeCapitulo(cid)))
}

/** Los formularios de «Crear» ([Pc.crear]): salen encima de donde estés, sin llevarte a otra pantalla. */
@Composable
fun FormulariosDeCrear(nav: Navegador) {
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    val cerrar = { Pc.crear = "" }
    when (Pc.crear) {
        "novela" -> DialogoNovela(alCerrar = cerrar)
        "editar" -> a.biblioteca.lista().firstOrNull { it.id == a.repo.base.name && !it.ilegible }?.let { DialogoNovela(it, cerrar) }
        "historia" -> DialogoTexto(t("Nueva historia del mismo mundo"), "", cerrar, t("Título (p. ej. AU café, Secuela…)")) { titulo -> a.repo.nuevaHistoria(titulo, true); cerrar(); nav.raiz(Ruta.Manuscrito) }
        "vinculo" -> DialogoVinculo(pr, null, "", cerrar) { r ->
            a.repo.guardarRelacion(r); cerrar()
            if (nav.actual !is Ruta.Relaciones) avisarConBoton(a, t("Vínculo guardado"), t("Ver")) { nav.raiz(Ruta.Mundo); nav.ir(Ruta.Relaciones()) }
        }
    }
}

/** Lo que baja al tocar «Crear». «Otra ficha» cambia la lista por las clases de ficha. */
@Composable
fun MenuCrear(abierto: Boolean, nav: Navegador, alCerrar: () -> Unit) {
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    var fichas by remember(abierto) { mutableStateOf(false) }
    val p = nord
    DropdownMenu(abierto, alCerrar) {
        Column(Modifier.width(230.dp)) {
            if (fichas) {
                DropdownMenuItem(text = { Text("Otra ficha", style = Tipo.fuerte, color = p.texto) }, leadingIcon = { Icon(Iconos.atras, t("Volver"), tint = p.texto, modifier = Modifier.size(18.dp)) }, onClick = { fichas = false })
                FilasDeMenu(
                    TipoEntidad.entries.filter { it != TipoEntidad.PROPIO && it != TipoEntidad.PERSONAJE }.map { tp -> Opcion(tp.etiqueta, iconoDe(tp)) { crearFicha(a, nav, tp) } } +
                        pr.tiposPropios.map { tp -> Opcion(tp.nombre, Iconos.plantilla) { crearFicha(a, nav, TipoEntidad.PROPIO, tp.id) } },
                    alCerrar,
                )
            } else {
                FilasDeMenu(listOf(Opcion("Capítulo", Iconos.libro) { crearCapitulo(a, nav) }, Opcion("Personaje", Iconos.persona) { crearFicha(a, nav, TipoEntidad.PERSONAJE) }), alCerrar)
                DropdownMenuItem(
                    text = { Text("Otra ficha", style = Tipo.cuerpo, color = p.texto) }, leadingIcon = { Icon(Iconos.mundo, null, tint = p.texto, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp)) }, onClick = { fichas = true },
                )
                FilasDeMenu(listOf(
                    Opcion("Vínculo", Iconos.red) { Pc.crear = "vinculo" },
                    Opcion("Historia o AU", Iconos.hilo) { Pc.crear = "historia" },
                    Opcion("Novela", Iconos.mas) { Pc.crear = "novela" },
                    Opcion("Subir archivos", Iconos.importar) { Subida.abrir(a) },
                ), alCerrar)
            }
        }
    }
}

/** El menú del nombre de la novela: las demás, su portada y sacarla o meterle cosas. */
@Composable
fun MenuNovela(abierto: Boolean, nav: Navegador, alCerrar: () -> Unit) {
    if (!abierto) return
    val a = app()
    val p = nord
    val novelas = remember { a.biblioteca.lista().enEstante() }
    DropdownMenu(true, alCerrar) {
        Column(Modifier.width(260.dp)) {
            Text("Tus novelas", style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            novelas.take(8).forEach { n ->
                val esta = n.id == a.repo.base.name
                DropdownMenuItem(
                    text = { TextoPropio(n.titulo, style = if (esta) Tipo.fuerte else Tipo.cuerpo, color = p.texto, maxLines = 1) },
                    leadingIcon = { Libro(n, 19.dp, 27.dp, inicial = true, estilo = Tipo.diminuto) },
                    trailingIcon = if (esta) ({ Icon(Iconos.ok, t("abierto"), tint = p.texto, modifier = Modifier.size(16.dp)) }) else null,
                    onClick = { alCerrar(); if (!esta) abrirNovela(a, nav, n) },
                )
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(1.dp).background(p.linea))
            FilasDeMenu(listOf(
                Opcion("Título y portada", Iconos.pluma) { Pc.crear = "editar" },
                Opcion("Exportar", Iconos.exportar, "Ctrl Mayús E") { nav.ir(Ruta.Exportar(a.repo.actual.historia?.id.orEmpty())) },
                Opcion("Subir archivos", Iconos.importar) { Subida.abrir(a) },
                Opcion("Ver todas", Iconos.carpeta) { nav.ir(Ruta.Biblioteca) },
            ), alCerrar)
        }
    }
}

/** El estado del capítulo: al tocarlo se escoge, en vez de ir dando la vuelta. */
@Composable
fun EstadoConMenu(estado: EstadoEscena, alElegir: (EstadoEscena) -> Unit) {
    val p = nord
    var abierto by remember { mutableStateOf(false) }
    Box {
        ChipEstado(estado) { abierto = true }
        DropdownMenu(abierto, { abierto = false }) {
            EstadoEscena.entries.forEach { e ->
                DropdownMenuItem(
                    text = { Text(e.etiqueta, style = if (e == estado) Tipo.fuerte else Tipo.cuerpo, color = p.texto) },
                    trailingIcon = if (e == estado) ({ Icon(Iconos.ok, null, tint = p.texto, modifier = Modifier.size(16.dp)) }) else null,
                    onClick = { abierto = false; if (e != estado) alElegir(e) },
                )
            }
        }
    }
}

/** Los tres puntos, con las mismas opciones (iconos y teclas) que el clic derecho. */
@Composable
fun PuntosDe(opciones: () -> List<Opcion>) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        Pista("Opciones") { Icon(Iconos.puntos, t("Opciones"), tint = nord.texto2, modifier = Modifier.toque { abierto = true }.size(32.dp).padding(6.dp)) }
        DropdownMenu(abierto, { abierto = false }) { if (abierto) FilasDeMenu(opciones()) { abierto = false } }
    }
}

/** «1 capítulo», «3 capítulos». */
fun cuantos(n: Int, uno: String, varios: String): String = "${miles(n)} ${t(if (n == 1) uno else varios)}"
