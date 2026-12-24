package android.os

import java.io.File

class ParcelFileDescriptor private constructor(val archivo: File) {
    @Suppress("UNUSED_PARAMETER")
    companion object {
        const val MODE_READ_ONLY = 0
        fun open(f: File, modo: Int) = ParcelFileDescriptor(f)
    }
}
