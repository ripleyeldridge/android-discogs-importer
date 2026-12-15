package com.discogsimporter.feature.scanner

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumTextRecognizerTest {
    @Test
    fun bundledModelReadsPrintedArtistAndAlbum() {
        val lines = recognize(TextImageFixtures.album())
        assertTrue(lines.contains("MILES DAVIS"))
        assertTrue(lines.contains("KIND OF BLUE"))
    }

    @Test
    fun cameraRotationMetadataIsRespected() {
        val original = TextImageFixtures.album()
        val rotated = Bitmap.createBitmap(
            original, 0, 0, original.width, original.height,
            Matrix().apply { postRotate(90f) }, true,
        )
        assertTrue(recognize(rotated, 270).contains("KIND OF BLUE"))
    }

    @Test
    fun blankFrameReturnsNoText() {
        val blank = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        assertTrue(recognize(blank).isEmpty())
    }

    @Test
    fun framesAreReleasedWithoutRecognitionUntilUserRequestsCapture() {
        var imageReads = 0
        var closes = 0
        val statuses = mutableListOf<TextCaptureStatus>()
        val image = Proxy.newProxyInstance(
            ImageProxy::class.java.classLoader, arrayOf(ImageProxy::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getImage" -> { imageReads++; null }
                "close" -> { closes++; null }
                else -> throw UnsupportedOperationException(method.name)
            }
        } as ImageProxy
        val analyzer = TextCaptureAnalyzer(Executor { it.run() }, {}, { statuses.add(it) })
        analyzer.analyze(image)
        assertEquals(0, imageReads)
        assertEquals(1, closes)
        assertTrue(analyzer.capture())
        assertFalse(analyzer.capture())
        analyzer.analyze(image)
        assertEquals(1, imageReads)
        assertEquals(2, closes)
        assertEquals(listOf(TextCaptureStatus.ERROR), statuses)
        assertTrue(analyzer.capture())
        analyzer.close()
        assertFalse(analyzer.capture())
        analyzer.analyze(image)
        assertEquals(1, imageReads)
        assertEquals(3, closes)
    }

    private fun recognize(bitmap: Bitmap, rotation: Int = 0): List<String> = AlbumTextRecognizer().use {
        Tasks.await(it.recognize(InputImage.fromBitmap(bitmap, rotation)), 30, TimeUnit.SECONDS)
    }
}
