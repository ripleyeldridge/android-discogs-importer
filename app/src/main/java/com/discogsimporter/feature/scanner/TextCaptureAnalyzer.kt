package com.discogsimporter.feature.scanner

import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executor

internal enum class TextCaptureStatus { READING, EMPTY, ERROR }

/** Only the next frame after capture() is processed; all other frames are immediately released. */
internal class TextCaptureAnalyzer(
    private val callbackExecutor: Executor,
    private val onText: (List<String>) -> Unit,
    private val onStatus: (TextCaptureStatus) -> Unit,
) : ScannerAnalyzer {
    private val recognizer = AlbumTextRecognizer()
    private val lock = Any()
    private var stopped = false
    private var requested = false
    private var processing = false

    override fun capture(): Boolean = synchronized(lock) {
        if (stopped || requested || processing) false else {
            requested = true
            true
        }
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        synchronized(lock) {
            if (stopped || !requested || processing) {
                image.close()
                return
            }
            requested = false
            processing = true
        }
        try {
            val mediaImage = image.image
            if (mediaImage == null) {
                finish(image)
                callbackExecutor.execute { if (isActive()) onStatus(TextCaptureStatus.ERROR) }
                return
            }
            recognizer.recognize(InputImage.fromMediaImage(mediaImage, image.imageInfo.rotationDegrees))
                .addOnSuccessListener(callbackExecutor) { lines ->
                    if (isActive()) {
                        if (lines.isEmpty()) onStatus(TextCaptureStatus.EMPTY) else onText(lines)
                    }
                }
                .addOnFailureListener(callbackExecutor) {
                    if (isActive()) onStatus(TextCaptureStatus.ERROR)
                }
                .addOnCompleteListener(callbackExecutor) { finish(image) }
        } catch (_: Exception) {
            finish(image)
            callbackExecutor.execute { if (isActive()) onStatus(TextCaptureStatus.ERROR) }
        }
    }

    private fun isActive(): Boolean = synchronized(lock) { !stopped }

    private fun finish(image: ImageProxy) {
        image.close()
        synchronized(lock) {
            processing = false
            if (stopped) recognizer.close()
        }
    }

    override fun close() {
        synchronized(lock) {
            if (stopped) return
            stopped = true
            requested = false
            if (!processing) recognizer.close()
        }
    }
}
