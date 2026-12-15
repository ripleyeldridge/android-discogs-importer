package com.discogsimporter.feature.scanner

import androidx.camera.core.ImageAnalysis
import java.io.Closeable

internal interface ScannerAnalyzer : ImageAnalysis.Analyzer, Closeable {
    fun capture(): Boolean = false
}
