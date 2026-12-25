package com.saerling.codice.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.Aviso
import com.saerling.codice.datos.Entidad
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.estilo.AnalizadorEstilo
import com.saerling.codice.estilo.Analisis
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.estilo.FuenteHablante
import com.saerling.codice.estilo.LineaDialogo
import com.saerling.codice.estilo.Marca
import com.saerling.codice.estilo.TipoMarca
import com.saerling.codice.formato.Marcado
import com.saerling.codice.util.Corrector
import com.saerling.codice.util.Error
import com.saerling.codice.util.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PantallaEditor(nav: Navegador, escenaId: String) {
    // Cada escena, su propio editor: si se reutilizara, al pasar de una a otra se guardaría el texto de la nueva en la anterior.
    key(escenaId) { EditorEscena(nav, escenaId) }
}

/** El editor abierto, para guardar lo último que se tecleó antes de salir, sincronizar o perder la ventana. */
object EditorAbierto {
    @Volatile var guardar: (() -> Unit)? = null
    /** Con el modo foco, en pantallas anchas también se esconden los paneles de los lados. */
    var enFoco by mutableStateOf(false)
}

@Composable
private fun EditorEscena(nav: Navegador, escenaId: String) {
    val a = app()
    // El proyecto con el que se abrió: si se cambia de proyecto, lo pendiente se guarda en el suyo.
    val repo = remember { a.repo }
    val p = nord
    val ctx = LocalContext.current
    val pr by a.repo.proyecto.collectAsState()
    val prefs by a.preferencias.prefs.collectAsState()
    val tarea by a.musa.tarea.collectAsState()
    val sprint by a.sprint.collectAsState()
    val escena = pr.escena(escenaId)
    if (escena == null) { Vacio("Esta escena ya no existe."); return }
    val ia = !pr.ajustes.iaApagada

    var valor by remember(escenaId) { mutableStateOf(TextFieldValue(repo.texto(escenaId))) }
    val analizador = remember(pr.ajustes.muletillas) { AnalizadorEstilo(pr.ajustes.muletillas) }
    var analisis by remember { mutableStateOf(Analisis.VACIO) }
    var foco by remember { mutableStateOf(false) }
    LaunchedEffect(foco) { EditorAbierto.enFoco = foco }
    DisposableEffect(Unit) { onDispose { EditorAbierto.enFoco = false } }
    var verAvisos by remember { mutableStateOf(true) }
    var menuMusa by remember { mutableStateOf(false) }
    var mano by remember { mutableStateOf(false) }
    var ultimaMano by remember { mutableStateOf<IntRange?>(null) }
    var dialogos by remember { mutableStateOf<List<LineaDialogo>>(emptyList()) }
    var verDialogos by remember { mutableStateOf(false) }
    var elegirHablante by remember { mutableStateOf<LineaDialogo?>(null) }
    var elegirPov by remember { mutableStateOf(false) }
    var errores by remember { mutableStateOf<List<Error>>(emptyList()) }
    val textoActual by rememberUpdatedState(valor.text)
    // Lo último que se leyó o guardó en disco: así se nota si la sincronización trajo otro texto con el editor abierto.
    val enDisco = remember(escenaId) { arrayOf(valor.text) }
    val corrector = remember { Corrector(ctx) }
    val personajes = pr.personajes()
    val ignorar = remember(pr.entidades, prefs.diccionario) {
        (pr.entidades.flatMap { it.nombres }.flatMap { n -> Texto.palabra.findAll(n).map { it.value }.toList() } + prefs.diccionario).map { Texto.normalizar(it) }.toSet()
    }
    val fuente = fuenteDe(prefs.fuente)
    val estiloProsa = Tipo.prosa.copy(
        fontFamily = fuente.familia, fontSize = prefs.tamano.sp, lineHeight = (prefs.tamano * prefs.interlineado).sp, color = p.tinta,
        textIndent = if (prefs.sangria) TextIndent(firstLine = (prefs.tamano * 1.15f).sp) else TextIndent.None,
    )
    val insertarImagen = rememberElegirImagen { bytes -> valor = insertar(valor, "\n![](${a.repo.guardarImagen(bytes)})\n") }

    LaunchedEffect(escenaId) { a.repo.abrirEscena(escenaId) }
    val cursor0 = remember { FocusRequester() }
    if (ES_PC) LaunchedEffect(Unit) { delay(250); runCatching { cursor0.requestFocus() } }
    LaunchedEffect(valor.text, analizador) {
        delay(250)
        analisis = withContext(Dispatchers.Default) { analizador.analizar(valor.text) }
    }
    LaunchedEffect(valor.text, personajes, escena.dialogos) {
        delay(300)
        dialogos = withContext(Dispatchers.Default) { Dialogos.analizar(valor.text, personajes, escena.dialogos) }
    }
    LaunchedEffect(valor.text, prefs.corrector, ignorar) {
        if (!prefs.corrector) { errores = emptyList(); return@LaunchedEffect }
        delay(1200)
        errores = runCatching { corrector.revisar(valor.text, ignorar) }.getOrDefault(emptyList())
    }
    LaunchedEffect(valor.text) {
        delay(900)
        repo.guardarTexto(escenaId, valor.text)
        enDisco[0] = valor.text
    }
    LaunchedEffect(pr.modificado, escena.modificada) {
        val disco = repo.texto(escenaId)
        if (disco == enDisco[0]) return@LaunchedEffect
        if (disco != valor.text) {
            if (valor.text == enDisco[0]) valor = TextFieldValue(disco, TextRange(valor.selection.start.coerceAtMost(disco.length)))
            else repo.guardarVersion(escenaId, "conflicto de sincronizacion", disco)
        }
        enDisco[0] = disco
    }
    DisposableEffect(escenaId) {
        val guardar = { val t = textoActual; if (t != enDisco[0]) { repo.guardarTexto(escenaId, t); enDisco[0] = t } }
        EditorAbierto.guardar = guardar
        onDispose { guardar(); if (EditorAbierto.guardar === guardar) EditorAbierto.guardar = null; corrector.cerrar() }
    }

    val avisos = if (ia) pr.avisosAbiertos.filter { it.escenaId == escenaId } else emptyList()
    val rangosAviso = remember(avisos, valor.text) { rangosDeAvisos(avisos, pr.hechos.filter { it.escenaId == escenaId }.map { it.texto to it.cita }, valor.text) }
    val colores = remember(dialogos, pr.entidades, prefs.colorDialogos, p) {
        if (!prefs.colorDialogos) emptyList() else dialogos.mapNotNull { l -> l.hablanteId?.let { id -> (l.inicio until l.fin) to lerp(p.tinta, colorDe(pr.entidad(id), p), 0.55f) } }
    }
    val transformacion = remember(analisis, rangosAviso, colores, errores, p) { Resaltado(analisis.marcas, rangosAviso, colores, errores, p) }
    val cursor = valor.selection.start
    val errorEnCursor = errores.firstOrNull { cursor in it.inicio..it.fin }
    val dialogoEnCursor = dialogos.firstOrNull { cursor in it.inicio..it.fin }
    val pov = povDe(pr, escena)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancha = maxWidth >= 520.dp
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.atras, t("Volver"), tint = p.texto, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { nav.atras() }.padding(9.dp))
                Column(Modifier.weight(1f)) {
                    TextoPropio(escena.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                    if (!foco && ancha) Text("${pr.codigo(escenaId)} · ${miles(Texto.contarPalabras(valor.text))} ${t("palabras")} · +${pr.palabrasHoy()} ${t("hoy")}", style = Tipo.diminuto, color = p.tenue, traducir = false)
                }
                sprint?.let { s ->
                    Chip("%d:%02d".format(s.restante / 60, s.restante % 60), TonoChip.ACENTO, Iconos.reloj) { a.terminarSprint() }
                    Spacer(Modifier.width(4.dp))
                }
                if (!foco) Chip(pov?.nombre ?: t("POV"), elegido(pov != null), Iconos.ojo) { elegirPov = true }
                Icon(Iconos.foco, t("Modo foco"), tint = if (foco) p.acento else p.tenue, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).clickable { foco = !foco }.padding(9.dp))
                if (!foco) MenuPuntos(
                    listOf(
                        t("Leer esta escena") to { nav.ir(Ruta.Lectura(pr.historiaDe(escenaId)?.id.orEmpty(), escenaId)) },
                        t("Guardar versión") to { a.repo.guardarTexto(escenaId, valor.text); a.repo.guardarVersion(escenaId, "a mano"); a.avisarYa("Versión guardada.") },
                        t("Versiones") to { a.repo.guardarTexto(escenaId, valor.text); nav.ir(Ruta.Versiones(escenaId)) },
                        t("Diálogos de la escena") to { verDialogos = true },
                        t("Copiar para AO3") to { a.repo.guardarTexto(escenaId, valor.text); Acciones.copiarEscenaParaAo3(a, escenaId) },
                        (if (prefs.corrector) t("Apagar corrector") else t("Encender corrector")) to { a.preferencias.cambiar { it.copy(corrector = !it.corrector) } },
                        t("Apariencia del texto") to { nav.ir(Ruta.Apariencia) },
                    ),
                )
                if (ia) Box(Modifier.toque { menuMusa = true }.semantics { contentDescription = t("Musa") }.size(40.dp), contentAlignment = Alignment.Center) { Orbe(20.dp, pensando = tarea != null) }
            }
            // En el teléfono los datos no caben al lado de los botones: van en su propia línea.
            if (!foco && !ancha) Text("${pr.codigo(escenaId)} · ${miles(Texto.contarPalabras(valor.text))} ${t("palabras")} · +${pr.palabrasHoy()} ${t("hoy")}", style = Tipo.diminuto, color = p.tenue, traducir = false, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(3.dp).clip(RoundedCornerShape(3.dp)).background(p.control)) {
                Box(Modifier.fillMaxWidth((pr.palabrasHoy().toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1)).coerceIn(0f, 1f)).height(3.dp).background(p.acento))
            }

            // Con ratón, un clic en cualquier parte vacía de la hoja sigue escribiendo al final.
            val hoja = if (ES_PC) Modifier.pointerInput(Unit) { detectTapGestures { valor = valor.copy(selection = TextRange(valor.text.length)); runCatching { cursor0.requestFocus() } } } else Modifier
            Column(Modifier.weight(1f).fillMaxWidth().then(hoja).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = prefs.anchoTexto.dp).fillMaxWidth()) {
                    if (tarea != null && ia) Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Orbe(14.dp, pensando = true); Spacer(Modifier.width(8.dp)); Text("$tarea…", style = Tipo.pequeno, color = p.tenue)
                    }
                    if (avisos.isNotEmpty() && !foco) {
                        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { verAvisos = !verAvisos }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("${avisos.size} ${if (avisos.size == 1) t("aviso") else t("avisos")} ${t("de la Musa")}", style = Tipo.pequeno, color = p.acento, traducir = false)
                            Icon(if (verAvisos) Iconos.arriba else Iconos.abajo, null, tint = p.acento, modifier = Modifier.size(14.dp))
                        }
                        if (verAvisos) {
                            avisos.forEach { av -> TarjetaAviso(av, irA = { cod -> pr.escenaPorCodigo(cod)?.let { nav.ir(Ruta.Editor(it.id)) } }) }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    BasicTextField(
                        value = valor,
                        onValueChange = { nuevo -> valor = pegadoConFormato(ctx, valor, nuevo) },
                        textStyle = estiloProsa,
                        cursorBrush = SolidColor(p.acento),
                        visualTransformation = transformacion,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp).focusRequester(cursor0).onPreviewKeyEvent { e ->
                            atajoEditor(e, { x, y -> valor = envolver(valor, x, y) }, { foco = !foco }) { a.repo.guardarTexto(escenaId, valor.text); a.repo.guardarAhora(); a.avisarYa("Guardado.") }
                        },
                        decorationBox = { campo ->
                            Box {
                                if (valor.text.isEmpty()) Text("Empieza a escribir…", style = estiloProsa.copy(color = p.tenue))
                                campo()
                            }
                        },
                    )
                }
            }

            if (errorEnCursor != null) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.corrector, null, tint = p.rojo, modifier = Modifier.size(16.dp))
                    errorEnCursor.sugerencias.forEach { s -> Chip(s, TonoChip.ACENTO) { valor = reemplazar(valor, errorEnCursor.inicio, errorEnCursor.fin, s) } }
                    Chip(t("Añadir al diccionario")) { a.preferencias.cambiar { it.copy(diccionario = (it.diccionario + errorEnCursor.palabra).distinct()) } }
                }
            } else if (dialogoEnCursor != null && !foco) {
                val h = dialogoEnCursor.hablanteId?.let { pr.entidad(it) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.dialogo, null, tint = colorDe(h, p), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (h != null) "${t("Habla")}: ${h.nombre}" + when (dialogoEnCursor.fuente) { FuenteHablante.ALTERNANCIA -> " (${t("por turnos")})"; FuenteHablante.MANUAL -> " (${t("a mano")})"; else -> "" } else t("¿Quién habla?"),
                        style = Tipo.pequeno, color = p.texto2, traducir = false, modifier = Modifier.weight(1f),
                    )
                    Chip(t("Cambiar"), TonoChip.ACENTO) { elegirHablante = dialogoEnCursor }
                }
            }
            if (!foco) Leyenda(analisis, errores.size, dialogos)
            if (mano) PanelEscrituraMano(
                alInsertar = { texto ->
                    if (texto.startsWith("\u0008")) {
                        ultimaMano?.let { r -> val nuevo = texto.drop(1); valor = reemplazar(valor, r.first, r.last + 1, nuevo); ultimaMano = r.first until r.first + nuevo.length }
                    } else {
                        val ini = valor.selection.start
                        val sep = if (ini > 0 && valor.text.getOrNull(ini - 1)?.isWhitespace() == false && texto != " ") " " else ""
                        valor = insertar(valor, sep + texto)
                        ultimaMano = (ini + sep.length) until (ini + sep.length + texto.length)
                    }
                },
                alCerrar = { mano = false },
            )
            BarraTeclado(alInsertar = { antes, despues -> valor = envolver(valor, antes, despues) }, alImagen = insertarImagen, alMano = { mano = !mano }, mano = mano)
        }
        if (ia) HojaMusa(menuMusa, alCerrar = { menuMusa = false }) { accion ->
            menuMusa = false
            a.repo.guardarTexto(escenaId, valor.text)
            a.conMusa {
                when (accion) {
                    0 -> a.musa.revisarEscena(escenaId).let { r -> if (r.avisos + r.nuevas + r.hechos == 0) "Revisada: todo en orden." else "Revisada: ${r.avisos} avisos, ${r.nuevas} cosas nuevas, ${r.hechos} hechos." }
                    1 -> "Lector beta: ${a.musa.lectorBeta(escenaId)} observaciones."
                    2 -> a.musa.realismo(escenaId).let { n -> if (n == 0) "Lógica y ciencia: nada raro." else "Lógica y ciencia: $n observaciones." }
                    else -> "Diálogos: ${a.musa.atribuirDialogos(escenaId)} asignados."
                }
            }
        }
    }

    if (elegirPov) {
        DialogoElegir(t("¿Desde los ojos de quién?"), listOf<Entidad?>(null) + personajes, { it?.nombre ?: t("Sin punto de vista") }, { elegirPov = false }) { e ->
            a.repo.editarEscena(escenaId) { it.copy(pov = e?.id.orEmpty()) }
            elegirPov = false
        }
    }
    elegirHablante?.let { l ->
        val opciones: List<Pair<String, String>> = listOf(t("Automático") to "auto", t("Nadie (narración)") to "") + personajes.map { it.nombre to it.id }
        DialogoElegir(t("¿Quién dice esto?"), opciones, { it.first }, { elegirHablante = null }, extra = {
            TextoPropio("«${l.dicho.take(120)}»", style = Tipo.pequeno.copy(fontStyle = FontStyle.Italic), color = p.tenue, modifier = Modifier.padding(bottom = 8.dp))
        }) { (_, id) ->
            a.repo.asignarDialogo(escenaId, l.huella, if (id == "auto") null else id)
            elegirHablante = null
        }
    }
    if (verDialogos) {
        DialogoElegir(t("Diálogos de la escena"), dialogos, { l -> "${l.hablanteId?.let { pr.entidad(it)?.nombre } ?: "¿?"} — ${l.dicho.take(70)}" }, { verDialogos = false }, extra = {
            Text("Toca uno para cambiar quién lo dice.", style = Tipo.pequeno, color = p.tenue, modifier = Modifier.padding(bottom = 6.dp))
        }) { l -> verDialogos = false; elegirHablante = l }
    }
}

