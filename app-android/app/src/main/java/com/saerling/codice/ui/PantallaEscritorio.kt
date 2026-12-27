package com.saerling.codice.ui

import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.codice.datos.TipoAviso
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Inicio: arriba la portada, que solo se ve al entrar a la app; justo debajo, el escritorio de siempre. */
@Composable
fun PantallaEscritorio(nav: Navegador) {
    val a = app()
    val pr by a.repo.proyecto.collectAsState()
    val paginas = rememberPagerState(initialPage = if (nav.portada) 0 else 1) { 2 }
    LaunchedEffect(nav.portada) { val a0 = if (nav.portada) 0 else 1; if (paginas.targetPage != a0) paginas.animateScrollToPage(a0, animationSpec = spring(0.85f, 300f)) }
    LaunchedEffect(paginas) { snapshotFlow { paginas.settledPage }.drop(1).collect { nav.portada = it == 0 } }
    // La luz se sosiega al bajar de la portada y se enciende al volver.
    LaunchedEffect(paginas) { snapshotFlow { paginas.currentPage + paginas.currentPageOffsetFraction }.collect { luzCalma = it.coerceIn(0f, 1f) } }
    DisposableEffect(Unit) { onDispose { luzCalma = 1f } }
    VerticalPager(paginas, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i -> if (i == 0) PantallaPortada(pr, Modifier.sinFoco()) else Escritorio(nav) }
}

