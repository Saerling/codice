package com.saerling.codice.datos

import com.saerling.codice.util.Json
import com.saerling.codice.util.Texto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ResumenProyecto(
    val id: String,
    val titulo: String,
    val palabras: Int,
    val historias: Int,
    val portada: File?,
    val modificado: Long,
    val ejemplo: Boolean,
    val borrado: Long = 0,
    /** Está en el equipo pero no se pudo leer. */
    val ilegible: Boolean = false,
    val genero: String = "",
    val color: Int = 0,
    val creado: Long = 0,
)

/**
 * Todos los proyectos del dispositivo: files/proyectos/<id>/.
 * Cada proyecto es un mundo con una o varias historias (canon y AU).
 * Los borrados van a files/papelera_proyectos/<id>__<momento>/ durante 30 días.
 */
class Biblioteca(private val raiz: File, private val alcance: CoroutineScope, val almacen: Almacen) {

    val carpeta = File(raiz, "proyectos")
    val carpetaPapelera = File(raiz, "papelera_proyectos")
    private val archivoUltimo = File(raiz, "ultimo_proyecto.txt")

    /** Cuántas veces se cambió de proyecto desde que arrancó la app. */
    var aperturas = 0
        private set

    private val _actual = MutableStateFlow(abrirInicial())
    val actual: StateFlow<Repositorio> = _actual.asStateFlow()
    val repo: Repositorio get() = _actual.value

    private val _version = MutableStateFlow(0)
    /** Sube cada vez que cambia la lista de proyectos (para refrescar pantallas). */
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun abrirInicial(): Repositorio {
        carpeta.mkdirs()
        // v0.1 guardaba un solo proyecto en files/proyecto/.
        val viejo = File(raiz, "proyecto")
        if (viejo.isDirectory && File(viejo, "proyecto.json").exists()) {
            val id = runCatching { idDe(viejo) }.getOrNull() ?: Texto.nuevoId()
            viejo.renameTo(File(carpeta, id))
        }
        purgarPapelera()
        // Restos de un respaldo que se cortó: van sin cifrar.
        raiz.listFiles { f -> f.name.startsWith("respaldo") && f.name.endsWith(".tmp") }?.forEach { it.delete() }
        raiz.listFiles { f -> f.isDirectory && f.name.startsWith("importando_") }?.forEach { it.deleteRecursively() }
        val ultimo = archivoUltimo.takeIf { it.exists() }?.readText()?.trim().orEmpty()
        val dir = File(carpeta, ultimo).takeIf { ultimo.isNotBlank() && esProyecto(it) }
            ?: carpeta.listFiles { f -> esProyecto(f) }?.maxByOrNull { it.lastModified() }
        if (dir != null) return Repositorio(dir, alcance, almacen)
        // Primera vez: proyecto de ejemplo (la bienvenida deja elegir otra cosa).
        val id = Texto.nuevoId()
        archivoUltimo.writeText(id)
        return Repositorio(File(carpeta, id), alcance, almacen) { Demo.crear().let { (p, t) -> p.copy(id = id) to t } }
    }

    private fun esProyecto(dir: File) = File(dir, "proyecto.json").exists() || Repositorio.hayRestos(dir)

    private fun abrirRepo(r: Repositorio) { aperturas++; _actual.value = r; _version.value++ }

    private fun idDe(dir: File): String? {
        val txt = almacen.leer(File(dir, "proyecto.json")) ?: return null
        @Suppress("UNCHECKED_CAST")
        return ((Json.parse(txt) as? Map<String, Any?>)?.get("id") as? String)?.takeIf { idValido(it) }
    }

    fun lista(): List<ResumenProyecto> =
        carpeta.listFiles { f -> esProyecto(f) }.orEmpty().map { resumen(it) ?: ilegible(it) }.sortedByDescending { it.modificado }

    private fun ilegible(dir: File) = ResumenProyecto(dir.name, "Proyecto que no se pudo leer", 0, 0, null, File(dir, "proyecto.json").lastModified(), false, ilegible = true)