/** Si lo pegado trae formato (Word, Docs, AO3…), se conservan negritas, cursivas y cortes. */
private fun pegadoConFormato(ctx: Context, viejo: TextFieldValue, nuevo: TextFieldValue): TextFieldValue {
    if (nuevo.text.length - viejo.text.length < 12) return nuevo
    val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip ?: return nuevo
    if (clip.itemCount == 0) return nuevo
    val item = clip.getItemAt(0)
    val html = item.htmlText ?: return nuevo
    val plano = item.text?.toString() ?: return nuevo
    val ini = viejo.selection.min
    if (ini + plano.length > nuevo.text.length || nuevo.text.substring(ini, ini + plano.length) != plano) return nuevo
    val md = runCatching { Marcado.desdeHtml(html) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return nuevo
    return TextFieldValue(nuevo.text.substring(0, ini) + md + nuevo.text.substring(ini + plano.length), TextRange(ini + md.length))
}

/** Qué puede hacer la Musa con esta escena: un panel que crece desde su botón, arriba a la derecha, y vuelve a él. */
@Composable
private fun BoxScope.HojaMusa(abierta: Boolean, alCerrar: () -> Unit, alElegir: (Int) -> Unit) {
    val p = nord
    BackHandler(enabled = abierta, onBack = alCerrar)
    AnimatedVisibility(abierta, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize().background(Color(0x59000000)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = alCerrar)) }
    val origen = TransformOrigin(0.94f, 0f)
    AnimatedVisibility(
        abierta, modifier = Modifier.align(Alignment.TopEnd).navigationBarsPadding().imePadding().padding(top = 52.dp, start = 12.dp, end = 12.dp, bottom = 12.dp),
        enter = scaleIn(spring(0.72f, 420f), 0.2f, origen) + fadeIn(), exit = scaleOut(tween(170), 0.2f, origen) + fadeOut(tween(150)),
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(p.solido)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Orbe(26.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("¿Qué hago con esta escena?", style = Tipo.subtitulo, color = p.texto)
                    Text("La Musa corre en tu teléfono y nunca escribe por ti", style = Tipo.diminuto, color = p.tenue)
                }
            }
            Spacer(Modifier.height(8.dp))
            OpcionHoja(Iconos.alerta, p.rojo, "Revisar continuidad", "Hechos, entidades nuevas y reglas de magia") { alElegir(0) }
            OpcionHoja(Iconos.ojo, p.acento, "Lector beta", "Dónde se cae la atención, qué falta") { alElegir(1) }
            OpcionHoja(Iconos.ciencia, p.naranja, "Lógica y ciencia", "Viajes, física y cuentas, con herramientas") { alElegir(2) }
            OpcionHoja(Iconos.dialogo, p.morado, "¿Quién habla?", "Asigna los diálogos que las reglas no supieron") { alElegir(3) }
        }
    }
}

