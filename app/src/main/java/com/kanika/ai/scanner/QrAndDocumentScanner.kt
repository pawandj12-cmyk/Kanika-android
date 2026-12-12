package com.kanika.ai.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.os.Environment
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.io.FileOutputStream

object QrAndDocumentScanner {

    fun scanQrAndBarcodes(
        bitmap: Bitmap,
        onResult: (List<String>) -> Unit,
        onError: (String) -> Unit
    ) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val scanner = BarcodeScanning.getClient()
        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                val values = barcodes.mapNotNull { it.rawValue?.takeIf { v -> v.isNotBlank() } }
                onResult(values)
            }
            .addOnFailureListener { err ->
                onError(err.message ?: "QR/Barcode scan failed")
            }
    }

    fun saveBitmapAsPdf(
        context: Context,
        bitmap: Bitmap,
        titlePrefix: String = "KANIKA_Doc"
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
        val page = doc.startPage(pageInfo)
        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
        doc.finishPage(page)

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "${titlePrefix}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { out ->
            doc.writeTo(out)
        }
        doc.close()
        file
    }
}
