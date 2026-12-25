package com.saerling.codice.escritorio

import com.saerling.codice.CodiceApp
import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Biblioteca
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.datos.Sincronizador
import java.io.File

/**
 * Abrir un .codice (doble clic, Ctrl+O o soltarlo en la ventana). Si el proyecto ya está en el equipo, se
 * juntan las dos copias escena por escena: gana lo más reciente y lo otro queda en Versiones.
 */
object Traer {
    fun proyecto(app: CodiceApp, f: File): String {
        val bib = app.biblioteca
        com.saerling.codice.ui.EditorAbierto.guardarTodo()
        bib.repo.guardarAhora()
        val tmp = File(app.cacheDir, "abrir_${System.nanoTime()}")
        try {
            f.inputStream().use { Biblioteca.descomprimir(it, tmp, Almacen()) }
            // La copia de todos los proyectos en un solo archivo.
            if (!File(tmp, "proyecto.json").exists() && tmp.listFiles().orEmpty().any { it.extension == "codice" }) { f.inputStream().use { bib.importarRespaldo(it) }; return "Proyectos abiertos." }
            require(File(tmp, "proyecto.json").exists()) { "no es un proyecto de Códice" }
            val remoto = Repositorio(tmp, app.alcance, Almacen())
            val id = remoto.actual.id
            if (!Biblioteca.idValido(id) || !File(bib.carpeta, "$id/proyecto.json").exists()) {
                f.inputStream().use { bib.importarRespaldo(it) }
                return "Proyecto abierto."
            }
            val local = if (bib.repo.base.name == id) bib.repo else Repositorio(File(bib.carpeta, id), app.alcance, bib.almacen)
            val r = Sincronizador.fusionar(local, remoto, 0)
            local.guardarAhora()
            if (bib.repo.base.name != id) bib.abrir(id)
            return if (r.escenasDelOtro + r.fichasDelOtro == 0) "Ya tenías este proyecto al día." else "Proyecto puesto al día: ${r.escenasDelOtro} escenas y ${r.fichasDelOtro} fichas nuevas."
        } finally {
            tmp.deleteRecursively()
        }
    }
}
