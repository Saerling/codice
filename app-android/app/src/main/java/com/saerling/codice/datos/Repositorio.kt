package com.saerling.codice.datos

import com.saerling.codice.formato.MundoImportado
import com.saerling.codice.estilo.Dialogos
import com.saerling.codice.formato.Marcado
import com.saerling.codice.util.Json
import com.saerling.codice.util.Texto
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import com.saerling.codice.util.entero
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/** Un capítulo que llega de un archivo importado (Word, AO3, Markdown, texto). */
data class CapituloImportado(val titulo: String, val texto: String)

data class Version(val momento: Long, val palabras: Int, val nota: String)

/**
 * Un proyecto en disco:
 *   proyecto.json        estructura, mundo, hechos, avisos, metas, papelera
 *   escenas/<id>.md      el texto de cada escena
 *   imagenes/            fotos de fichas, portadas e imágenes de capítulos
 *   versiones/<id>/      instantáneas de cada escena
 *   papelera/            textos de escenas borradas (30 días)
 * Los .json y .md pasan por el Almacen, que los cifra si está activado.
 * No depende de Android (se puede probar en la JVM).
 */
class Repositorio(
    val base: File,
    private val alcance: CoroutineScope,
    private val almacen: Almacen = Almacen(),
    private val inicial: () -> Pair<Proyecto, Map<String, String>> = { Demo.crear() },
) {

    private val archivo = File(base, "proyecto.json")
    private val anterior = File(base, ANTERIOR)
    private val carpetaEscenas = File(base, "escenas")
    val carpetaImagenes = File(base, "imagenes")
    private val carpetaVersiones = File(base, "versiones")
    private val carpetaPapelera = File(base, "papelera")
    private var guardado: Job? = null
    private val cerrojo = Any()

    /** El proyecto está en disco pero no se puede leer: se muestra vacío y no se escribe nada encima. Ver [rescatar]. */
    @Volatile var ilegible = false
        private set
    /** Se leyó de la copia de la última vez que se abrió bien. */
    var recuperado = false
        private set

    // Va después de los campos de arriba: cargar() los usa.
    private val _proyecto = MutableStateFlow(cargar().let { if (it.pegadasDesde == 0L) it.copy(pegadasDesde = System.currentTimeMillis()) else it })
    val proyecto: StateFlow<Proyecto> = _proyecto.asStateFlow()
    val actual: Proyecto get() = _proyecto.value

    private fun cargar(): Proyecto {
        base.mkdirs()
        carpetaEscenas.mkdirs()
        if (archivo.exists()) {
            leerDe(archivo)?.let { p ->
                if (p.capitulos.isNotEmpty() || !anterior.exists()) renovarCopia()
                return purgarPapelera(p)
            }
        }
        // El archivo está dañado o se perdió: primero la copia, y si no, se avisa. Nunca el ejemplo encima de una novela.
        if (archivo.exists() || hayRestos(base)) {
            leerDe(anterior)?.let { p ->
                apartarDanado()
                recuperado = true
                return ponerAlDia(p).also { escribir(it) }
            }
            // Ni el archivo ni su copia: no se toca nada. La pantalla de ayuda ofrece qué hacer.
            ilegible = true
            return Proyecto(base.name, "", historias = listOf(Historia("h", "")), historiaActual = "h")
        }
        val (p0, textos) = inicial()
        val p = Serializacion.migrar(p0.copy(creado = System.currentTimeMillis()))
        textos.forEach { (id, t) -> almacen.escribir(File(carpetaEscenas, "$id.md"), t) }
        escribir(p)
        return p
    }

    private fun leerDe(f: File): Proyecto? = leerProyecto(f, almacen)

    /** Copia de un proyecto.json que se leyó bien, por si algún día el principal no se puede leer. */
    private fun renovarCopia() {
        runCatching {
            if (anterior.exists() && anterior.length() == archivo.length() && anterior.lastModified() >= archivo.lastModified()) return
            // Lo que hay puede ser justo lo dañado: eso no pisa la copia buena.
            if (leerDe(archivo) == null) return
            val tmp = File(base, "$ANTERIOR.tmp")
            archivo.copyTo(tmp, overwrite = true)
            if (!tmp.renameTo(anterior)) { tmp.copyTo(anterior, overwrite = true); tmp.delete() }
        }
    }

    /**
     * La copia puede tener horas o días; los textos están al día en su archivo. Cada escena toma la fecha y las palabras
     * de su texto (si no, sincronizar creería que lo de otro equipo es más nuevo), y las que falten vuelven.
     */
    private fun ponerAlDia(p: Proyecto): Proyecto {
        val caps = p.capitulos.map { c ->
            c.copy(escenas = c.escenas.map { e ->
                val f = File(carpetaEscenas, "${e.id}.md")
                // Se borró después de la copia: su texto está en la papelera del proyecto y nada más lo recuerda.
                if (!f.exists()) recuperarTexto(e.id)
                val t = almacen.leer(f)
                if (t == null || f.lastModified() <= e.modificada) e else e.copy(modificada = f.lastModified(), palabras = Texto.contarPalabras(t))
            })
        }
        return conEscenasSueltas(p.copy(capitulos = caps))
    }

    private fun apartarDanado() { if (archivo.exists()) runCatching { archivo.copyTo(File(base, "proyecto.dañado.${System.currentTimeMillis()}.json"), overwrite = true) } }

    /** Los textos que están en disco y no salen en la estructura (se perdió su sitio) van a un capítulo aparte. */
    private fun conEscenasSueltas(p: Proyecto): Proyecto {
        val conocidas = p.capitulos.flatMap { it.escenas }.map { it.id }.toSet()
        val sueltas = carpetaEscenas.listFiles { f -> f.extension == "md" }.orEmpty().filter { it.nameWithoutExtension !in conocidas }.sortedBy { it.lastModified() }.mapNotNull { f ->
            val t = almacen.leer(f)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val titulo = Marcado.textoPlano(t).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().split(' ').take(6).joinToString(" ").take(48)
            Escena(f.nameWithoutExtension, titulo.ifBlank { "Escena" }, EstadoEscena.BORRADOR, palabras = Texto.contarPalabras(t), modificada = f.lastModified())
        }
        if (sueltas.isEmpty()) return p
        val h = p.historia?.id.orEmpty()
        val ids = sueltas.map { it.id }.toSet()
        return p.copy(papelera = p.papelera.filterNot { it.tipo == "escena" && it.datos.texto("id") in ids }.map { sinEscenas(it, ids) }, capitulos = p.capitulos + Capitulo(Texto.nuevoId(), "Escenas recuperadas", historiaId = h, escenas = sueltas), ultimaEscenaId = p.ultimaEscenaId.ifBlank { sueltas.last().id })
    }

    /** Cuántas escenas hay en disco y cuántas se pueden leer (para la pantalla de ayuda). */
    fun escenasLegibles(): Pair<Int, Int> {
        val todas = carpetaEscenas.listFiles { f -> f.extension == "md" }.orEmpty()
        val textos = todas.map { almacen.leer(it) }
        // Las vacías no cuentan: no hay nada que rescatar en ellas.
        return textos.count { !it.isNullOrBlank() } to textos.count { it == null || it.isNotBlank() }
    }

    /** Rehace un proyecto ilegible con las escenas que sí se leen. El archivo dañado se queda aparte. */
    fun rescatar(titulo: String) {
        if (!ilegible) return
        apartarDanado()
        // Las que no se leen se apartan: dentro de escenas/ impedirían respaldar y sincronizar lo demás.
        carpetaEscenas.listFiles { f -> f.extension == "md" }.orEmpty().filter { almacen.leer(it) == null }.forEach { it.renameTo(File(carpetaEscenas, "${it.name}.ilegible-${System.currentTimeMillis()}")) }
        val h = Historia(Texto.nuevoId(), titulo)
        val p = conEscenasSueltas(Proyecto(base.name, titulo, rescatado = true, historias = listOf(h), historiaActual = h.id, creado = System.currentTimeMillis(), modificado = System.currentTimeMillis()))
        ilegible = false
        _proyecto.value = p
        escribir(p)
    }

    fun actualizar(cambio: (Proyecto) -> Proyecto) {
        _proyecto.update { p -> cambio(p.conCitasFijas()).conCitasFijas().let { it.copy(modificado = System.currentTimeMillis(), ejemplo = it.ejemplo && !esTuyo(p, it)) } }
        guardarPronto()
    }

    /** Un cambio en lo escrito, el mundo o los datos (no en los ajustes ni en dónde ibas) hace tuyo el proyecto de muestra. */
    private fun esTuyo(a: Proyecto, b: Proyecto) = a.titulo != b.titulo || a.genero != b.genero || a.resumen != b.resumen || a.portada != b.portada || a.colorPortada != b.colorPortada ||
        a.capitulos != b.capitulos || a.historias != b.historias || a.entidades != b.entidades || a.relaciones != b.relaciones || a.eventos != b.eventos || a.hechos != b.hechos || a.papelera != b.papelera

    /** Reemplaza el proyecto solo si sigue siendo [antes]; si alguien lo cambió entre medias, no toca nada. */
    fun reemplazarSi(antes: Proyecto, p: Proyecto): Boolean = _proyecto.compareAndSet(antes, p).also { if (it) guardarAhora() }

    /** Reemplaza el proyecto entero (sincronización, restaurar). */
    fun reemplazar(p: Proyecto) {
        _proyecto.value = p
        guardarAhora()
    }

    private fun guardarPronto() {
        guardado?.cancel()
        guardado = alcance.launch(Dispatchers.IO) {
            delay(400)
            escribir(_proyecto.value)
        }
    }

    fun guardarAhora() {
        guardado?.cancel()
        escribir(_proyecto.value)
    }

    private fun escribir(p: Proyecto) = synchronized(cerrojo) {
        if (ilegible) return@synchronized
        // Cada pocas horas, lo que había (que se escribió bien) pasa a ser la copia.
        if (archivo.exists() && System.currentTimeMillis() - anterior.lastModified() > 3 * 3600_000L) renovarCopia()
        almacen.escribir(archivo, Json.stringify(Serializacion.aMapa(p), bonito = true))
    }

    // ---------------- Texto de escenas ----------------

    fun texto(escenaId: String): String = almacen.leer(File(carpetaEscenas, "$escenaId.md")) ?: ""

    /** false si el archivo de la escena falta o no se puede leer (distinto de una escena vacía). */
    fun tieneTexto(escenaId: String): Boolean = almacen.leer(File(carpetaEscenas, "$escenaId.md")) != null

    fun escribirTextoCrudo(escenaId: String, texto: String) = File(carpetaEscenas, "$escenaId.md").let { apartarSiIlegible(it); almacen.escribir(it, texto) }

    /** Un texto que existe pero no se puede descifrar ahora no se pisa: se guarda aparte por si la clave vuelve. */
    private fun apartarSiIlegible(f: File) {
        if (f.exists() && almacen.leer(f) == null) f.copyTo(File(f.parentFile, "${f.name}.ilegible-${System.currentTimeMillis()}"), overwrite = true)
    }

    /** Las palabras que cada escena sumó hoy: borrarlas o deshacerlas las resta; quitar lo de otros días, no. */
    private val sumadas = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** Cuánto llevaba el día con cada texto ya visto: volver a uno (deshacer un borrado grande) no cuenta como escribirlo otra vez. */
    private val vistos = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Guarda el texto y suma al día de hoy las palabras nuevas; si lo escrito hoy se deshace o se borra, las resta. */
    fun guardarTexto(escenaId: String, texto: String, hoy: LocalDate = LocalDate.now()) {
        val f = File(carpetaEscenas, "$escenaId.md")
        val anterior = almacen.leer(f) ?: ""
        if (anterior == texto) return
        // Un editor que se cierra después de unir o borrar no vuelve a crear la parte que ya no está.
        if (actual.escena(escenaId) == null && actual.papelera.any { it.tipo == "escena" && it.datos.texto("id") == escenaId }) return
        apartarSiIlegible(f)
        versionAutomatica(escenaId, anterior)
        almacen.escribir(f, texto)
        val nuevas = Texto.contarPalabras(texto)
        val cambio = nuevas - Texto.contarPalabras(anterior)
        val dia = hoy.toString()
        val clave = "$dia/$escenaId"
        val deHoy = sumadas[clave] ?: 0
        fun huella(x: String) = "$clave/${x.length}/${x.hashCode()}"
        vistos[huella(anterior)] = deHoy
        val delta = vistos[huella(texto)]?.let { it - deHoy } ?: cambio.coerceAtLeast(-deHoy)
        sumadas[clave] = deHoy + delta
        actualizar { p ->
            p.copy(
                ultimaEscenaId = escenaId,
                palabrasPorDia = if (delta != 0) p.palabrasPorDia + (dia to ((p.palabrasPorDia[dia] ?: 0) + delta).coerceAtLeast(0)) else p.palabrasPorDia,
                capitulos = p.capitulos.map { c ->
                    c.copy(escenas = c.escenas.map { e -> if (e.id == escenaId) e.copy(palabras = nuevas, modificada = System.currentTimeMillis()) else e })
                },
            )
        }
    }

    /** Cambia el texto sin contarlo como escrito hoy (reemplazar en todo el libro). Los diálogos asignados a mano se conservan. */
    fun cambiarTexto(escenaId: String, nuevo: String) {
        val viejo = texto(escenaId)
        if (viejo == nuevo || !tieneTexto(escenaId)) return
        almacen.escribir(File(carpetaEscenas, "$escenaId.md"), nuevo)
        editarEscena(escenaId) { e -> e.copy(palabras = Texto.contarPalabras(nuevo), modificada = System.currentTimeMillis()) }
        trasladarDialogos(escenaId, viejo, nuevo)
    }

    /** Quién habla, asignado a mano, va con su línea cuando la línea cambia (reemplazar un nombre, por ejemplo). */
    fun trasladarDialogos(escenaId: String, viejo: String, nuevo: String) {
        val manuales = actual.escena(escenaId)?.dialogos.orEmpty()
        if (manuales.isEmpty()) return
        val a = viejo.split('\n'); val b = nuevo.split('\n')
        if (a.size != b.size) return
        val huellas = a.indices.filter { a[it] != b[it] }.associate { Dialogos.huella(a[it]) to Dialogos.huella(b[it]) }
        if (huellas.keys.none { it in manuales }) return
        // Si queda otra línea igual a la vieja, esa conserva a quien habla.
        val quedan = b.map { Dialogos.huella(it) }.toSet()
        editarEscena(escenaId) { e -> e.copy(dialogos = e.dialogos.filterKeys { it !in huellas || it in quedan } + e.dialogos.filterKeys { it in huellas }.mapKeys { huellas.getValue(it.key) }) }
    }

    fun abrirEscena(escenaId: String) = actualizar { p ->
        val h = p.historiaDe(escenaId)?.id ?: p.historiaActual
        p.copy(ultimaEscenaId = escenaId, historiaActual = h)
    }

    // ---------------- Versiones ----------------

    fun versiones(escenaId: String): List<Version> =
        File(carpetaVersiones, escenaId).listFiles { f -> f.extension == "md" }.orEmpty().mapNotNull { f ->
            val partes = f.nameWithoutExtension.split("_", limit = 2)
            val momento = partes[0].toLongOrNull() ?: return@mapNotNull null
            Version(momento, Texto.contarPalabras(almacen.leer(f) ?: ""), partes.getOrNull(1)?.replace('-', ' ').orEmpty())
        }.sortedByDescending { it.momento }

    fun textoVersion(escenaId: String, momento: Long): String =
        File(carpetaVersiones, escenaId).listFiles { f -> f.name.startsWith("${momento}") }?.firstOrNull()?.let { almacen.leer(it) } ?: ""

    /** Guarda una instantánea con nombre (la llama el autor). */
    fun guardarVersion(escenaId: String, nota: String = "", texto: String = texto(escenaId)) {
        if (texto.isBlank()) return
        val limpia = Texto.normalizar(nota).replace(Regex("[^a-z0-9ñ ]"), "").trim().replace(' ', '-').take(40)
        val nombre = if (limpia.isBlank()) "${System.currentTimeMillis()}.md" else "${System.currentTimeMillis()}_$limpia.md"
        almacen.escribir(File(File(carpetaVersiones, escenaId), nombre), texto)
        // Solo las 60 más recientes por escena.
        File(carpetaVersiones, escenaId).listFiles()?.sortedByDescending { it.name }?.drop(60)?.forEach { it.delete() }
    }

    fun restaurarVersion(escenaId: String, momento: Long) {
        val v = textoVersion(escenaId, momento)
        guardarVersion(escenaId, "antes de restaurar")
        guardarTexto(escenaId, v)
    }

    /** Cada 30 minutos de trabajo, si cambió bastante, se guarda sola una instantánea. */
    private fun versionAutomatica(escenaId: String, anterior: String) {
        if (anterior.isBlank()) return
        val ultima = File(carpetaVersiones, escenaId).listFiles()?.maxOfOrNull { it.name.substringBefore('_').substringBefore('.').toLongOrNull() ?: 0L } ?: 0L
        if (System.currentTimeMillis() - ultima > 30 * 60_000L) guardarVersion(escenaId, "", anterior)
    }

    // ---------------- Historias (canon y AU) ----------------

    fun nuevaHistoria(titulo: String, au: Boolean): String {
        val h = Historia(Texto.nuevoId(), titulo, au)
        val cap = Capitulo(Texto.nuevoId(), "Capítulo 1", historiaId = h.id, escenas = listOf(Escena(Texto.nuevoId(), "Escena 1")))
        escribirTextoCrudo(cap.escenas.first().id, "")
        actualizar { it.copy(historias = it.historias + h, capitulos = it.capitulos + cap, historiaActual = h.id) }
        return h.id
    }

    fun editarHistoria(id: String, cambio: (Historia) -> Historia) = actualizar { p ->
        p.copy(historias = p.historias.map { if (it.id == id) cambio(it) else it })
    }

    fun elegirHistoria(id: String) = actualizar { it.copy(historiaActual = id) }

    /** Devuelve el id en la papelera, para poder deshacerlo ([restaurar]). */
    fun eliminarHistoria(id: String): String? {
        val p = actual
        if (p.historias.size <= 1) return null
        val h = p.historias.firstOrNull { it.id == id } ?: return null
        val el = Texto.nuevoId()
        val caps = p.capitulosDe(id)
        caps.flatMap { it.escenas }.forEach { moverTextoAPapelera(it.id) }
        val datos = Serializacion.historia(h) + mapOf("capitulos" to caps.map { Serializacion.capitulo(it) }, "indice" to p.historias.indexOf(h), "avisos" to avisosDe(p, caps.flatMap { it.escenas }))
        actualizar { pr ->
            pr.copy(
                historias = pr.historias.filter { it.id != id },
                capitulos = pr.capitulos.filter { it !in caps },
                historiaActual = if (pr.historiaActual == id) pr.historias.first { it.id != id }.id else pr.historiaActual,
                papelera = pr.papelera + ElementoPapelera(el, "historia", h.titulo, datos, System.currentTimeMillis()),
            )
        }
        return el
    }

    /** Los avisos de lo que se borra, para que vuelvan con ello. */
    private fun avisosDe(p: Proyecto, escenas: List<Escena>): Any? {
        val ids = escenas.map { it.id }.toSet()
        return Serializacion.aMapa(p.copy(avisos = p.avisos.filter { it.escenaId in ids }))["avisos"]
    }

    // ---------------- Manuscrito ----------------

    fun nuevoCapitulo(titulo: String = "Capítulo nuevo", historiaId: String = actual.historia?.id.orEmpty()): String {
        val id = Texto.nuevoId()
        val parte = actual.capitulosDe(historiaId).lastOrNull()?.parte ?: ""
        actualizar { it.copy(capitulos = it.capitulos + Capitulo(id, titulo, parte, historiaId = historiaId)) }
        return id
    }

    fun nuevaEscena(capituloId: String, titulo: String = "Escena nueva"): String {
        val id = Texto.nuevoId()
        actualizar { p ->
            p.copy(capitulos = p.capitulos.map { c -> if (c.id == capituloId) c.copy(escenas = c.escenas + Escena(id, titulo, EstadoEscena.IDEA)) else c })
        }
        escribirTextoCrudo(id, "")
        return id
    }

    fun editarEscena(escenaId: String, cambio: (Escena) -> Escena) = actualizar { p ->
        p.copy(capitulos = p.capitulos.map { c -> c.copy(escenas = c.escenas.map { if (it.id == escenaId) cambio(it) else it }) })
    }

    fun renombrarCapitulo(capituloId: String, titulo: String) = editarCapitulo(capituloId) { it.copy(titulo = titulo) }

    fun editarCapitulo(capituloId: String, cambio: (Capitulo) -> Capitulo) = actualizar { p ->
        p.copy(capitulos = p.capitulos.map { if (it.id == capituloId) cambio(it) else it })
    }

    /** Mueve una escena arriba (-1) o abajo (+1); puede saltar al capítulo vecino. */
    fun moverEscena(escenaId: String, delta: Int) = actualizar { p ->
        val plano = p.capitulos.flatMap { c -> c.escenas.map { c.id to it } }.toMutableList()
        val i = plano.indexOfFirst { it.second.id == escenaId }
        val j = i + delta
        if (i < 0) return@actualizar p
        if (j < 0 || j >= plano.size) return@actualizar p
        val (capI, escI) = plano[i]
        val (capJ, escJ) = plano[j]
        if (capI == capJ) {
            plano[i] = capI to escJ
            plano[j] = capJ to escI
        } else {
            plano[i] = capJ to escI // cambia de capítulo, conserva el orden
        }
        p.copy(capitulos = p.capitulos.map { c -> c.copy(escenas = plano.filter { it.first == c.id }.map { it.second }) })
    }

    /** Lleva una escena a cualquier capítulo y posición (arrastrar y soltar). */
    fun moverEscenaA(escenaId: String, capituloId: String, indice: Int) = actualizar { p ->
        val e = p.escena(escenaId) ?: return@actualizar p
        val sin = p.capitulos.map { c -> c.copy(escenas = c.escenas.filter { it.id != escenaId }) }
        p.copy(capitulos = sin.map { c ->
            if (c.id == capituloId) c.copy(escenas = c.escenas.toMutableList().apply { add(indice.coerceIn(0, size), e) }) else c
        })
    }

    /** Reordena los capítulos de una historia según la lista de ids. */
    fun reordenarCapitulos(ids: List<String>) = actualizar { p ->
        val porId = p.capitulos.associateBy { it.id }
        val movidos = ids.mapNotNull { porId[it] }
        val resto = p.capitulos.filter { it.id !in ids }
        // Se conservan los capítulos de otras historias en su sitio relativo.
        val primero = p.capitulos.indexOfFirst { it.id in ids }.coerceAtLeast(0)
        val antes = resto.take(p.capitulos.take(primero).count { it.id !in ids })
        p.copy(capitulos = antes + movidos + resto.drop(antes.size))
    }

    /** Devuelve el id en la papelera, para poder deshacerlo ([restaurar]). */
    fun eliminarCapitulo(capituloId: String): String? {
        val p = actual
        val i = p.capitulos.indexOfFirst { it.id == capituloId }.takeIf { it >= 0 } ?: return null
        val el = Texto.nuevoId()
        val c = p.capitulos[i]
        c.escenas.forEach { moverTextoAPapelera(it.id) }
        actualizar { pr ->
            pr.copy(
                capitulos = pr.capitulos.filter { it.id != capituloId },
                avisos = pr.avisos.filter { a -> c.escenas.none { it.id == a.escenaId } },
                papelera = pr.papelera + ElementoPapelera(el, "capitulo", c.titulo, Serializacion.capitulo(c) + mapOf("indice" to i, "avisos" to avisosDe(p, c.escenas)), System.currentTimeMillis()),
            )
        }
        return el
    }

    /**
     * Junta las partes de un capítulo en una hoja nueva, separadas por «* * *». Las partes van a la papelera (30 días),
     * sus versiones pasan a la hoja y todo lo que apuntaba a ellas apunta a la hoja. La hoja estrena id para que un
     * equipo que aún las tenga separadas no la pise. Devuelve el id de la hoja, o null si no se tocó nada.
     */
    fun unirCapitulo(capituloId: String): String? {
        val antes = actual
        val c = antes.capitulos.firstOrNull { it.id == capituloId } ?: return null
        if (c.escenas.size < 2) return null
        // Si alguna parte no se puede leer, no se toca nada.
        if (c.escenas.any { !tieneTexto(it.id) }) return null
        val textos = c.escenas.map { texto(it.id) }
        val hoja = Texto.nuevoId()
        val junto = StringBuilder()
        val notas = mutableListOf<NotaMargen>()
        c.escenas.forEachIndexed { i, e ->
            val t = textos[i].trim('\n')
            val quitado = textos[i].length - textos[i].trimStart('\n').length
            if (t.isNotBlank() && junto.isNotEmpty()) junto.append("\n\n* * *\n\n")
            val base = junto.length
            notas += e.notas.map { it.copy(pos = base + (it.pos - quitado).coerceAtLeast(0)) }
            if (t.isNotBlank()) junto.append(t)
        }
        val entero = junto.toString()
        escribirTextoCrudo(hoja, entero)
        File(carpetaVersiones, hoja).mkdirs()
        c.escenas.forEachIndexed { i, e ->
            File(carpetaVersiones, e.id).listFiles()?.forEach { it.copyTo(File(File(carpetaVersiones, hoja), it.name), overwrite = true) }
            guardarVersion(hoja, "antes de unir ${i + 1}", textos[i])
        }
        val ids = c.escenas.map { it.id }.toSet()
        val momento = System.currentTimeMillis()
        c.escenas.forEach { moverTextoAPapelera(it.id) }
        fun a(x: String) = if (x in ids) hoja else x
        val unida = c.escenas.first().copy(
            id = hoja, titulo = c.titulo, estado = c.escenas.minOf { it.estado }, pov = c.escenas.firstOrNull { it.pov.isNotBlank() }?.pov.orEmpty(),
            sinopsis = c.escenas.map { it.sinopsis }.filter { it.isNotBlank() }.joinToString(" "),
            palabras = Texto.contarPalabras(entero), modificada = momento,
            notas = notas, dialogos = c.escenas.fold(emptyMap()) { m, e -> m + e.dialogos },
        )
        actualizar { p ->
            p.copy(
                capitulos = p.capitulos.map { if (it.id == capituloId) it.copy(escenas = listOf(unida)) else it },
                avisos = p.avisos.map { av -> av.copy(escenaId = a(av.escenaId), citas = av.citas.map { if (it.startsWith("@")) "@" + a(it.drop(1)) else it }) },
                hechos = p.hechos.map { it.copy(escenaId = a(it.escenaId)) },
                eventos = p.eventos.map { it.copy(escenaId = a(it.escenaId)) },
                entidades = p.entidades.map { en -> en.copy(origen = a(en.origen), secciones = en.secciones.map { s -> s.copy(campos = s.campos.map { it.copy(escenaId = a(it.escenaId)) }) }) },
                relaciones = p.relaciones.map { it.copy(escena = a(it.escena)) },
                ultimaEscenaId = a(p.ultimaEscenaId),
                papelera = p.papelera + c.escenas.mapIndexed { i, e ->
                    ElementoPapelera(Texto.nuevoId(), "escena", e.titulo, Serializacion.escena(e) + mapOf("capituloId" to capituloId, "indice" to i, "unida" to e.modificada.toString(), "destino" to hoja), momento)
                },
            )
        }
        guardarAhora()
        unionReciente = Union(antes, capituloId, hoja, textos, entero, notas)
        return hoja
    }

    private class Union(val antes: Proyecto, val capituloId: String, val hoja: String, val textos: List<String>, val entero: String, val notas: List<NotaMargen>)
    private var unionReciente: Union? = null

    /** Solo mientras la hoja unida siga tal cual: así separar no se lleva nada escrito después. */
    fun sePuedeDesunir(capituloId: String): Boolean {
        val u = unionReciente?.takeIf { it.capituloId == capituloId } ?: return false
        val e = actual.capitulos.firstOrNull { it.id == capituloId }?.escenas?.singleOrNull() ?: return false
        return e.id == u.hoja && e.notas == u.notas && texto(u.hoja) == u.entero
    }

    /** Devuelve las partes (con id nuevo, para que sincronizar no las vuelva a quitar) y todo lo que apuntaba a ellas. */
    fun desunirCapitulo(capituloId: String): Boolean {
        if (!sePuedeDesunir(capituloId)) return false
        val u = unionReciente ?: return false
        val viejas = u.antes.capitulos.first { it.id == capituloId }.escenas
        val nuevo = viejas.associate { it.id to Texto.nuevoId() }
        val momento = System.currentTimeMillis()
        val partes = viejas.mapIndexed { i, e ->
            val id = nuevo.getValue(e.id)
            escribirTextoCrudo(id, u.textos[i])
            File(carpetaVersiones, e.id).listFiles()?.forEach { File(carpetaVersiones, id).mkdirs(); it.copyTo(File(File(carpetaVersiones, id), it.name), overwrite = true) }
            e.copy(id = id, modificada = momento)
        }
        moverTextoAPapelera(u.hoja)
        val primera = partes.first().id
        fun volver(ahora: String, antes: String?) = if (ahora != u.hoja) ahora else antes?.let { nuevo[it] } ?: primera
        actualizar { p ->
            val avisos = u.antes.avisos.associateBy { it.id }
            val hechos = u.antes.hechos.associateBy { it.id }
            val eventos = u.antes.eventos.associateBy { it.id }
            val relaciones = u.antes.relaciones.associateBy { it.id }
            val entidades = u.antes.entidades.associateBy { it.id }
            p.copy(
                capitulos = p.capitulos.map { if (it.id == capituloId) it.copy(escenas = partes) else it },
                avisos = p.avisos.map { av -> av.copy(escenaId = volver(av.escenaId, avisos[av.id]?.escenaId), citas = (avisos[av.id]?.citas ?: av.citas).map { c -> if (c.startsWith("@")) "@" + (nuevo[c.drop(1)] ?: c.drop(1)) else c }) },
                hechos = p.hechos.map { it.copy(escenaId = volver(it.escenaId, hechos[it.id]?.escenaId)) },
                eventos = p.eventos.map { it.copy(escenaId = volver(it.escenaId, eventos[it.id]?.escenaId)) },
                entidades = p.entidades.map { en ->
                    val v = entidades[en.id]
                    en.copy(
                        origen = volver(en.origen, v?.origen),
                        secciones = en.secciones.map { s -> s.copy(campos = s.campos.map { f -> f.copy(escenaId = volver(f.escenaId, v?.secciones?.flatMap { it.campos }?.firstOrNull { it.etiqueta == f.etiqueta }?.escenaId)) }) },
                    )
                },
                relaciones = p.relaciones.map { it.copy(escena = volver(it.escena, relaciones[it.id]?.escena)) },
                ultimaEscenaId = volver(p.ultimaEscenaId, u.antes.ultimaEscenaId),
                // Quedan como rastro para que sincronizar no las traiga otra vez; en la Papelera no salen: su texto ya volvió.
                papelera = p.papelera.filterNot { it.tipo == "escena" && it.datos.texto("id") in nuevo.keys && it.datos.texto("unida").isNotEmpty() } +
                    viejas.map { ElementoPapelera(Texto.nuevoId(), "escena", it.titulo, Serializacion.escena(it) + mapOf("capituloId" to capituloId, "indice" to 0, "unida" to it.modificada.toString(), "destino" to nuevo.getValue(it.id), "rastro" to true), momento) } +
                    ElementoPapelera(Texto.nuevoId(), "escena", u.antes.capitulos.first { it.id == capituloId }.titulo, Serializacion.escena(p.escena(u.hoja) ?: partes.first().copy(id = u.hoja)) + mapOf("capituloId" to capituloId, "indice" to 0, "unida" to (p.escena(u.hoja)?.modificada ?: momento).toString(), "destino" to primera, "rastro" to true), momento),
            )
        }
        guardarAhora()
        unionReciente = null
        return true
    }

    /** El texto entero de un capítulo nuevo o vacío: la hoja en la que se escribe. */
    fun hojaDeCapitulo(capituloId: String): String =
        actual.capitulos.firstOrNull { it.id == capituloId }?.escenas?.firstOrNull()?.id
            ?: nuevaEscena(capituloId, actual.capitulos.firstOrNull { it.id == capituloId }?.titulo.orEmpty())

    /** Devuelve el id en la papelera, para poder deshacerlo ([restaurar]). */
    fun eliminarEscena(escenaId: String): String? {
        val p = actual
        val c = p.capituloDe(escenaId) ?: return null
        val e = p.escena(escenaId) ?: return null
        val el = Texto.nuevoId()
        moverTextoAPapelera(escenaId)
        val datos = Serializacion.escena(e) + mapOf("capituloId" to c.id, "indice" to c.escenas.indexOf(e), "avisos" to avisosDe(p, listOf(e)))
        actualizar { pr ->
            pr.copy(
                capitulos = pr.capitulos.map { cap -> cap.copy(escenas = cap.escenas.filter { it.id != escenaId }) },
                avisos = pr.avisos.filter { it.escenaId != escenaId },
                papelera = pr.papelera + ElementoPapelera(el, "escena", e.titulo, datos, System.currentTimeMillis()),
            )
        }
        return el
    }

    /** Diálogos: huella de la línea → personaje (o vacío para «narración / nadie»). */
    fun asignarDialogo(escenaId: String, huella: String, entidadId: String?) = editarEscena(escenaId) { e ->
        e.copy(dialogos = if (entidadId == null) e.dialogos - huella else e.dialogos + (huella to entidadId))
    }

    // ---------------- Importar ----------------

    /** Cada capítulo importado se parte en escenas por sus cortes (* * *). Devuelve las palabras importadas. */
    fun importarCapitulos(historiaId: String, lista: List<CapituloImportado>): Int {
        var palabras = 0
        val nuevos = lista.map { ci ->
            val trozos = ci.texto.split(Regex("\\n\\s*(\\* \\* \\*|\\*\\*\\*|⁂|#)\\s*\\n")).map { it.trim('\n') }.filter { it.isNotBlank() }.ifEmpty { listOf("") }
            val escenas = trozos.mapIndexed { i, t ->
                val id = Texto.nuevoId()
                escribirTextoCrudo(id, t)
                val n = Texto.contarPalabras(t)
                palabras += n
                Escena(id, if (trozos.size == 1) ci.titulo else "${ci.titulo} · ${i + 1}", EstadoEscena.BORRADOR, palabras = n, modificada = System.currentTimeMillis())
            }
            Capitulo(Texto.nuevoId(), ci.titulo, historiaId = historiaId, escenas = escenas)
        }
        actualizar { p -> p.copy(capitulos = p.capitulos + nuevos, palabrasImportadas = p.palabrasImportadas + palabras) }
        return palabras
    }

    /**
     * Mete en el mundo lo leído de un archivo. Nada se pisa: lo nuevo entra (como propuesta si se pide)
     * y a lo que ya existe solo se le añade, en un apartado con el nombre del archivo.
     * Devuelve (fichas nuevas, fichas completadas).
     */
    fun importarMundo(mundo: MundoImportado, propuesta: Boolean, archivo: String, deMusa: Boolean = false): Pair<Int, Int> {
        var nuevas = 0
        var completadas = 0
        actualizar { p ->
            var pr = p
            nuevas = 0; completadas = 0
            for (f in mundo.fichas) {
                val campos = f.campos.map { CampoFicha(it.first, it.second) }
                // Los documentos y notas no son la cosa que nombran: nunca reciben sus datos.
                val buscado = Texto.normalizar(f.nombre).trim()
                val vieja = pr.entidades.firstOrNull { e ->
                    e.tipo != TipoEntidad.DOCUMENTO && e.tipo != TipoEntidad.NOTA && e.nombres.any { Texto.normalizar(it).trim() == buscado }
                }
                // Lo que escribe la Musa nunca cambia una ficha que ya aprobaste.
                if (deMusa && vieja != null && !vieja.propuesta) continue
                if (vieja == null) {
                    nuevas++
                    pr = pr.copy(entidades = pr.entidades + Entidad(
                        Texto.nuevoId(), f.nombre, f.tipo, f.descripcion, reglas = f.reglas, propuesta = propuesta,
                        secciones = if (campos.isEmpty()) emptyList() else listOf(Seccion("Datos", campos)), modificada = System.currentTimeMillis(),
                    ))
                } else {
                    val tiene = vieja.secciones.flatMap { it.campos }.map { Texto.normalizar(it.etiqueta + "|" + it.valor) }.toSet()
                    var mas = campos.filter { Texto.normalizar(it.etiqueta + "|" + it.valor) !in tiene }
                    val desc = f.descripcion.trim()
                    val repetida = desc.isEmpty() || Texto.normalizar(vieja.descripcion).contains(Texto.normalizar(desc)) ||
                        vieja.secciones.any { s -> s.campos.any { Texto.normalizar(it.valor) == Texto.normalizar(desc) } }
                    if (!repetida && vieja.descripcion.isNotBlank()) mas = mas + CampoFicha("Nota", desc)
                    val reglas = (vieja.reglas + f.reglas).distinctBy { Texto.normalizar(it) }
                    val ponerDesc = !repetida && vieja.descripcion.isBlank()
                    // Si tú subes la ficha de algo que solo estaba propuesto, queda aprobada.
                    val aprobar = vieja.propuesta && !propuesta
                    if (mas.isEmpty() && !ponerDesc && reglas.size == vieja.reglas.size && !aprobar) continue
                    completadas++
                    val nueva = vieja.copy(
                        descripcion = if (ponerDesc) desc else vieja.descripcion, reglas = reglas, propuesta = vieja.propuesta && propuesta,
                        secciones = if (mas.isEmpty()) vieja.secciones else vieja.secciones + Seccion("De $archivo", mas),
                        modificada = System.currentTimeMillis(),
                    )
                    pr = pr.copy(entidades = pr.entidades.map { if (it.id == vieja.id) nueva else it })
                }
            }
            var orden = pr.eventos.maxOfOrNull { it.orden } ?: 0.0
            val hay = pr.eventos.map { Texto.normalizar(it.titulo) }.toSet()
            pr.copy(eventos = pr.eventos + mundo.eventos.filter { Texto.normalizar(it.first) !in hay }.map { Evento(Texto.nuevoId(), it.first, it.second, ++orden, deMusa = deMusa) })
        }
        return nuevas to completadas
    }

    /** El texto de un archivo tal cual, para que nada se pierda al ordenarlo. */
    fun guardarDocumento(nombre: String, texto: String) {
        if (actual.entidades.any { it.tipo == TipoEntidad.DOCUMENTO && it.nombre == nombre && it.descripcion == texto }) return
        guardarEntidad(Entidad(Texto.nuevoId(), nombre, TipoEntidad.DOCUMENTO, texto))
    }

    /** La primera foto de una ficha es su retrato; las demás van a su galería. */
    fun ponerFoto(entidadId: String, bytes: ByteArray) {
        val e = actual.entidad(entidadId) ?: return
        val ruta = guardarImagen(bytes)
        guardarEntidad((if (e.imagen.isBlank()) e.copy(imagen = ruta) else e.copy(galeria = e.galeria + ruta)).copy(propuesta = false))
    }

    // ---------------- Imágenes ----------------

    /** Guarda una imagen dentro del proyecto y devuelve su ruta relativa (imagenes/x.jpg). */
    fun guardarImagen(bytes: ByteArray, extension: String = "jpg"): String {
        carpetaImagenes.mkdirs()
        val nombre = "${Texto.nuevoId()}.$extension"
        File(carpetaImagenes, nombre).writeBytes(bytes)
        return "imagenes/$nombre"
    }

    fun archivo(rutaRelativa: String): File = File(base, rutaRelativa)

    // ---------------- Mundo ----------------

    fun guardarEntidad(e: Entidad) = actualizar { p ->
        val m = e.copy(modificada = System.currentTimeMillis())
        if (p.entidades.any { it.id == e.id }) p.copy(entidades = p.entidades.map { if (it.id == e.id) m else it })
        else p.copy(entidades = p.entidades + m)
    }

    fun eliminarEntidad(id: String) {
        val p = actual
        val e = p.entidad(id) ?: return
        if (e.propuesta) { // las propuestas de la Musa se descartan sin pasar por la papelera
            actualizar { pr -> pr.copy(entidades = pr.entidades.filter { it.id != id }, hechos = pr.hechos.filter { it.entidadId != id }) }
            return
        }
        val datos = Serializacion.entidad(e) + mapOf(
            "hechos" to Serializacion.aMapa(p.copy(hechos = p.hechos.filter { it.entidadId == id }))["hechos"],
            "relaciones" to Serializacion.aMapa(p.copy(relaciones = p.relacionesDe(id)))["relaciones"],
            "indice" to p.entidades.indexOf(e), "hijos" to p.entidades.filter { it.padreId == id }.joinToString(",") { it.id },
        )
        actualizar { pr ->
            pr.copy(
                entidades = pr.entidades.filter { it.id != id }.map { if (it.padreId == id) it.copy(padreId = e.padreId) else it },
                hechos = pr.hechos.filter { it.entidadId != id },
                relaciones = pr.relaciones.filter { it.a != id && it.b != id },
                papelera = pr.papelera + ElementoPapelera(Texto.nuevoId(), "entidad", e.nombre, datos, System.currentTimeMillis()),
            )
        }
    }

    /** Una ficha recién creada en la que no se puso nada no se queda en el mundo. No pasa por la papelera: no había nada. */
    fun descartarSiVacia(id: String) {
        val p = actual
        val e = p.entidad(id) ?: return
        val vacia = (e.nombre.isBlank() || e.nombre == "Sin nombre") && e.alias.isEmpty() && e.descripcion.isBlank() && e.imagen.isBlank() && e.galeria.isEmpty() && e.rol.isBlank() &&
            e.reglas.all { it.isBlank() } && e.estatura <= 0 && e.canciones.isEmpty() && e.secciones.all { s -> s.campos.all { it.valor.isBlank() } } &&
            p.relaciones.none { it.a == id || it.b == id } && p.hechos.none { it.entidadId == id } && p.entidades.none { it.padreId == id }
        if (vacia) actualizar { pr -> pr.copy(entidades = pr.entidades.filter { it.id != id }) }
    }

    /** Reordena a mano las fichas (arrastrar): las de la lista quedan en ese orden. */
    fun reordenarEntidades(ids: List<String>) = actualizar { p ->
        val porId = p.entidades.associateBy { it.id }
        val ordenadas = ids.mapNotNull { porId[it] }
        val cola = ArrayDeque(ordenadas)
        p.copy(entidades = p.entidades.map { if (it.id in ids) cola.removeFirst() else it })
    }

    fun aceptarPropuesta(id: String) = actualizar { p ->
        p.copy(entidades = p.entidades.map { if (it.id == id) it.copy(propuesta = false) else it })
    }

    fun estadoHecho(id: String, estado: EstadoHecho) = actualizar { p ->
        p.copy(hechos = p.hechos.map { if (it.id == id) it.copy(estado = estado) else it })
    }

    fun nuevoHecho(entidadId: String, texto: String) = actualizar { p ->
        p.copy(hechos = p.hechos + Hecho(Texto.nuevoId(), entidadId, texto, estado = EstadoHecho.CONFIRMADO, deMusa = false))
    }

    /** Pasa un hecho a un campo de la ficha (con su cita). */
    fun hechoAFicha(hechoId: String, seccion: String, etiqueta: String) = actualizar { p ->
        val h = p.hechos.firstOrNull { it.id == hechoId } ?: return@actualizar p
        val e = p.entidad(h.entidadId) ?: return@actualizar p
        val campo = CampoFicha(etiqueta, h.texto, h.cita, h.escenaId)
        val secciones = if (e.secciones.any { it.titulo == seccion }) e.secciones.map { s -> if (s.titulo == seccion) s.copy(campos = s.campos + campo) else s }
        else e.secciones + Seccion(seccion, listOf(campo))
        p.copy(
            entidades = p.entidades.map { if (it.id == e.id) it.copy(secciones = secciones, modificada = System.currentTimeMillis()) else it },
            hechos = p.hechos.map { if (it.id == hechoId) it.copy(estado = EstadoHecho.CONFIRMADO) else it },
        )
    }

    /** Palabras que entraron pegadas desde otra app (ver el certificado de autoría). */
    fun sumarPegadas(palabras: Int) = actualizar { it.copy(palabrasPegadas = it.palabrasPegadas + palabras) }

    /** «Maestro de» de A hacia B pasa a ser de B hacia A. */
    fun voltearRelacion(id: String) = actualizar { p -> p.copy(relaciones = p.relaciones.map { if (it.id == id) it.copy(a = it.b, b = it.a) else it }) }

    fun guardarRelacion(r: Relacion) = actualizar { p ->
        if (p.relaciones.any { it.id == r.id }) p.copy(relaciones = p.relaciones.map { if (it.id == r.id) r else it }) else p.copy(relaciones = p.relaciones + r)
    }

    fun eliminarRelacion(id: String) = actualizar { p -> p.copy(relaciones = p.relaciones.filter { it.id != id }) }

    /** Guarda dónde quedó una ficha en el mapa de relaciones. */
    fun ponerEnMapa(id: String, s: Sitio) = actualizar { p -> p.copy(mapa = p.mapa + (id to s)) }

    fun nuevoTipoVinculo(t: String) = actualizar { p -> if (t.isBlank() || t in p.tiposDeVinculo()) p else p.copy(tiposVinculo = p.tiposVinculo + t.trim()) }

    fun guardarPlantilla(pl: Plantilla) = actualizar { p ->
        if (p.plantillas.any { it.id == pl.id }) p.copy(plantillas = p.plantillas.map { if (it.id == pl.id) pl else it }) else p.copy(plantillas = p.plantillas + pl)
    }

    fun eliminarPlantilla(id: String) = actualizar { p -> p.copy(plantillas = p.plantillas.filter { it.id != id }) }

    fun nuevoTipoPropio(nombre: String, plural: String): String {
        val t = TipoPropio(Texto.nuevoId(), nombre.trim(), plural.trim().ifBlank { nombre.trim() })
        actualizar { it.copy(tiposPropios = it.tiposPropios + t) }
        return t.id
    }

    fun renombrarTipoPropio(id: String, nombre: String, plural: String) = actualizar { p ->
        p.copy(tiposPropios = p.tiposPropios.map { if (it.id == id) it.copy(nombre = nombre.trim(), plural = plural.trim().ifBlank { nombre.trim() }) else it })
    }

    fun eliminarTipoPropio(id: String) = actualizar { p ->
        p.copy(tiposPropios = p.tiposPropios.filter { it.id != id }, entidades = p.entidades.map { if (it.tipoPropio == id) it.copy(tipo = TipoEntidad.NOTA, tipoPropio = "") else it })
    }

    // ---------------- Línea de tiempo ----------------

    fun nuevoEvento(titulo: String, momento: String, escenaId: String = "") = actualizar { p ->
        val orden = (p.eventos.maxOfOrNull { it.orden } ?: 0.0) + 1
        p.copy(eventos = p.eventos + Evento(Texto.nuevoId(), titulo, momento, orden, escenaId))
    }

    fun guardarEvento(ev: Evento) = actualizar { p ->
        if (p.eventos.any { it.id == ev.id }) p.copy(eventos = p.eventos.map { if (it.id == ev.id) ev else it })
        else p.copy(eventos = p.eventos + ev.copy(orden = (p.eventos.maxOfOrNull { it.orden } ?: 0.0) + 1))
    }

    fun moverEvento(id: String, delta: Int) = actualizar { p ->
        val l = p.eventos.sortedBy { it.orden }.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= l.size) return@actualizar p
        val a = l[i]; val b = l[j]
        l[i] = a.copy(orden = b.orden); l[j] = b.copy(orden = a.orden)
        p.copy(eventos = l)
    }

    fun reordenarEventos(ids: List<String>) = actualizar { p ->
        // Los de la lista (que puede estar filtrada) se reparten entre los puestos que ya ocupaban: los demás no se mueven.
        val porId = p.eventos.associateBy { it.id }
        val cola = ArrayDeque(ids.mapNotNull { porId[it] })
        val movidos = cola.map { it.id }.toSet()
        val pos = p.eventos.sortedBy { it.orden }.map { if (it.id in movidos) cola.removeFirst().id else it.id }.withIndex().associate { it.value to it.index.toDouble() }
        p.copy(eventos = p.eventos.map { it.copy(orden = pos.getValue(it.id)) })
    }

    fun eliminarEvento(id: String) {
        val ev = actual.eventos.firstOrNull { it.id == id } ?: return
        actualizar { p ->
            p.copy(
                eventos = p.eventos.filter { it.id != id },
                papelera = p.papelera + ElementoPapelera(Texto.nuevoId(), "evento", ev.titulo, Serializacion.evento(ev) + mapOf("indice" to p.eventos.indexOf(ev)), System.currentTimeMillis()),
            )
        }
    }

    // ---------------- Avisos ----------------

    fun resolverAviso(id: String) = actualizar { p -> p.copy(avisos = p.avisos.map { if (it.id == id) it.copy(resuelto = true) else it }) }

    /** "Es intencional": el hecho nuevo pasa al canon y no se vuelve a avisar. */
    fun avisoIntencional(id: String) = actualizar { p ->
        val a = p.avisos.firstOrNull { it.id == id } ?: return@actualizar p
        val hecho = p.hechos.firstOrNull { it.escenaId == a.escenaId && a.hecho.isNotBlank() && Texto.normalizar(it.texto) == Texto.normalizar(a.hecho) }
        p.copy(
            avisos = p.avisos.map { if (it.id == id) it.copy(resuelto = true) else it },
            hechos = if (hecho != null) p.hechos.map { if (it.id == hecho.id) it.copy(estado = EstadoHecho.INTENCIONAL) else it } else p.hechos,
        )
    }

    // ---------------- Retos ----------------

    fun guardarReto(r: Reto) = actualizar { p ->
        if (p.retos.any { it.id == r.id }) p.copy(retos = p.retos.map { if (it.id == r.id) r else it }) else p.copy(retos = p.retos + r)
    }

    fun eliminarReto(id: String) = actualizar { p -> p.copy(retos = p.retos.filter { it.id != id }) }

    // ---------------- Papelera (30 días) ----------------

    private fun moverTextoAPapelera(escenaId: String) {
        val f = File(carpetaEscenas, "$escenaId.md")
        if (f.exists()) {
            carpetaPapelera.mkdirs()
            f.copyTo(File(carpetaPapelera, f.name), overwrite = true)
            f.delete()
        }
    }

    private fun recuperarTexto(escenaId: String) {
        val f = File(carpetaPapelera, "$escenaId.md")
        if (f.exists()) {
            f.copyTo(File(carpetaEscenas, f.name), overwrite = true)
            f.delete()
        }
    }

    fun restaurar(elementoId: String) {
        val el = actual.papelera.firstOrNull { it.id == elementoId } ?: return
        val d = el.datos
        val avisos = Serializacion.desdeMapa(mapOf("avisos" to d["avisos"])).avisos
        actualizar { p0 ->
            val p = p0.copy(papelera = p0.papelera.filter { it.id != elementoId }, avisos = p0.avisos + avisos.filter { x -> p0.avisos.none { it.id == x.id } })
            when (el.tipo) {
                "escena" -> {
                    val e = Serializacion.escenaDe(d)
                    recuperarTexto(e.id)
                    val capId = d.texto("capituloId")
                    val destino = p.capitulos.firstOrNull { it.id == capId } ?: p.capitulosDe(p.historia?.id.orEmpty()).firstOrNull()
                    if (destino == null) {
                        p.copy(capitulos = p.capitulos + Capitulo(Texto.nuevoId(), "Recuperado", historiaId = p.historia?.id.orEmpty(), escenas = listOf(e)))
                    } else {
                        p.copy(capitulos = p.capitulos.map { c ->
                            if (c.id == destino.id) c.copy(escenas = c.escenas.toMutableList().apply { add(d.entero("indice").coerceIn(0, size), e) }) else c
                        })
                    }
                }
                "capitulo" -> {
                    val c = Serializacion.capituloDe(d)
                    c.escenas.forEach { recuperarTexto(it.id) }
                    val c2 = if (p.historias.any { it.id == c.historiaId }) c else c.copy(historiaId = p.historia?.id.orEmpty())
                    p.copy(capitulos = p.capitulos.toMutableList().apply { add(d.entero("indice").coerceIn(0, size), c2) })
                }
                "historia" -> {
                    val h = Serializacion.historiaDe(d)
                    val caps = d.objetos("capitulos").map { Serializacion.capituloDe(it) }
                    caps.flatMap { it.escenas }.forEach { recuperarTexto(it.id) }
                    p.copy(historias = p.historias.toMutableList().apply { add(d.entero("indice", size).coerceIn(0, size), h) }, capitulos = p.capitulos + caps)
                }
                "entidad" -> {
                    val e = Serializacion.entidadDe(d)
                    val extra = Serializacion.desdeMapa(mapOf("hechos" to d["hechos"], "relaciones" to d["relaciones"]))
                    val vivos = p.entidades.map { it.id }.toSet() + e.id
                    p.copy(
                        // Vuelve a su puesto y con lo que colgaba de ella.
                        entidades = d.texto("hijos").split(',').let { hijos -> p.entidades.map { if (it.id in hijos && it.padreId == e.padreId) it.copy(padreId = e.id) else it } }.toMutableList().apply { add(d.entero("indice", size).coerceIn(0, size), e) },
                        hechos = p.hechos + extra.hechos,
                        relaciones = p.relaciones + extra.relaciones.filter { it.a in vivos && it.b in vivos },
                    )
                }
                "evento" -> p.copy(eventos = p.eventos.toMutableList().apply { add(d.entero("indice", size).coerceIn(0, size), Serializacion.eventoDe(d)) })
                else -> p
            }
        }
    }

    fun eliminarDefinitivo(elementoId: String) {
        val el = actual.papelera.firstOrNull { it.id == elementoId } ?: return
        idsDeEscenas(el).forEach { File(carpetaPapelera, "$it.md").delete() }
        actualizar { p -> p.copy(papelera = p.papelera.filter { it.id != elementoId }) }
    }

    fun vaciarPapelera() {
        actual.papelera.forEach { el -> idsDeEscenas(el).forEach { File(carpetaPapelera, "$it.md").delete() } }
        actualizar { p -> p.copy(papelera = p.papelera.filter { it.rastro }) }
    }

    /** El capítulo o la historia de la papelera, sin las escenas que ya volvieron: si no, al restaurarlo saldrían dos veces. */
    private fun sinEscenas(el: ElementoPapelera, ids: Set<String>): ElementoPapelera {
        fun cap(c: Map<String, Any?>) = c + ("escenas" to c.objetos("escenas").filterNot { it.texto("id") in ids })
        return when (el.tipo) {
            "capitulo" -> el.copy(datos = cap(el.datos))
            "historia" -> el.copy(datos = el.datos + ("capitulos" to el.datos.objetos("capitulos").map { cap(it) }))
            else -> el
        }
    }

    private fun idsDeEscenas(el: ElementoPapelera): List<String> = when (el.tipo) {
        "escena" -> listOf(el.datos.texto("id"))
        "capitulo" -> el.datos.objetos("escenas").map { it.texto("id") }
        "historia" -> el.datos.objetos("capitulos").flatMap { c -> c.objetos("escenas").map { it.texto("id") } }
        else -> emptyList()
    }

    private fun purgarPapelera(p: Proyecto): Proyecto {
        val limite = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val viejos = p.papelera.filter { it.borrado < limite }
        if (viejos.isEmpty()) return p
        viejos.forEach { el -> idsDeEscenas(el).forEach { File(carpetaPapelera, "$it.md").delete() } }
        return p.copy(papelera = p.papelera - viejos.toSet())
    }

    // ---------------- Ajustes y proyecto ----------------

    fun ajustes(cambio: (Ajustes) -> Ajustes) = actualizar { it.copy(ajustes = cambio(it.ajustes)) }

    fun datosProyecto(titulo: String, genero: String, resumen: String, autor: String = actual.autor) =
        actualizar { it.copy(titulo = titulo, genero = genero, resumen = resumen, autor = autor) }

    /** Borra el ejemplo y deja un proyecto vacío con un capítulo y una escena. */
    fun empezarDeCero(titulo: String) {
        carpetaEscenas.listFiles()?.forEach { it.delete() }
        val (p, textos) = Biblioteca.proyectoVacio(titulo)
        textos.forEach { (id, t) -> escribirTextoCrudo(id, t) }
        _proyecto.value = p.copy(ajustes = actual.ajustes)
        guardarAhora()
    }

    /** Todo el manuscrito de una historia como un solo Markdown. */
    fun exportarMarkdown(historiaId: String = actual.historia?.id.orEmpty()): String = buildString {
        val p = actual
        append("# ").append(p.historias.firstOrNull { it.id == historiaId }?.titulo ?: p.titulo).append("\n\n")
        var parte = ""
        p.capitulosDe(historiaId).forEachIndexed { i, c ->
            if (c.parte.isNotBlank() && c.parte != parte) {
                parte = c.parte
                append("## ").append(parte).append("\n\n")
            }
            append("### ").append(i + 1).append(". ").append(c.titulo).append("\n\n")
            c.escenas.forEachIndexed { j, e ->
                if (j > 0) append("\n* * *\n\n")
                append(texto(e.id).trim()).append("\n")
            }
            append("\n")
        }
    }

    companion object {
        /** Copia del proyecto de la última vez que se abrió bien. No viaja en respaldos ni en la sincronización. */
        const val ANTERIOR = "proyecto.anterior.json"

        /** null si no es un proyecto entero: un JSON válido pero vacío tampoco vale. */
        fun leerProyecto(f: File, almacen: Almacen): Proyecto? = runCatching {
            @Suppress("UNCHECKED_CAST")
            val m = Json.parse(almacen.leer(f)!!) as Map<String, Any?>
            require("id" in m && "capitulos" in m)
            Serializacion.desdeMapa(m)
        }.getOrNull()

        /** Sin proyecto.json, pero con su copia o con textos: sigue siendo un proyecto. */
        fun hayRestos(dir: File): Boolean = File(dir, ANTERIOR).exists() || File(dir, "escenas").listFiles { f -> ".md" in f.name }.orEmpty().isNotEmpty()
    }
}
