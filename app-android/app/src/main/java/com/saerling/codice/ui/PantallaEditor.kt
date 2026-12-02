package com.saerling.codice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.Aviso
import com.saerling.codice.datos.TipoAviso
import com.saerling.codice.estilo.AnalizadorEstilo
import com.saerling.codice.estilo.Analisis
import com.saerling.codice.estilo.Marca
import com.saerling.codice.estilo.TipoMarca
import com.saerling.codice.util.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PantallaEditor(nav: Navegador, escenaId: String) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val tarea by a.musa.tarea.collectAsState()
    val sprint by a.sprint.collectAsState()
    val escena = pr.escena(escenaId)
    if (escena == null) {
        Vacio("Esta escena ya no existe.")
        return
    }

    var valor by remember(escenaId) { mutableStateOf(TextFieldValue(a.repo.texto(escenaId))) }
    val analizador = remember(pr.ajustes.muletillas) { AnalizadorEstilo(pr.ajustes.muletillas) }
    var analisis by remember { mutableStateOf(Analisis.VACIO) }
    var foco by remember { mutableStateOf(false) }
    var verAvisos by remember { mutableStateOf(true) }
    var menuMusa by remember { mutableStateOf(false) }
    val textoActual by rememberUpdatedState(valor.text)

    LaunchedEffect(escenaId) { a.repo.abrirEscena(escenaId) }
    LaunchedEffect(valor.text, analizador) {
        delay(250)
        analisis = withContext(Dispatchers.Default) { analizador.analizar(valor.text) }
    }
    LaunchedEffect(valor.text) {
        delay(900)
        a.repo.guardarTexto(escenaId, valor.text)
    }
    DisposableEffect(escenaId) { onDispose { a.repo.guardarTexto(escenaId, textoActual) } }

    val avisos = pr.avisosAbiertos.filter { it.escenaId == escenaId }
    val rangosAviso = remember(avisos, valor.text) { rangosDeAvisos(avisos, pr.hechos.filter { it.escenaId == escenaId }.map { it.texto to it.cita }, valor.text) }
    val transformacion = remember(analisis, rangosAviso, p) { Resaltado(analisis.marcas, rangosAviso, p) }

    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        // Barra superior
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.atras, "Volver", tint = p.texto, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { nav.atras() }.padding(9.dp))
            Column(Modifier.weight(1f)) {
                Text(escena.titulo, style = Tipo.fuerte, color = p.texto, maxLines = 1)
                if (!foco) {
                    val n = Texto.contarPalabras(valor.text)
                    Text("${pr.codigo(escenaId)} · ${miles(n)} palabras · +${pr.palabrasHoy()} hoy", style = Tipo.diminuto, color = p.tenue)
                }
            }
            sprint?.let { s ->
                Chip("%d:%02d".format(s.restante / 60, s.restante % 60), TonoChip.ACENTO, Iconos.reloj) { a.terminarSprint() }
                Spacer(Modifier.width(4.dp))
            }
            Icon(Iconos.foco, "Modo foco", tint = if (foco) p.acento else p.tenue, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).clickable { foco = !foco }.padding(9.dp))
            Box {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).clickable { menuMusa = true }, contentAlignment = Alignment.Center) {
                    Orbe(20.dp, pensando = tarea != null)
                }
                MenuMusa(menuMusa, { menuMusa = false }) { accion ->
                    menuMusa = false
                    a.repo.guardarTexto(escenaId, valor.text)
                    a.conMusa {
                        when (accion) {
                            0 -> a.musa.revisarEscena(escenaId).let { r -> if (r.avisos + r.nuevas + r.hechos == 0) "Revisada: todo en orden." else "Revisada: ${r.avisos} avisos, ${r.nuevas} cosas nuevas, ${r.hechos} hechos." }
                            1 -> "Lector beta: ${a.musa.lectorBeta(escenaId)} observaciones."
                            else -> a.musa.realismo(escenaId).let { n -> if (n == 0) "Lógica y ciencia: nada raro." else "Lógica y ciencia: $n observaciones." }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(3.dp).clip(RoundedCornerShape(3.dp)).background(p.control)) {
            Box(Modifier.fillMaxWidth((pr.palabrasHoy().toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1)).coerceIn(0f, 1f)).height(3.dp).background(p.acento))
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (tarea != null) {
                Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Orbe(14.dp, pensando = true)
                    Spacer(Modifier.width(8.dp))
                    Text("$tarea…", style = Tipo.pequeno, color = p.tenue)
                }
            }
            if (avisos.isNotEmpty() && !foco) {
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { verAvisos = !verAvisos }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${avisos.size} ${if (avisos.size == 1) "aviso" else "avisos"} de la Musa", style = Tipo.pequeno, color = p.acento)
                    Icon(if (verAvisos) Iconos.arriba else Iconos.abajo, null, tint = p.acento, modifier = Modifier.size(14.dp))
                }
                if (verAvisos) {
                    avisos.forEach { av -> TarjetaAviso(av, irA = { cod -> pr.escenaPorCodigo(cod)?.let { nav.ir(Ruta.Editor(it.id)) } }) }
                    Spacer(Modifier.height(8.dp))
                }
            }
            BasicTextField(
                value = valor,
                onValueChange = { valor = it },
                textStyle = Tipo.prosa.copy(color = p.tinta, textIndent = TextIndent(firstLine = 18.sp)),
                cursorBrush = SolidColor(p.acento),
                visualTransformation = transformacion,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp),
                decorationBox = { campo ->
                    Box {
                        if (valor.text.isEmpty()) Text("Empieza a escribir…", style = Tipo.prosa, color = p.tenue)
                        campo()
                    }
                },
            )
        }

        if (!foco) Leyenda(analisis)
        BarraTeclado(
            alInsertar = { antes, despues -> valor = envolver(valor, antes, despues) },
        )
    }
}

