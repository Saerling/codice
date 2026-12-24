package android.widget

import android.content.Context
import com.saerling.codice.escritorio.Avisos

class Toast private constructor(private val texto: String) {
    fun show() = Avisos.mostrar(texto)

    @Suppress("UNUSED_PARAMETER")
    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1
        fun makeText(ctx: Context, texto: CharSequence, duracion: Int) = Toast(texto.toString())
    }
}