@Composable
private fun OpcionHoja(icono: ImageVector, color: Color, titulo: String, detalle: String, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(vertical = 11.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(icono, color, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = Tipo.fuerte, color = p.texto)
            Text(detalle, style = Tipo.pequeno, color = p.tenue)
        }
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun TarjetaAviso(av: Aviso, irA: (String) -> Unit) {
    val a = app()
    val p = nord
    val color = when (av.tipo) {
        TipoAviso.CONTRADICCION, TipoAviso.DUDA -> p.rojo
        TipoAviso.HUECO -> p.amarillo
        TipoAviso.REALISMO -> p.naranja
        TipoAviso.LECTOR -> p.acento
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(p.tarjeta)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (av.tipo == TipoAviso.LECTOR) Iconos.ojo else if (av.tipo == TipoAviso.REALISMO) Iconos.ciencia else Iconos.alerta, null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(av.tipo.etiqueta, style = Tipo.diminuto.copy(fontWeight = Tipo.fuerte.fontWeight), color = color)
        }
        TextoPropio(av.mensaje, style = Tipo.cuerpo, color = p.texto2, modifier = Modifier.padding(top = 4.dp))
        if (av.pregunta.isNotBlank()) TextoPropio(av.pregunta, style = Tipo.cuerpo.copy(fontStyle = FontStyle.Italic), color = p.texto2)
        val citaEscena = av.citas.map { it.trim('[', ']', ' ').substringBefore(' ') }.firstOrNull { it.startsWith("E") }
        Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (av.tipo) {
                TipoAviso.DUDA -> {
                    Boton("Sí, es intencional", principal = true, pequeno = true) { a.repo.avisoIntencional(av.id) }
                    if (citaEscena != null) Boton("${t("Ver")} $citaEscena", pequeno = true) { irA(citaEscena) }
                    Boton("Ignorar", pequeno = true) { a.repo.resolverAviso(av.id) }
                }
                TipoAviso.CONTRADICCION -> {
                    if (citaEscena != null) Boton("${t("Ver")} $citaEscena", pequeno = true) { irA(citaEscena) }
                    Boton("Ya lo corregí", principal = true, pequeno = true) { a.repo.resolverAviso(av.id) }
                    Boton("Es intencional", pequeno = true) { a.repo.avisoIntencional(av.id) }
                }
                else -> Boton("Entendido", pequeno = true) { a.repo.resolverAviso(av.id) }
            }
        }
    }
}

