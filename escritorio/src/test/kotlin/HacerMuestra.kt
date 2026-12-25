package com.saerling.codice

import java.io.File

/** Deja en CODICE_DATOS el proyecto inventado de las capturas del teléfono, para usarlo en el recorrido por Fedora. */
fun main() {
    val datos = File(System.getenv("CODICE_DATOS")).apply { deleteRecursively(); mkdirs() }
    File(datos, "preferencias.json").writeText("""{"cifrado":false,"bienvenidaVista":true}""")
    val app = CodiceApp().apply { onCreate() }
    Muestra.llenar(app)
    kotlin.system.exitProcess(0)
}
