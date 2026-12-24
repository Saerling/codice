@file:Suppress("unused")

package androidx.activity.result.contract

import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import com.saerling.codice.escritorio.Dialogos

abstract class ActivityResultContract<I, O> {
    abstract suspend fun pedir(entrada: I): O
}

/** Los selectores del sistema, con los diálogos de archivos de GNOME. */
class ActivityResultContracts {
    class OpenDocument : ActivityResultContract<Array<String>, Uri?>() {
        override suspend fun pedir(entrada: Array<String>): Uri? = Dialogos.abrir().firstOrNull()?.let { Uri.fromFile(it) }
    }

    class OpenMultipleDocuments : ActivityResultContract<Array<String>, List<Uri>>() {
        override suspend fun pedir(entrada: Array<String>): List<Uri> = Dialogos.abrir(varios = true).map { Uri.fromFile(it) }
    }

    class CreateDocument(@Suppress("UNUSED_PARAMETER") mime: String) : ActivityResultContract<String, Uri?>() {
        override suspend fun pedir(entrada: String): Uri? = Dialogos.guardar(entrada)?.let { Uri.fromFile(it) }
    }

    class OpenDocumentTree : ActivityResultContract<Uri?, Uri?>() {
        override suspend fun pedir(entrada: Uri?): Uri? = Dialogos.carpeta()?.let { Uri.fromFile(it) }
    }

    class PickVisualMedia : ActivityResultContract<PickVisualMediaRequest, Uri?>() {
        override suspend fun pedir(entrada: PickVisualMediaRequest): Uri? = Dialogos.abrir(imagenes = true).firstOrNull()?.let { Uri.fromFile(it) }

        object ImageOnly
    }
}