@Composable
private fun Leyenda(an: Analisis, errores: Int, dialogos: List<LineaDialogo>) {
    val r = an.resumen
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (errores > 0) Chip("${t("Ortografía")} $errores", TonoChip.ROJO)
        if (r.muletillas > 0) Chip("${t("Muletillas")} ${r.muletillas}", TonoChip.NARANJA)
        if (r.adverbios > 0) Chip("-mente ${r.adverbios}", TonoChip.MORADO)
        if (r.repeticiones > 0) Chip("${t("Repeticiones")} ${r.repeticiones}", TonoChip.AMARILLO)
        if (r.frasesLargas > 0) Chip("${t("Frases largas")} ${r.frasesLargas}", TonoChip.NEUTRO)
        if (r.frases > 0) Chip("${t("Frase")} ≈${r.mediaPalabrasFrase.toInt()} ${t("pal.")}")
        if (r.palabras > 0) Chip("${t("Diálogo")} ${r.porcentajeDialogo} %")
        val dudosos = dialogos.count { it.hablanteId == null }
        if (dudosos > 0) Chip("${t("Sin hablante")} $dudosos", TonoChip.MORADO)
    }
}

@Composable
private fun BarraTeclado(alInsertar: (String, String) -> Unit, alImagen: () -> Unit, alMano: () -> Unit, mano: Boolean) {
    val p = nord
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(p.vidrio)
            .padding(horizontal = 6.dp, vertical = 4.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeclaTexto("B", negrita = true) { alInsertar("**", "**") }
        TeclaTexto("I", cursiva = true) { alInsertar("*", "*") }
        TeclaTexto("—") { alInsertar("—", "") }
        TeclaTexto("«»") { alInsertar("«", "»") }
        TeclaTexto("¶") { alInsertar("\n", "") }
        TeclaTexto("⁂") { alInsertar("\n* * *\n", "") }
        TeclaIcono(Iconos.imagen, t("Imagen"), alImagen)
        TeclaIcono(Iconos.mano, t("Escribir a mano"), alMano, activo = mano)
    }
}

