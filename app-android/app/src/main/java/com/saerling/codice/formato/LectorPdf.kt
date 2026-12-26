package com.saerling.codice.formato

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

/** Saca el texto de un PDF. Uno escaneado (solo fotos de páginas) sale vacío. */
object LectorPdf {
    fun texto(ctx: Context, bytes: ByteArray): String {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        return PDDocument.load(bytes).use { PDFTextStripper().getText(it) }
    }
}