@Composable
private fun MenuMusa(abierto: Boolean, alCerrar: () -> Unit, alElegir: (Int) -> Unit) {
    DropdownMenu(expanded = abierto, onDismissRequest = alCerrar) {
        DropdownMenuItem(text = { Text("Revisar escena (continuidad)") }, leadingIcon = { Icon(Iconos.alerta, null) }, onClick = { alElegir(0) })
        DropdownMenuItem(text = { Text("Lector beta") }, leadingIcon = { Icon(Iconos.ojo, null) }, onClick = { alElegir(1) })
        DropdownMenuItem(text = { Text("Lógica y ciencia") }, leadingIcon = { Icon(Iconos.ciencia, null) }, onClick = { alElegir(2) })
    }
}

@Composable
private fun TarjetaAviso(av: Aviso, irA: (String) -> Unit) {
    val a = app()
    val p = nord
    val color = when (av.tipo) {
        TipoAviso.CONTRADICCION -> p.rojo
        TipoAviso.DUDA -> p.rojo
        TipoAviso.HUECO -> p.amarillo
        TipoAviso.REALISMO -> p.naranja
        TipoAviso.LECTOR -> p.acento
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(p.tarjeta)
            .border(1.dp, p.linea, RoundedCornerShape(14.dp))
            .drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 15.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (av.tipo == TipoAviso.LECTOR) Iconos.ojo else if (av.tipo == TipoAviso.REALISMO) Iconos.ciencia else Iconos.alerta, null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(av.tipo.etiqueta, style = Tipo.diminuto.copy(fontWeight = Tipo.fuerte.fontWeight), color = color)
        }
        Text(av.mensaje, style = Tipo.cuerpo, color = p.texto2, modifier = Modifier.padding(top = 4.dp))
        if (av.pregunta.isNotBlank()) Text(av.pregunta, style = Tipo.cuerpo.copy(fontStyle = FontStyle.Italic), color = p.texto2)
        val citaEscena = av.citas.map { it.trim('[', ']', ' ').substringBefore(' ') }.firstOrNull { it.startsWith("E") }
        Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (av.tipo) {
                TipoAviso.DUDA -> {
                    Boton("Sí, es intencional", principal = true, pequeno = true) { a.repo.avisoIntencional(av.id) }
                    if (citaEscena != null) Boton("Ver $citaEscena", pequeno = true) { irA(citaEscena) }
                    Boton("Ignorar", pequeno = true) { a.repo.resolverAviso(av.id) }
                }
                TipoAviso.CONTRADICCION -> {
                    if (citaEscena != null) Boton("Ver $citaEscena", pequeno = true) { irA(citaEscena) }
                    Boton("Ya lo corregí", principal = true, pequeno = true) { a.repo.resolverAviso(av.id) }
                    Boton("Es intencional", pequeno = true) { a.repo.avisoIntencional(av.id) }
                }
                else -> Boton("Entendido", pequeno = true) { a.repo.resolverAviso(av.id) }
            }
        }
    }
}

