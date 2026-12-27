package com.saerling.codice.datos

import java.io.File

/**
 * Fusiona dos copias del mismo proyecto (por ejemplo, la del celular y la de la tablet que llegó
 * por una carpeta sincronizada). Sin cuenta ni servidor: gana lo más reciente pieza por pieza.
 *  - Texto de cada escena: la copia con la escena modificada más tarde. Si las dos cambiaron desde
 *    la última sincronización, la otra queda guardada como versión («conflicto»), nunca se pierde.
 *  - Fichas: la más reciente por ficha. Hechos, eventos, relaciones, avisos: unión por id.
 *  - Estructura (orden de capítulos): la del lado modificado más tarde, más lo que solo tenga el otro.
 *  - Palabras por día: el máximo de cada día.
 */
object Sincronizador {

    data class Resultado(val escenasDelOtro: Int, val conflictos: Int, val fichasDelOtro: Int)

    fun fusionar(local: Repositorio, remoto: Repositorio, ultimaSync: Long): Resultado {
        // Uno que no se pudo leer se ve vacío: mezclarlo pisaría textos buenos.
        check(!local.ilegible) { "el proyecto de este equipo no se pudo leer" }
        check(!remoto.ilegible) { "la otra copia está dañada" }
        var total = Resultado(0, 0, 0)
        // Si escribes mientras se fusiona, se repite sobre lo nuevo: lo tuyo no se pierde.
        repeat(5) { i ->
            val (r, listo) = intentar(local, remoto, ultimaSync, forzar = i == 4)
            total = Resultado(total.escenasDelOtro + r.escenasDelOtro, total.conflictos + r.conflictos, maxOf(total.fichasDelOtro, r.fichasDelOtro))
            if (listo) return total
        }
        return total
    }