@Composable
private fun Escritorio(nav: Navegador) {
    val a = app()
    val p = nord
    val pr by a.repo.proyecto.collectAsState()
    val tarea by a.musa.tarea.collectAsState()
    val hoy = LocalDate.now()
    val fecha = hoy.format(DateTimeFormatter.ofPattern("EEEE · d MMM", Locale.forLanguageTag(com.saerling.codice.util.Idioma.codigo))).replaceFirstChar { it.uppercase() }
    val hora = java.time.LocalTime.now().hour
    val saludo = when (hora) { in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" }

    val cabecera: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(fecha, style = Tipo.pequeno, color = p.tenue, traducir = false)
                Text(saludo, style = Tipo.titulo, color = p.texto, modifier = Modifier.padding(top = 2.dp))
            }
            BotonIcono(Iconos.carpeta, t("Proyectos")) { nav.ir(Ruta.Biblioteca) }
            Spacer(Modifier.width(8.dp))
            BotonIcono(Iconos.ajustes, t("Ajustes")) { nav.ir(Ruta.Ajustes) }
        }
    }
    val proyecto: @Composable () -> Unit = {
        // Proyecto actual
        Tarjeta(relleno = PaddingValues(12.dp), alPulsar = { nav.raiz(Ruta.Manuscrito) }) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                if (pr.portada.isNotBlank()) ImagenArchivo(a.repo.archivo(pr.portada), Modifier.width(76.dp).height(108.dp).clip(RoundedCornerShape(12.dp)), lado = 300)
                else if (ES_PC) Libro(pr.titulo, lomoDe(a.repo.base.name, pr.colorPortada), 76.dp, 108.dp)
                else Portada(pr.titulo, Modifier.width(76.dp).height(108.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text(pr.genero.ifBlank { "Novela" }, style = Tipo.diminuto, color = p.tenue)
                    TextoPropio(pr.titulo, style = Tipo.subtitulo, color = p.texto, modifier = Modifier.padding(vertical = 3.dp))
                    if (pr.historias.size > 1) TextoPropio((if (pr.historia?.au == true) "AU · " else "") + pr.historia?.titulo.orEmpty(), style = Tipo.diminuto, color = p.acento)
                    if (pr.ejemplo) Chip("proyecto de ejemplo")
                    Spacer(Modifier.weight(1f))
                    val frac = pr.palabrasTotales.toFloat() / pr.ajustes.metaProyecto.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        Text("${miles(pr.palabrasTotales)} / ${miles(pr.ajustes.metaProyecto)} palabras", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.weight(1f))
                        Text("${(frac * 100).toInt()} %", style = Tipo.diminuto, color = p.texto)
                    }
                    Barra(frac)
                }
            }
        }
    }
    val pista: @Composable () -> Unit = {
        // Pista adaptativa: cambia según cómo va el día.
        val hoyPalabras = pr.palabrasHoy()
        val meta = pr.ajustes.metaDiaria
        val pista = when {
            hoyPalabras == 0 && pr.racha() > 0 -> "Aún no escribes hoy: unas líneas bastan para no romper la racha de ${pr.racha()} días."
            hoyPalabras == 0 -> "Hoy es buen día para empezar una racha."
            hoyPalabras < meta -> "Te faltan ${meta - hoyPalabras} palabras para tu meta de hoy."
            else -> "Meta cumplida. Lo que escribas ahora es extra."
        }
        Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.chispa, null, tint = p.acento, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(8.dp))
            Text(pista, style = Tipo.pequeno, color = p.texto2)
        }
        pr.retos.firstOrNull { it.activo() && it.palabraDelDia }?.let {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Text("${t("Palabra de hoy")}: «${palabraDelDia(ctx)}»", style = Tipo.pequeno, color = p.acento, traducir = false, modifier = Modifier.padding(horizontal = 2.dp))
        }
    }
    val continuar: @Composable () -> Unit = {
        // Continuar
        val ultima = pr.escena(pr.ultimaEscenaId) ?: pr.escenasOrdenadas().firstOrNull()?.third
        if (ultima != null) {
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(p.lleno)
                    .clickable { nav.ir(Ruta.Editor(ultima.id)) }.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.pluma, null, tint = p.sobreLleno, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Continuar", style = Tipo.fuerte, color = p.sobreLleno)
                    Text("${t(etiquetaEscena(pr.codigo(ultima.id)))} · ${ultima.titulo}", style = Tipo.diminuto, color = p.sobreLleno, traducir = false)
                }
                Icon(Iconos.derecha, null, tint = p.sobreLleno, modifier = Modifier.size(20.dp))
            }
        }
    }
    val metaYRacha: @Composable () -> Unit = {
        // Meta de hoy y racha
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tarjeta(Modifier.fillMaxHeight(), alPulsar = { nav.ir(Ruta.Progreso) }) {
                val hoyPal = pr.palabrasHoy()
                Anillo(hoyPal.toFloat() / pr.ajustes.metaDiaria.coerceAtLeast(1), 100.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$hoyPal", style = Tipo.subtitulo, color = p.texto)
                        Text("de ${pr.ajustes.metaDiaria}", style = Tipo.diminuto, color = p.tenue)
                    }
                }
                Text("hoy", style = Tipo.diminuto, color = p.tenue, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
            }
            Tarjeta(Modifier.weight(1f).fillMaxHeight(), alPulsar = { nav.ir(Ruta.Progreso) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.llama, null, tint = p.naranja, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${pr.racha()} días", style = Tipo.subtitulo, color = p.texto)
                    Spacer(Modifier.width(6.dp))
                    Text("de racha", style = Tipo.diminuto, color = p.tenue)
                }
                Spacer(Modifier.height(8.dp))
                Semana(pr.palabrasPorDia, hoy)
                Spacer(Modifier.height(8.dp))
                val semana = (0..6).sumOf { pr.palabrasPorDia[hoy.minusDays(it.toLong()).toString()] ?: 0 }
                Text("${miles(semana)} palabras esta semana", style = Tipo.diminuto, color = p.tenue)
            }
        }
    }
    val musa: @Composable () -> Unit = {
        if (!pr.ajustes.iaApagada) {
        // Lo que hizo la Musa
        val abiertos = pr.avisosAbiertos
        val continuidad = abiertos.count { it.tipo == TipoAviso.DUDA || it.tipo == TipoAviso.CONTRADICCION || it.tipo == TipoAviso.HUECO }
        val propuestas = pr.entidades.count { it.propuesta }
        val sinopsis = pr.escenasOrdenadas().count { it.third.sinopsisMusa }
        Tarjeta(relleno = PaddingValues(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Orbe(18.dp, pensando = tarea != null)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(if (tarea != null) "La Musa está trabajando" else "La Musa", style = Tipo.fuerte, color = p.texto)
                    Text(tarea ?: "Lee tus escenas cuando el celular está cargando", style = Tipo.pequeno, color = p.tenue)
                }
            }
            Spacer(Modifier.height(4.dp))
            FilaMusa(Iconos.alerta, p.amarillo, if (continuidad == 1) "1 aviso de continuidad" else "$continuidad avisos de continuidad") { nav.raiz(Ruta.Manuscrito) }
            FilaMusa(Iconos.mas, p.acento, if (propuestas == 1) "1 cosa nueva para tu mundo" else "$propuestas cosas nuevas para tu mundo") { nav.raiz(Ruta.Mundo) }
            if (!ES_PC || sinopsis > 0) FilaMusa(Iconos.lineas, p.verde, "$sinopsis sinopsis escritas por la Musa") { nav.raiz(Ruta.Manuscrito) }
        }
        }
    }

    // En el PC la Musa dice lo que encontró, y cada línea lleva a ese punto.
    val musaDice: @Composable () -> Unit = {
        if (!pr.ajustes.iaApagada) {
            val avisos = pr.avisosAbiertos.filter { pr.escena(it.escenaId) != null }.sortedBy { it.tipo.ordinal }
            val ficha = pr.entidades.firstOrNull { it.propuesta }
            val nuevas = pr.entidades.count { it.propuesta }
            val sinopsis = pr.escenasOrdenadas().count { it.third.sinopsisMusa }
            Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Orbe(20.dp, pensando = tarea != null)
                    Spacer(Modifier.width(10.dp))
                    Text(if (tarea != null) "La Musa está trabajando" else if (avisos.isEmpty() && ficha == null) "La Musa" else "La Musa notó", style = Tipo.fuerte, color = p.texto)
                }
                Spacer(Modifier.height(4.dp))
                tarea?.let { Text(it, style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(vertical = 4.dp)) }
                avisos.take(2).forEach { x -> FilaDice(Iconos.alerta, p.amarillo, x.mensaje) { abrirFragmento(a.repo, nav, x.escenaId, x.citas.firstOrNull().orEmpty()) } }
                if (ficha != null) FilaDice(Iconos.mas, p.acento, t("«{}»: ¿ficha nueva?").replace("{}", ficha.nombre)) { nav.raiz(Ruta.Mundo); nav.ir(Ruta.Ficha(ficha.id)) }
                val mas = (avisos.size - 2).coerceAtLeast(0) + (nuevas - 1).coerceAtLeast(0)
                if (mas > 0) FilaDice(Iconos.puntos, p.texto2, if (mas == 1) t("Y 1 cosa más") else t("Y {} cosas más").replace("{}", "$mas")) { if (avisos.size > 2) nav.raiz(Ruta.Musa) else nav.raiz(Ruta.Mundo) }
                if (sinopsis > 0) FilaDice(Iconos.lineas, p.verde, if (sinopsis == 1) t("1 sinopsis escrita por la Musa") else t("{} sinopsis escritas por la Musa").replace("{}", "$sinopsis")) { nav.raiz(Ruta.Manuscrito) }
                if (tarea == null && avisos.isEmpty() && ficha == null && sinopsis == 0) Text("Sin avisos por ahora. Lee tus capítulos con el PC enchufado y Códice abierto.", style = Tipo.pequeno, color = p.texto2, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            }
        }
    }

    if (enPc()) {
        val ultima = pr.escena(pr.ultimaEscenaId) ?: pr.escenasOrdenadas().firstOrNull()?.third
        val cap = ultima?.let { pr.capituloDe(it.id) }
        val hoyPal = pr.palabrasHoy()
        val meta = pr.ajustes.metaDiaria.coerceAtLeast(1)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna(maximo = 1200.dp).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(fecha, style = Tipo.pequeno, color = p.tenue, traducir = false)
                    Row {
                        Text(saludo, style = Tipo.titulo, color = p.texto)
                        if (pr.autor.isNotBlank()) TextoPropio(", " + pr.autor, style = Tipo.titulo, color = p.tenue, maxLines = 1)
                    }
                }
                Row(
                    Modifier.toque { Pc.saltar = true }.width(280.dp).height(48.dp).clip(CircleShape).background(p.tarjeta).padding(start = 18.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Iconos.buscar, null, tint = p.texto, modifier = Modifier.size(18.dp))
                    Text("Buscar o saltar a…", style = Tipo.cuerpo, color = p.texto, maxLines = 1, modifier = Modifier.weight(1f))
                    Tecla("Ctrl K", color = p.texto2)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pildora(Iconos.pluma, miles(hoyPal), t(if (hoyPal == 1) "palabra hoy" else "palabras hoy"))
                val capitulos = pr.capitulosDe(pr.historia?.id.orEmpty()).size
                val gente = pr.personajes().size
                Pildora(Iconos.llama, "${pr.racha()}", t(if (pr.racha() == 1) "día seguido" else "días seguidos"))
                Pildora(Iconos.libro, "$capitulos", t(if (capitulos == 1) "capítulo" else "capítulos"))
                Pildora(Iconos.persona, "$gente", t(if (gente == 1) "personaje" else "personajes"))
            }
            pista()
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1.6f)) {
                    if (ultima != null) TarjetaLuz(Modifier.fillMaxWidth().height(380.dp)) {
                        Column(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp)) {
                            Text(cuantos(ultima.palabras, "palabra", "palabras"), style = Tipo.diminuto, color = CREMA.copy(alpha = 0.75f), traducir = false)
                            TextoPropio(cap?.titulo ?: ultima.titulo, style = Tipo.titulo, color = CREMA, maxLines = 2, modifier = Modifier.padding(vertical = 8.dp))
                            val final = remember(ultima.id, pr.modificado) { com.saerling.codice.formato.Marcado.textoPlano(a.repo.texto(ultima.id).takeLast(700).substringAfter('\n')) }
                            Box(Modifier.weight(1f).fillMaxWidth(0.8f).clipToBounds()) {
                                TextoPropio(final, style = Tipo.prosa, color = CREMA.copy(alpha = 0.92f))
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(
                                Modifier.clip(CircleShape).background(CREMA).clickable { nav.ir(Ruta.Editor(ultima.id)) }.padding(horizontal = 22.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Iconos.pluma, null, tint = NOCHE_LUZ, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(9.dp))
                                Text("Seguir escribiendo", style = Tipo.fuerte, color = NOCHE_LUZ)
                            }
                        }
                    } else Tarjeta(Modifier.fillMaxWidth()) {
                        Text("Tu novela empieza aquí", style = Tipo.titulo, color = p.texto)
                        Text("Crea el primer capítulo y empieza a escribir.", style = Tipo.cuerpo, color = p.texto2, modifier = Modifier.padding(vertical = 10.dp))
                        Boton("Nuevo capítulo", principal = true, icono = Iconos.mas) { crearCapitulo(a, nav) }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tarjeta(Modifier.fillMaxWidth(), alPulsar = { nav.ir(Ruta.Progreso) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Anillo(hoyPal.toFloat() / meta, 72.dp) { Text("${(hoyPal * 100 / meta).coerceAtMost(999)} %", style = Tipo.diminuto, color = p.texto, traducir = false) }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(if (hoyPal < meta) "${t("Te faltan")} ${meta - hoyPal}" else t("Meta cumplida"), style = Tipo.subtitulo, color = p.texto, traducir = false)
                                Text("${t("Meta de hoy")}: $meta", style = Tipo.pequeno, color = p.tenue, traducir = false)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        DiasDeLaSemana(pr.palabrasPorDia, hoy)
                    }
                    musaDice()
                }
            }
            EstanteGrande(nav)
        }
    } else Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).columna().padding(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        cabecera(); proyecto(); pista(); continuar(); metaYRacha(); musa()
    }
}

