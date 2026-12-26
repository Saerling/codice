package com.saerling.codice.formato

import android.content.Context
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper

/** Saca el texto de un PDF. Uno escaneado (solo fotos de páginas) sale vacío. */
object LectorPdf {
    @Suppress("UNUSED_PARAMETER")
    fun texto(ctx: Context, bytes: ByteArray): String = Loader.loadPDF(bytes).use { PDFTextStripper().getText(it) }
}
