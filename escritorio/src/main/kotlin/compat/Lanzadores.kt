package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.saerling.codice.escritorio.Atras
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class ManagedActivityResultLauncher<I, O>(private val alcance: CoroutineScope, private val contrato: ActivityResultContract<I, O>, private val alTerminar: () -> (O) -> Unit) {
    private var abierto = false
    fun launch(entrada: I) {
        if (abierto) return
        abierto = true
        alcance.launch { try { val r = contrato.pedir(entrada); alTerminar()(r) } finally { abierto = false } }
    }
}

@Composable
fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): ManagedActivityResultLauncher<I, O> {
    val alcance = rememberCoroutineScope()
    val actual = rememberUpdatedState(onResult)
    return remember { ManagedActivityResultLauncher(alcance, contract) { actual.value } }
}

/** «Atrás» en el PC: Escape, Alt+← o el botón lateral del ratón. Gana el último que se registró. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val accion = rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        val f = { accion.value() }
        if (enabled) Atras.pila.add(f)
        onDispose { Atras.pila.remove(f) }
    }
}
