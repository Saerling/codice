package com.saerling.codice.trabajo

import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import com.saerling.codice.datos.Drive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** El permiso de Google para guardar copias en tu Drive. En el PC lo reemplaza escritorio/reemplazos/CuentaGooglePc.kt. */
object CuentaGoogle {
    /**
     * Hace falta un proyecto de Google Cloud a nombre del dueño de la app, con un cliente de Android para
     * com.saerling.codice y la huella de firma/codice.jks. Mientras no exista, la opción no se muestra.
     */
    const val DISPONIBLE = false

    private fun pedir(ctx: Context) = Identity.getAuthorizationClient(ctx)
        .authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(Drive.PERMISO))).build())

    /** null si ya hay permiso; si no, la ventana de Google que hay que abrir. */
    suspend fun conectar(ctx: Context): PendingIntent? = withContext(Dispatchers.IO) {
        try { Tasks.await(pedir(ctx), 60, TimeUnit.SECONDS).let { if (it.hasResolution()) it.pendingIntent else null } }
        catch (e: java.util.concurrent.ExecutionException) { error(motivo(e.cause)) }
    }

    /** Se pide cada vez: Google lo renueva solo. */
    fun token(ctx: Context): String {
        val r = try { Tasks.await(pedir(ctx), 60, TimeUnit.SECONDS) } catch (e: java.util.concurrent.ExecutionException) { error(motivo(e.cause)) }
        return r.accessToken ?: throw Drive.SinPermiso()
    }

    private fun motivo(e: Throwable?) = when ((e as? ApiException)?.statusCode) {
        10 -> "falta registrar la app en Google"
        7 -> "no hay conexión"
        16, 12501 -> "no se dio el permiso"
        else -> "este equipo no tiene los servicios de Google"
    }
}
