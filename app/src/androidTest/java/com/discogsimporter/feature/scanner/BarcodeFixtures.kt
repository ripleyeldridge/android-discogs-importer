package com.discogsimporter.feature.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

internal object BarcodeFixtures {
    fun barcode(value: String, format: BarcodeFormat): Bitmap {
        val bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bars(value, format), 90f, 220f, null)
        return bitmap
    }

    fun multiple(): Bitmap {
        val bitmap = Bitmap.createBitmap(1280, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bars("012345678905", BarcodeFormat.UPC_A), 90f, 100f, null)
        canvas.drawBitmap(bars("4006381333931", BarcodeFormat.EAN_13), 90f, 550f, null)
        return bitmap
    }

    private fun bars(value: String, format: BarcodeFormat): Bitmap {
        val matrix = MultiFormatWriter().encode(value, format, 1100, 240)
        return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            val pixels = IntArray(matrix.width * matrix.height) { index ->
                if (matrix[index % matrix.width, index / matrix.width]) Color.BLACK else Color.WHITE
            }
            setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        }
    }
}