@Composable
private fun TeclaTexto(texto: String, cursiva: Boolean = false, negrita: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    Box(Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Text(texto, traducir = false, style = Tipo.fuerte.copy(fontSize = 15.sp, fontStyle = if (cursiva) FontStyle.Italic else FontStyle.Normal, fontWeight = if (negrita) FontWeight.Bold else Tipo.fuerte.fontWeight, fontFamily = if (cursiva) Literata else Tipo.fuerte.fontFamily), color = p.texto2)
    }
}

@Composable
private fun TeclaIcono(icono: ImageVector, descripcion: String, alPulsar: () -> Unit, activo: Boolean = false) {
    val p = nord
    Box(Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (activo) p.acento.copy(alpha = 0.18f) else Color.Transparent).clickable(onClick = alPulsar).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Icon(icono, descripcion, tint = if (activo) p.acento else p.texto2, modifier = Modifier.size(19.dp))
    }
}

private fun envolver(v: TextFieldValue, antes: String, despues: String): TextFieldValue {
    val ini = v.selection.min
    val fin = v.selection.max
    val sel = v.text.substring(ini, fin)
    val nuevo = v.text.substring(0, ini) + antes + sel + despues + v.text.substring(fin)
    val cursor = if (sel.isEmpty()) ini + antes.length else ini + antes.length + sel.length + despues.length
    return TextFieldValue(nuevo, TextRange(cursor))
}

