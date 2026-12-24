package android.app

import android.content.Context
import android.content.ContextWrapper

open class Application : Context() {
    open fun onCreate() {}
}

/** La ventana. «Fijar pantalla» en el PC es pantalla completa y siempre encima. */
open class Activity(app: Context) : ContextWrapper(app) {
    open fun startLockTask() {}
    open fun stopLockTask() {}
}