    private fun intentar(local: Repositorio, remoto: Repositorio, ultimaSync: Long, forzar: Boolean): Pair<Resultado, Boolean> {
        val a = local.actual
        val b = remoto.actual
        // Uno rescatado solo tiene los textos: los capítulos, el título y el mundo se toman del otro, aunque sea más viejo.
        val base = if (a.rescatado != b.rescatado) (if (a.rescatado) b else a) else if (b.modificado > a.modificado) b else a
        val otro = if (base === b) a else b
        val borradosBase = base.papelera.flatMap { idsBorrados(it) }.toSet()
        val borradosOtro = otro.papelera.flatMap { idsBorrados(it) }.toSet()

        // Historias y capítulos
        val rehacer = a.rescatado != b.rescatado
        val historias = base.historias + if (rehacer) emptyList() else otro.historias.filter { h -> base.historias.none { it.id == h.id } && h.id !in borradosBase }
        val escenasA = a.capitulos.flatMap { it.escenas }.associateBy { it.id }
        val escenasB = b.capitulos.flatMap { it.escenas }.associateBy { it.id }
        // Partes que se juntaron en una hoja: si el otro equipo escribió en una después, se conserva suelta.
        val enPapelera = (base.papelera + otro.papelera).filter { it.tipo == "escena" }.groupBy { it.datos["id"].toString() }
        // La fecha más nueva de cada una: cuándo se juntó o, si luego se borró, cuándo se borró.
        val unidas = enPapelera.filterValues { v -> v.any { it.datos["unida"] != null } }
            .mapValues { (_, v) -> v.maxOf { it.datos["unida"]?.toString()?.toLongOrNull() ?: it.borrado } }
        fun escritaDespues(e: Escena) = unidas[e.id]?.let { e.modificada > it } == true
        val capitulos = base.capitulos.map { c ->
            val delOtro = otro.capitulos.firstOrNull { it.id == c.id }?.escenas.orEmpty()
                .filter { e -> c.escenas.none { it.id == e.id } && (e.id !in borradosBase || escritaDespues(e)) && base.capitulos.none { cc -> cc.escenas.any { it.id == e.id } } }
            c.copy(escenas = (c.escenas.filter { it.id !in borradosOtro || escritaDespues(it) || (escenasA[it.id]?.modificada ?: 0) > ultimaSync && (escenasB[it.id]?.modificada ?: 0) > ultimaSync } + delOtro))
        }.toMutableList()
        otro.capitulos.filter { c -> capitulos.none { it.id == c.id } && c.id !in borradosBase }.forEach { c ->
            val propias = c.escenas.filter { e -> capitulos.none { cc -> cc.escenas.any { it.id == e.id } } }
            if (!rehacer) capitulos.add(c.copy(escenas = propias))
            else if (propias.isNotEmpty()) capitulos.add(c.copy(escenas = propias, historiaId = base.historia?.id.orEmpty()))
        }

        // Texto de las escenas
        var delOtro = 0
        var conflictos = 0
        val escenasFinal = capitulos.map { c ->
            c.copy(escenas = c.escenas.map { e ->
                val ea = escenasA[e.id]
                val eb = escenasB[e.id]
                when {
                    ea == null && eb != null -> { if (remoto.tieneTexto(e.id)) local.escribirTextoCrudo(e.id, remoto.texto(e.id)); delOtro++; eb }
                    // Al otro lado falta el archivo de la escena: no es que esté vacía, así que se queda la de aquí.
                    ea != null && eb != null && !remoto.tieneTexto(e.id) -> ea.copy(dialogos = eb.dialogos + ea.dialogos, notas = NotaMargen.unir(ea.notas, eb.notas))
                    ea != null && eb != null && eb.modificada > ea.modificada -> {
                        val tl = local.texto(e.id)
                        val tr = remoto.texto(e.id)
                        if (tl != tr) {
                            // Lo de aquí siempre queda en Versiones; es conflicto si además se escribió después de la última vez.
                            val conflicto = ea.modificada > ultimaSync
                            local.guardarVersion(e.id, if (conflicto) "conflicto de sincronizacion" else "antes de sincronizar", tl)
                            if (conflicto) conflictos++
                            local.escribirTextoCrudo(e.id, tr)
                            delOtro++
                        }
                        eb.copy(dialogos = ea.dialogos + eb.dialogos, notas = NotaMargen.unir(eb.notas, ea.notas))
                    }
                    ea != null && eb != null -> {
                        if (eb.modificada > ultimaSync && local.texto(e.id) != remoto.texto(e.id)) { local.guardarVersion(e.id, "conflicto de sincronizacion", remoto.texto(e.id)); conflictos++ }
                        ea.copy(dialogos = eb.dialogos + ea.dialogos, notas = NotaMargen.unir(ea.notas, eb.notas))
                    }
                    else -> ea ?: e
                }
            })
        }

        // Fichas
        var fichasOtro = 0
        val porIdA = a.entidades.associateBy { it.id }
        val entidades = (a.entidades.map { e ->
            val r = b.entidades.firstOrNull { it.id == e.id }
            if (r != null && r.modificada > e.modificada) { fichasOtro++; r } else e
        } + b.entidades.filter { it.id !in porIdA && it.id !in a.papelera.flatMap { el -> idsBorrados(el) } }.also { fichasOtro += it.size })
            .filter { it.id !in borradosBase || it.modificada > ultimaSync }

        // Imágenes que faltan de un lado
        remoto.carpetaImagenes.listFiles()?.forEach { f -> File(local.carpetaImagenes, f.name).let { if (!it.exists()) { it.parentFile?.mkdirs(); f.copyTo(it) } } }

        fun <T> union(x: List<T>, y: List<T>, id: (T) -> String): List<T> {
            val ids = x.map(id).toSet()
            return x + y.filter { id(it) !in ids && id(it) !in borradosBase }
        }
        val dias = (a.palabrasPorDia.keys + b.palabrasPorDia.keys).associateWith { maxOf(a.palabrasPorDia[it] ?: 0, b.palabrasPorDia[it] ?: 0) }

        val fusion = base.copy(
            historias = historias,
            capitulos = escenasFinal,
            entidades = entidades,
            hechos = union(base.hechos, otro.hechos) { it.id },
            eventos = union(base.eventos, otro.eventos) { it.id },
            relaciones = union(base.relaciones, otro.relaciones) { it.id }.map { r ->
                // Una versión anterior de la app no conoce el fragmento: se completa con el del otro lado.
                val o = otro.relaciones.firstOrNull { it.id == r.id }
                if (o != null && r.escena.isBlank()) r.copy(escena = o.escena, cita = o.cita) else r
            },
            avisos = union(base.avisos, otro.avisos) { it.id },
            plantillas = union(base.plantillas, otro.plantillas) { it.id },
            tiposPropios = union(base.tiposPropios, otro.tiposPropios) { it.id },
            tiposVinculo = (base.tiposVinculo + otro.tiposVinculo).distinct(),
            // Una versión anterior de la app no conoce el mapa: se conserva lo acomodado en el otro lado.
            mapa = otro.mapa + base.mapa,
            colorPortada = if (base.colorPortada != 0) base.colorPortada else otro.colorPortada,
            retos = union(base.retos, otro.retos) { it.id },
            papelera = union(base.papelera, otro.papelera) { it.id },
            palabrasPorDia = dias,
            palabrasImportadas = maxOf(a.palabrasImportadas, b.palabrasImportadas),
            palabrasPegadas = maxOf(a.palabrasPegadas, b.palabrasPegadas),
            pegadasDesde = maxOf(a.pegadasDesde, b.pegadasDesde),
            ultimaEscenaId = a.ultimaEscenaId,
            historiaActual = if (historias.any { it.id == a.historiaActual }) a.historiaActual else base.historiaActual,
            rescatado = a.rescatado && b.rescatado,
            modificado = maxOf(a.modificado, b.modificado),
        )
        // Lo que apuntaba a una parte que ya no está apunta a la hoja donde quedó su texto.
        val quedan = fusion.capitulos.flatMap { it.escenas }.map { it.id }.toSet()
        val destinos = enPapelera.mapNotNull { (id, v) -> v.filter { it.datos["destino"] != null }.maxByOrNull { it.borrado }?.let { id to it.datos["destino"].toString() } }.toMap()
        fun a(x: String): String {
            var y = x
            var pasos = 0
            while (y !in quedan && pasos++ < 8) y = destinos[y] ?: return x
            return y
        }
        val arreglada = fusion.copy(
            relaciones = fusion.relaciones.map { it.copy(escena = a(it.escena)) },
            hechos = fusion.hechos.map { it.copy(escenaId = a(it.escenaId)) },
            eventos = fusion.eventos.map { it.copy(escenaId = a(it.escenaId)) },
            avisos = fusion.avisos.map { it.copy(escenaId = a(it.escenaId)) },
            entidades = fusion.entidades.map { en -> en.copy(origen = a(en.origen), secciones = en.secciones.map { s -> s.copy(campos = s.campos.map { it.copy(escenaId = a(it.escenaId)) }) }) },
            ultimaEscenaId = a(fusion.ultimaEscenaId),
        )
        val listo = if (forzar) { local.reemplazar(arreglada); true } else local.reemplazarSi(a, arreglada)
        return Resultado(delOtro, conflictos, fichasOtro) to listo
    }

    private fun idsBorrados(el: ElementoPapelera): List<String> {
        val d = el.datos
        val id = d["id"]?.toString().orEmpty()
        @Suppress("UNCHECKED_CAST")
        val escenas = (d["escenas"] as? List<Map<String, Any?>>)?.map { it["id"].toString() }.orEmpty()
        return listOf(id) + escenas
    }
}
