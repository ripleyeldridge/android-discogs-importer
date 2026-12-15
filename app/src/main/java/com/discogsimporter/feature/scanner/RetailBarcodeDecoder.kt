package com.discogsimporter.feature.scanner

import com.discogsimporter.domain.model.RetailBarcode
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.Closeable

/** Bundled model: available immediately, including offline; app code never stores camera frames. */
class RetailBarcodeDecoder : Closeable {
    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_ITF,
        ).build(),
    )

    fun decode(image: InputImage): Task<List<String>> =
        scanner.process(image).continueWith { task ->
            if (!task.isSuccessful) throw task.exception ?: IllegalStateException("Barcode decoding failed")
            task.result.mapNotNull { barcode ->
                val format = when (barcode.format) {
                    Barcode.FORMAT_UPC_A -> RetailBarcode.Format.UPC_A
                    Barcode.FORMAT_UPC_E -> RetailBarcode.Format.UPC_E
                    Barcode.FORMAT_EAN_8 -> RetailBarcode.Format.EAN_8
                    Barcode.FORMAT_EAN_13 -> RetailBarcode.Format.EAN_13
                    Barcode.FORMAT_ITF -> RetailBarcode.Format.ITF_14
                    else -> return@mapNotNull null
                }
                RetailBarcode.normalize(barcode.rawValue, format)
            }.distinct()
        }

    override fun close() = scanner.close()
}