private fun insertar(v: TextFieldValue, texto: String) = envolver(v, texto, "")

private fun reemplazar(v: TextFieldValue, ini: Int, fin: Int, texto: String): TextFieldValue {
    if (ini < 0 || fin > v.text.length || ini > fin) return v
    return TextFieldValue(v.text.substring(0, ini) + texto + v.text.substring(fin), TextRange(ini + texto.length))
}

private fun rangosDeAvisos(avisos: List<Aviso>, hechos: List<Pair<String, String>>, texto: String): List<IntRange> {
    val res = ArrayList<IntRange>()
    for (av in avisos) {
        if (av.hecho.isBlank()) continue
        val cita = hechos.firstOrNull { Texto.normalizar(it.first) == Texto.normalizar(av.hecho) }?.second ?: continue
        if (cita.length < 4) continue
        val i = texto.indexOf(cita)
        if (i >= 0) res.add(i until i + cita.length)
    }
    return res
}

/**
 * Cómo se ve el texto sin cambiarlo: negrita y cursiva reales (las marcas quedan tenues), cortes de
 * escena centrados, diálogos con el color de quien habla, errores de ortografía y marcas de estilo.
 */
private class Resaltado(
    private val marcas: List<Marca>,
    private val avisos: List<IntRange>,
    private val dialogos: List<Pair<IntRange, Color>>,
    private val errores: List<Error>,
    private val p: Paleta,
) : VisualTransformation {
    private val negrita = Regex("\\*\\*([^*\\n]+?)\\*\\*")
    private val cursiva = Regex("(?<![*\\w])\\*(?![*\\s])([^*\\n]+?)(?<![\\s*])\\*(?![*\\w])")
    private val tenue = SpanStyle(color = p.tenue.copy(alpha = 0.45f), fontSize = 0.7.em)

    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val b = AnnotatedString.Builder(text)
        val n = s.length
        for ((r, c) in dialogos) if (r.last < n && r.first <= r.last) b.addStyle(SpanStyle(color = c), r.first, r.last + 1)
        var pos = 0
        for (linea in s.split('\n')) {
            val fin = pos + linea.length
            when {
                linea.isNotEmpty() && Marcado.esCorte(linea) -> {
                    b.addStyle(ParagraphStyle(textAlign = TextAlign.Center, textIndent = TextIndent.None), pos, fin)
                    b.addStyle(SpanStyle(color = p.tenue, letterSpacing = 0.3.em), pos, fin)
                }
                Marcado.imagenDe(linea) != null -> {
                    b.addStyle(ParagraphStyle(textAlign = TextAlign.Center, textIndent = TextIndent.None), pos, fin)
                    b.addStyle(SpanStyle(color = p.acento, fontSize = 0.75.em, fontStyle = FontStyle.Italic, background = p.acento.copy(alpha = 0.08f)), pos, fin)
                }
                else -> {
                    negrita.findAll(linea).forEach { m ->
                        val i = pos + m.range.first
                        val f = pos + m.range.last + 1
                        b.addStyle(SpanStyle(fontWeight = FontWeight.Bold), i + 2, f - 2)
                        b.addStyle(tenue, i, i + 2); b.addStyle(tenue, f - 2, f)
                    }
                    cursiva.findAll(linea).forEach { m ->
                        val i = pos + m.range.first
                        val f = pos + m.range.last + 1
                        b.addStyle(SpanStyle(fontStyle = FontStyle.Italic), i + 1, f - 1)
                        b.addStyle(tenue, i, i + 1); b.addStyle(tenue, f - 1, f)
                    }
                }
            }
            pos = fin + 1
        }
        for (m in marcas) {
            if (m.inicio >= n || m.fin > n || m.inicio >= m.fin) continue
            val estilo = when (m.tipo) {
                TipoMarca.MULETILLA -> SpanStyle(background = p.naranja.copy(alpha = 0.22f), textDecoration = TextDecoration.Underline)
                TipoMarca.ADVERBIO_MENTE -> SpanStyle(background = p.morado.copy(alpha = 0.22f))
                TipoMarca.REPETICION -> SpanStyle(background = p.amarillo.copy(alpha = 0.22f))
                TipoMarca.FRASE_LARGA -> SpanStyle(background = p.borde.copy(alpha = 0.18f))
            }
            b.addStyle(estilo, m.inicio, m.fin)
        }
        for (e in errores) if (e.fin <= n && e.inicio < e.fin) b.addStyle(SpanStyle(textDecoration = TextDecoration.Underline, background = p.rojo.copy(alpha = 0.16f)), e.inicio, e.fin)
        for (r in avisos) if (r.last < n) b.addStyle(SpanStyle(background = p.rojo.copy(alpha = 0.25f)), r.first, r.last + 1)
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}
