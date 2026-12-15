package com.discogsimporter.feature.scanner

import android.graphics.Bitmap
import android.graphics.Color
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetailBarcodeDecoderTest {
    @Test
    fun bundledModelDecodesUpcaWithoutLosingLeadingZero() {
        assertEquals(listOf("012345678905"), decode("012345678905", BarcodeFormat.UPC_A))
    }

    @Test
    fun bundledModelDecodesEan13() {
        assertEquals(listOf("4006381333931"), decode("4006381333931", BarcodeFormat.EAN_13))
    }

    @Test
    fun bundledModelDecodesEan8() {
        assertEquals(listOf("96385074"), decode("96385074", BarcodeFormat.EAN_8))
    }

    @Test
    fun bundledModelExpandsUpce() {
        assertEquals(listOf("042100005264"), decode("04252614", BarcodeFormat.UPC_E))
    }

    @Test
    fun bundledModelDecodesValidItf14() {
        assertEquals(listOf("10012345000017"), decode("10012345000017", BarcodeFormat.ITF))
    }

    @Test
    fun rotatedBarcodeDecodes() {
        assertEquals(listOf("012345678905"), decode("012345678905", BarcodeFormat.UPC_A, 90))
    }

    @Test
    fun qrCodesAndShortInventoryCodesAreIgnored() {
        assertTrue(decode("https://example.com", BarcodeFormat.QR_CODE).isEmpty())
        assertTrue(decode("123456", BarcodeFormat.ITF).isEmpty())
    }

    @Test
    fun blankFrameHasNoResult() {
        val bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        RetailBarcodeDecoder().use {
            assertTrue(Tasks.await(it.decode(InputImage.fromBitmap(bitmap, 0)), 30, TimeUnit.SECONDS).isEmpty())
        }
    }

    @Test
    fun multipleRetailCodesRemainAmbiguousRatherThanPickingFirst() {
        RetailBarcodeDecoder().use {
            val result = Tasks.await(
                it.decode(InputImage.fromBitmap(BarcodeFixtures.multiple(), 0)), 30, TimeUnit.SECONDS,
            )
            assertEquals(setOf("012345678905", "4006381333931"), result.toSet())
        }
    }

    private fun decode(value: String, format: BarcodeFormat, rotation: Int = 0): List<String> =
        RetailBarcodeDecoder().use {
            Tasks.await(
                it.decode(InputImage.fromBitmap(BarcodeFixtures.barcode(value, format), rotation)),
                30, TimeUnit.SECONDS,
            )
        }
}