    private fun resumen(dir: File, borrado: Long = 0): ResumenProyecto? = runCatching {
        val p = if (dir == repo.base) repo.actual.also { check(!repo.ilegible) } else {
            Repositorio.leerProyecto(File(dir, "proyecto.json"), almacen)!!
        }
        ResumenProyecto(
            id = dir.name.substringBefore("__"), titulo = p.titulo, palabras = p.palabrasTotales, historias = p.historias.size,
            portada = p.portada.takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.exists() },
            modificado = maxOf(p.modificado, File(dir, "proyecto.json").lastModified()), ejemplo = p.ejemplo, borrado = borrado,
            genero = p.genero, color = p.colorPortada, creado = p.creado,
        )
    }.getOrNull()

    fun abrir(id: String) {
        if (repo.base.name == id) return
        val dir = File(carpeta, id)
        if (!esProyecto(dir)) return
        repo.guardarAhora()
        archivoUltimo.writeText(id)
        abrirRepo(Repositorio(dir, alcance, almacen))
    }

    /** Vuelve a leer del disco el proyecto abierto (reintentar uno que no se pudo leer). */
    fun reabrir() {
        repo.guardarAhora()
        abrirRepo(Repositorio(repo.base, alcance, almacen))
    }

    /** Cambia un proyecto cualquiera, esté abierto o no (título, portada, color). */
    fun editar(id: String, cambio: (Repositorio) -> Unit) {
        if (repo.base.name == id) { cambio(repo); repo.guardarAhora() } else {
            val dir = File(carpeta, id)
            if (!esProyecto(dir)) return
            val r = Repositorio(dir, alcance, almacen)
            if (r.ilegible) return
            cambio(r)
            r.guardarAhora()
        }
        _version.value++
    }

    fun crear(titulo: String, abrirlo: Boolean = true, genero: String = "", color: Int = 0): String {
        val (p, textos) = proyectoVacio(titulo).let { (p0, t) -> p0.copy(genero = genero, colorPortada = color) to t }
        Repositorio(File(carpeta, p.id), alcance, almacen) { p to textos }.guardarAhora()
        if (abrirlo) abrir(p.id) else _version.value++
        return p.id
    }

    fun crearEjemplo(): String {
        val id = Texto.nuevoId()
        Repositorio(File(carpeta, id), alcance, almacen) { Demo.crear().let { (p, t) -> p.copy(id = id) to t } }.guardarAhora()
        abrir(id)
        return id
    }

    /** Va a la papelera de proyectos. Si era el abierto, se abre otro (o uno nuevo). Devuelve cómo deshacerlo. */
    fun eliminar(id: String): () -> Unit {
        val dir = File(carpeta, id)
        if (!dir.exists()) return {}
        var relleno: String? = null
        val abierto = repo.base.name == id
        if (abierto) repo.guardarAhora()
        carpetaPapelera.mkdirs()
        val borrado = File(carpetaPapelera, "${id}__${System.currentTimeMillis()}")
        dir.renameTo(borrado)
        if (abierto) {
            val otro = lista().firstOrNull { !it.ilegible }?.id
            if (otro != null) {
                archivoUltimo.writeText(otro)
                abrirRepo(Repositorio(File(carpeta, otro), alcance, almacen))
            } else {
                val (p, t) = proyectoVacio("Mi historia")
                archivoUltimo.writeText(p.id)
                relleno = p.id
                abrirRepo(Repositorio(File(carpeta, p.id), alcance, almacen) { p to t })
            }
        }
        _version.value++
        return {
            if (borrado.exists() && !dir.exists() && borrado.renameTo(dir)) {
                val vacio = relleno?.takeIf { it == repo.base.name && repo.actual.palabrasTotales == 0 && repo.actual.entidades.isEmpty() && repo.actual.capitulos.size <= 1 }
                if (abierto) abrir(id)
                // El proyecto en blanco que se puso en su lugar ya no hace falta.
                if (vacio != null && abierto) File(carpeta, vacio).deleteRecursively()
                _version.value++
            }
        }
    }

    fun papelera(): List<ResumenProyecto> =
        carpetaPapelera.listFiles().orEmpty().map { d ->
            val momento = d.name.substringAfter("__").toLongOrNull() ?: 0L
            resumen(d, momento) ?: ilegible(d).copy(id = d.name.substringBefore("__"), borrado = momento)
        }.sortedByDescending { it.borrado }

    fun restaurarProyecto(id: String) {
        val d = carpetaPapelera.listFiles().orEmpty().firstOrNull { it.name.substringBefore("__") == id } ?: return
        val destino = File(carpeta, id).let { if (it.exists()) File(carpeta, Texto.nuevoId()) else it }
        d.renameTo(destino)
        _version.value++
    }

    fun eliminarDefinitivo(id: String) {
        carpetaPapelera.listFiles().orEmpty().filter { it.name.substringBefore("__") == id }.forEach { it.deleteRecursively() }
        _version.value++
    }

    private fun purgarPapelera() {
        val limite = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        // Uno que no se puede leer no se borra solo: puede que mañana sí se lea.
        carpetaPapelera.listFiles().orEmpty().filter { (it.name.substringAfter("__").toLongOrNull() ?: 0L) < limite && Repositorio.leerProyecto(File(it, "proyecto.json"), almacen) != null }.forEach { it.deleteRecursively() }
    }

    // ---------------- Respaldos .codice (ZIP en claro, portable) ----------------

    fun exportarRespaldo(id: String = repo.base.name, salida: OutputStream) {
        val dir = File(carpeta, id)
        if (dir == repo.base) repo.guardarAhora()
        // Primero entero aparte: si algo no se puede leer, no se toca el respaldo que ya hubiera en el destino.
        val tmp = File.createTempFile("respaldo", ".tmp", raiz)
        try { escribirRespaldo(dir, tmp.outputStream().buffered()); tmp.inputStream().use { it.copyTo(salida) }; salida.flush() } finally { tmp.delete() }
    }

    /** Hay proyectos que no se pueden leer: copiar solo los demás taparía una copia que quizá sí los tiene. */
    class CopiaIncompleta(val titulos: List<String>) : Exception(titulos.joinToString())

    /** Todos los proyectos en un solo archivo: un .codice con un .codice por proyecto. Todos o ninguno. Devuelve cuántos. */
    fun exportarTodo(salida: OutputStream): Int {
        var n = 0
        val todos = lista()
        if (todos.isEmpty() || todos.any { it.ilegible }) throw CopiaIncompleta(todos.filter { it.ilegible }.map { it.titulo })
        ZipOutputStream(salida).use { zip ->
            zip.putNextEntry(ZipEntry("codice.txt")); zip.write("Copia de todos los proyectos de Códice · formato 2\n".toByteArray()); zip.closeEntry()
            for (r in todos) {
                zip.putNextEntry(ZipEntry("${r.id}.codice"))
                exportarRespaldo(r.id, object : java.io.FilterOutputStream(zip) { override fun close() = Unit; override fun write(b: ByteArray, o: Int, l: Int) = zip.write(b, o, l) })
                zip.closeEntry()
                n++
            }
        }
        return n
    }

    private fun escribirRespaldo(dir: File, salida: OutputStream) {
        ZipOutputStream(salida).use { zip ->
            zip.putNextEntry(ZipEntry("codice.txt"))
            zip.write("Respaldo de Códice · formato 2\n".toByteArray())
            zip.closeEntry()
            dir.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") && it.name != Repositorio.ANTERIOR }.forEach { f ->
                val rel = f.relativeTo(dir).invariantSeparatorsPath
                val esTexto = f.extension == "json" || f.extension == "md"
                val datos = if (esTexto) almacen.leerBytes(f) else f.readBytes()
                if (datos == null) {
                    // Un respaldo incompleto no avisa y tapa al bueno: mejor no hacerlo.
                    if (rel == "proyecto.json" || rel.startsWith("escenas/")) error("hay textos que no se pueden leer con la clave de este equipo")
                    return@forEach
                }
                zip.putNextEntry(ZipEntry(rel))
                zip.write(datos)
                zip.closeEntry()
            }
        }
    }

    /** De la última copia restaurada, cuántos proyectos venían dañados. Los demás sí entraron. */
    var danadosAlRestaurar = 0
        private set

    fun mensajeRestaurado() = if (danadosAlRestaurar > 0) "Proyectos restaurados, menos $danadosAlRestaurar que venían dañados." else "Proyecto restaurado."

    /** Restaura un respaldo como proyecto nuevo (si ya existe ese id, queda como copia). Devuelve el id. */
    fun importarRespaldo(entrada: InputStream, abrirlo: Boolean = true): String {
        danadosAlRestaurar = 0
        val tmp = File(raiz, "importando_${System.nanoTime()}")
        descomprimir(entrada, tmp, almacen)
        // La copia de todos los proyectos: se abre cada uno.
        val varios = tmp.listFiles { f -> f.extension == "codice" }.orEmpty()
        if (varios.isNotEmpty() && !File(tmp, "proyecto.json").exists()) try {
            val ids = varios.mapNotNull { f -> runCatching { f.inputStream().use { importarRespaldo(it, abrirlo = false) } }.getOrNull() }
            danadosAlRestaurar = varios.size - ids.size
            check(ids.isNotEmpty()) { "el respaldo está dañado" }
            if (abrirlo) abrir(ids.first())
            return ids.first()
        } finally { tmp.deleteRecursively() }
        if (!File(tmp, "proyecto.json").exists()) tmp.deleteRecursively()
        require(File(tmp, "proyecto.json").exists()) { "El archivo no es un respaldo de Códice." }
        if (Repositorio(tmp, alcance, almacen).ilegible) { tmp.deleteRecursively(); error("el respaldo está dañado") }
        File(tmp, Repositorio.ANTERIOR).delete()
        val suyo = idDe(tmp)
        var id = suyo ?: Texto.nuevoId()
        val repetido = File(carpeta, id).exists()
        if (repetido || suyo == null) {
            id = Texto.nuevoId()
            val r = Repositorio(tmp, alcance, almacen)
            r.reemplazar(r.actual.copy(id = id, titulo = r.actual.titulo + if (repetido) " (restaurado)" else ""))
        }
        tmp.renameTo(File(carpeta, id))
        if (abrirlo) abrir(id) else _version.value++
        return id
    }

    // ---------------- Mover o copiar una historia a otro proyecto ----------------

    /**
     * Lleva una historia (con sus capítulos y textos) a otro proyecto. Las fichas que aparecen en
     * el texto y no existen en el destino se copian también. Con [copiar] la original se queda.
     */
    fun moverHistoria(historiaId: String, destinoId: String, copiar: Boolean) {
        val origen = repo
        val p = origen.actual
        val h = p.historias.firstOrNull { it.id == historiaId } ?: return
        val destinoDir = File(carpeta, destinoId)
        if (!File(destinoDir, "proyecto.json").exists() || destinoDir == origen.base) return
        val destino = Repositorio(destinoDir, alcance, almacen)
        if (destino.ilegible) return
        val caps = p.capitulosDe(historiaId)
        val nuevaH = h.copy(id = Texto.nuevoId(), au = destino.actual.historias.isNotEmpty() && h.au)
        val textos = StringBuilder()
        val nuevosCaps = caps.map { c ->
            c.copy(id = Texto.nuevoId(), historiaId = nuevaH.id, escenas = c.escenas.map { e ->
                val t = origen.texto(e.id)
                textos.append(t).append('\n')
                val nuevoId = Texto.nuevoId()
                destino.escribirTextoCrudo(nuevoId, t)
                e.copy(id = nuevoId, dialogos = emptyMap())
            })
        }
        // Imágenes que usan los textos o la portada.
        (Regex("imagenes/[\\w.-]+").findAll(textos).map { it.value } + listOf(h.portada).filter { it.isNotBlank() }).toSet().forEach { rel ->
            val f = origen.archivo(rel)
            if (f.exists()) f.copyTo(destino.archivo(rel), overwrite = true)
        }
        val existentes = destino.actual.entidades.flatMap { it.nombres }.map { Texto.normalizar(it) }.toSet()
        val fichas = p.entidades.filter { e -> !e.propuesta && e.nombres.none { Texto.normalizar(it) in existentes } && e.nombres.any { n -> n.length > 2 && textos.contains(n, ignoreCase = true) } }
        fichas.forEach { e -> listOf(e.imagen).plus(e.galeria).filter { it.isNotBlank() }.forEach { rel -> origen.archivo(rel).takeIf { it.exists() }?.copyTo(destino.archivo(rel), overwrite = true) } }
        destino.actualizar { d ->
            d.copy(
                historias = d.historias + nuevaH,
                capitulos = d.capitulos + nuevosCaps,
                entidades = d.entidades + fichas.map { it.copy(historias = emptyList()) },
            )
        }
        destino.guardarAhora()
        if (!copiar) {
            if (p.historias.size > 1) origen.eliminarHistoria(historiaId)
            else {
                // Era la única historia: el proyecto queda con una historia vacía.
                caps.forEach { origen.eliminarCapitulo(it.id) }
                origen.nuevoCapitulo("Capítulo 1", historiaId)
            }
        }
        _version.value++
    }

    companion object {
        /** El id es el nombre de una carpeta: uno con «/» o «..» en un .codice ajeno escribiría fuera de la app. */
        fun idValido(id: String) = Regex("[A-Za-z0-9_-]{1,64}").matches(id)

        /** Abre un .codice en una carpeta; los .json y .md se guardan con el almacén dado. */
        fun descomprimir(entrada: InputStream, destinoDir: File, almacen: Almacen) {
            destinoDir.mkdirs()
            ZipInputStream(entrada).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val destino = File(destinoDir, e.name)
                    // Evita rutas que se salgan de la carpeta (zip slip).
                    if (!e.isDirectory && destino.canonicalPath.startsWith(destinoDir.canonicalPath + File.separator) && e.name != "codice.txt") {
                        val bytes = zip.readBytes()
                        if (destino.extension == "json" || destino.extension == "md") almacen.escribirBytes(destino, bytes)
                        else { destino.parentFile?.mkdirs(); destino.writeBytes(bytes) }
                    }
                    e = zip.nextEntry
                }
            }
        }

        fun proyectoVacio(titulo: String): Pair<Proyecto, Map<String, String>> {
            val escena = Escena(Texto.nuevoId(), "Escena 1", EstadoEscena.BORRADOR)
            val h = Historia(Texto.nuevoId(), titulo)
            val p = Proyecto(
                id = Texto.nuevoId(), titulo = titulo,
                historias = listOf(h), historiaActual = h.id,
                capitulos = listOf(Capitulo(Texto.nuevoId(), "Capítulo 1", "", listOf(escena), h.id)),
                ultimaEscenaId = escena.id, creado = System.currentTimeMillis(), modificado = System.currentTimeMillis(),
            )
            return p to mapOf(escena.id to "")
        }
    }
}