@Composable
private fun FilaMusa(icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, texto: String, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(icono, color, 36.dp)
        Spacer(Modifier.width(10.dp))
        Text(texto, style = Tipo.cuerpo, color = p.texto, modifier = Modifier.weight(1f))
        Icon(Iconos.derecha, null, tint = p.tenue, modifier = Modifier.size(15.dp))
    }
}

/** Una línea de la Musa, con sus palabras completas (hasta dos renglones). */
@Composable
private fun FilaDice(icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, texto: String, alPulsar: () -> Unit) {
    val p = nord
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        CuadroIcono(icono, color, 32.dp)
        Spacer(Modifier.width(10.dp))
        TextoPropio(texto, style = Tipo.cuerpo, color = p.texto, maxLines = 2, modifier = Modifier.weight(1f))
        Icon(Iconos.derecha, null, tint = p.texto2, modifier = Modifier.padding(horizontal = 6.dp).size(15.dp))
    }
}

/** La semana en siete puntos: lleno si escribiste, con aro el día de hoy. */
@Composable
private fun Semana(dias: Map<String, Int>, hoy: LocalDate) {
    val p = nord
    val lunes = hoy.minusDays((hoy.dayOfWeek.value - 1).toLong())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { i, letra ->
            val d = lunes.plusDays(i.toLong())
            val escrito = (dias[d.toString()] ?: 0) > 0
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(if (escrito) p.lleno else p.control)
                    .then(if (d == hoy && !escrito) Modifier.border(1.5.dp, p.texto, CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Text(letra, style = Tipo.diminuto, color = if (escrito) p.sobreLleno else p.tenue, traducir = false) }
        }
    }
}

