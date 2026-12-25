package com.saerling.codice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.saerling.codice.trabajo.CopiaNube
import com.saerling.codice.trabajo.Respaldos
import com.saerling.codice.ui.AppRaiz
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRaiz() }
    }

    override fun onResume() {
        super.onResume()
        // Con carpeta de sincronización, trae lo escrito en el otro dispositivo al volver a la app.
        val app = application as CodiceApp
        val pr = app.preferencias.actual
        if (pr.carpetaSync.isNotBlank() && System.currentTimeMillis() - pr.ultimaSync > 10 * 60_000L) {
            app.alcance.launch { runCatching { Respaldos.sincronizar(app) } }
        }
    }

    override fun onStop() {
        super.onStop()
        val app = application as CodiceApp
        com.saerling.codice.ui.EditorAbierto.guardarTodo()
        com.saerling.codice.ui.EditorAbierto.callar?.invoke()
        app.repo.guardarAhora()
        if (app.preferencias.actual.carpetaSync.isNotBlank()) app.alcance.launch { runCatching { Respaldos.sincronizar(app) } }
        // La copia en tu Drive, si cambiaste algo y la última tiene más de una hora.
        if (CopiaNube.activa(app)) app.alcance.launch { CopiaNube.siHaceFalta(app, 60) }
    }
}
