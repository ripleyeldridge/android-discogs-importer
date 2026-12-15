package com.discogsimporter.feature.scanner

import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import java.io.Closeable
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

internal class BarcodeAnalyzer(
    private val callbackExecutor: Executor,
    private val onBarcode: (String) -> Unit,
    private val onStatus: (ScanStatus) -> Unit,
) : ImageAnalysis.Analyzer, Closeable {
    private val decoder = RetailBarcodeDecoder()
    private val stopped = AtomicBoolean(false)
    private val gate = ScanResultGate()
    private val processing = AtomicBoolean(false)

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        if (stopped.get() || !processing.compareAndSet(false, true)) {
            image.close()
            return
        }
        try {
            val mediaImage = image.image
            if (mediaImage == null) {
                processing.set(false)
                image.close()
                return
            }
            decoder.decode(InputImage.fromMediaImage(mediaImage, image.imageInfo.rotationDegrees))
                .addOnSuccessListener(callbackExecutor) { codes ->
                    if (!stopped.get()) {
                        gate.accept(codes, onBarcode, onStatus)
                    }
                }
                .addOnFailureListener(callbackExecutor) {
                    if (!stopped.get()) onStatus(ScanStatus.ERROR)
                }
                .addOnCompleteListener(callbackExecutor) {
                    image.close()
                    processing.set(false)
                    if (stopped.get()) decoder.close()
                }
        } catch (_: Exception) {
            image.close()
            processing.set(false)
            callbackExecutor.execute { if (!stopped.get()) onStatus(ScanStatus.ERROR) }
        }
    }

    override fun close() {
        stopped.set(true)
        if (!processing.get()) decoder.close()
    }
}
