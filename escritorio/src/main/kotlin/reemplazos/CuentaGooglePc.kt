package com.saerling.codice.trabajo

import android.content.Context

/** En el PC la copia va a un archivo o carpeta (GNOME muestra tu Drive como una carpeta si conectas la cuenta en Ajustes). */
@Suppress("UNUSED_PARAMETER")
object CuentaGoogle {
    const val DISPONIBLE = false
    suspend fun conectar(ctx: Context): Any? = null
    fun token(ctx: Context): String = error("no disponible en el PC")
}