/** Portada generada: el círculo rúnico de siempre, en tinta sobre la luz del tema. */
@Composable
fun Portada(titulo: String, modifier: Modifier) {
    val p = nord
    Box(modifier.clip(RoundedCornerShape(12.dp)).luz(0f)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.38f)
            val r = size.width * 0.29f
            val trazo = 1.4.dp.toPx()
            drawCircle(p.texto, r, c, style = Stroke(trazo))
            drawCircle(p.texto, r * 0.27f, c)
            for (k in 0 until 8) {
                val ang = Math.toRadians(k * 45.0)
                val v = Offset(Math.cos(ang).toFloat(), Math.sin(ang).toFloat())
                drawLine(p.texto, c + v * (r * 1.12f), c + v * (r * 1.4f), trazo)
            }
        }
        TextoPropio(titulo, style = Tipo.pestana.copy(lineHeight = 20.sp), color = p.texto, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp), maxLines = 2)
    }
}

fun miles(n: Int): String = "%,d".format(Locale.forLanguageTag("es-CO"), n).replace(',', ' ').replace('.', ' ')

/** "E3.2" -> "Cap. 3 · Esc. 2" */
fun etiquetaEscena(codigo: String): String {
    val partes = codigo.removePrefix("E").split('.')
    return if (partes.size == 2) "Cap. ${partes[0]} · Esc. ${partes[1]}" else codigo
}
