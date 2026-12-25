package com.saerling.codice

import android.net.Uri
import com.saerling.codice.datos.Almacen
import com.saerling.codice.datos.Repositorio
import com.saerling.codice.trabajo.Respaldos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** La carpeta compartida, con la app entera y archivos de verdad. */
class PruebasSincronizar {
    @Test fun copiasEnConflictoYArchivosDanados() = runBlocking {
        val datos = File(System.getenv("CODICE_DATOS")).apply { mkdirs() }
        File(datos, "preferencias.json").writeText("""{"cifrado":false,"bienvenidaVista":true}""")
        val app = CodiceApp().apply { onCreate() }
        val dir = Files.createTempDirectory("compartida").toFile()
        app.preferencias.cambiar { it.copy(carpetaSync = Uri.fromFile(dir).toString()) }
        val id = app.repo.base.name
        assertTrue(Respaldos.sincronizar(app).startsWith("Sincronizado."))
        val f = File(dir, "$id.codice")
        assertTrue(f.exists())
        assertTrue("sin restos", dir.list()!!.toList() == listOf("$id.codice"))

        // Sin cambios no se reescribe.
        val hora = f.lastModified(); Thread.sleep(1100)
        Respaldos.sincronizar(app)
        assertEquals(hora, f.lastModified())

        // Copia en conflicto de Syncthing: se une una vez, no nacen proyectos «(restaurado)».
        f.copyTo(File(dir, "$id.sync-conflict-20261224-1.codice"))
        val antes = app.biblioteca.lista().size
        repeat(3) { Respaldos.sincronizar(app) }
        assertEquals(antes, app.biblioteca.lista().size)
        assertTrue(File(dir, "$id.sync-conflict-20261224-1.codice.unido").exists())

        // Archivo cortado: se aparta, se vuelve a escribir y lo demás sigue.
        f.writeBytes(f.readBytes().copyOf(200))
        val r = Respaldos.sincronizar(app)
        assertTrue(r, r.startsWith("Sincronizado."))
        assertTrue(f.length() > 1000)
        assertTrue(dir.list()!!.any { ".cortado-" in it })
        val escena = app.repo.actual.capitulos.first().escenas.first().id
        assertTrue(app.repo.texto(escena).length > 50)
        assertTrue(Repositorio(app.repo.base, app.alcance, Almacen()).texto(escena).length > 50)
    }
}