@Composable
private fun Leyenda(an: Analisis) {
    val r = an.resumen
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (r.muletillas > 0) Chip("Muletillas ${r.muletillas}", TonoChip.NARANJA)
        if (r.adverbios > 0) Chip("-mente ${r.adverbios}", TonoChip.MORADO)
        if (r.repeticiones > 0) Chip("Repeticiones ${r.repeticiones}", TonoChip.AMARILLO)
        if (r.frasesLargas > 0) Chip("Frases largas ${r.frasesLargas}", TonoChip.NEUTRO)
        if (r.frases > 0) Chip("Frase ≈${r.mediaPalabrasFrase.toInt()} pal.")
        if (r.palabras > 0) Chip("Diálogo ${r.porcentajeDialogo} %")
    }
}

@Composable
private fun BarraTeclado(alInsertar: (String, String) -> Unit) {
    val p = nord
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(p.vidrio)
            .border(1.dp, p.linea, RoundedCornerShape(18.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeclaTexto("B") { alInsertar("**", "**") }
        TeclaTexto("I", cursiva = true) { alInsertar("*", "*") }
        TeclaTexto("—") { alInsertar("—", "") }
        TeclaTexto("«»") { alInsertar("«", "»") }
        TeclaTexto("¶") { alInsertar("\n", "") }
        TeclaTexto("* * *") { alInsertar("\n\n* * *\n\n", "") }
    }
}

@Composable
private fun TeclaTexto(t: String, cursiva: Boolean = false, alPulsar: () -> Unit) {
    val p = nord
    Box(Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(t, style = Tipo.fuerte.copy(fontSize = 15.sp, fontStyle = if (cursiva) FontStyle.Italic else FontStyle.Normal, fontFamily = if (cursiva) Literata else Inter), color = p.texto2)
    }
}

/** Inserta texto en el cursor o envuelve la selección. */
private fun envolver(v: TextFieldValue, antes: String, despues: String): TextFieldValue {
    val ini = v.selection.min
    val fin = v.selection.max
    val sel = v.text.substring(ini, fin)
    val nuevo = v.text.substring(0, ini) + antes + sel + despues + v.text.substring(fin)
    val cursor = if (sel.isEmpty()) ini + antes.length else ini + antes.length + sel.length + despues.length
    return TextFieldValue(nuevo, TextRange(cursor))
}

/** Rangos del texto citados por avisos abiertos (para pintarlos en rojo). */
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

private class Resaltado(
    private val marcas: List<Marca>,
    private val avisos: List<IntRange>,
    private val p: Paleta,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val b = AnnotatedString.Builder(text)
        val n = text.length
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
        for (r in avisos) {
            if (r.last < n) b.addStyle(SpanStyle(background = p.rojo.copy(alpha = 0.25f)), r.first, r.last + 1)
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}
