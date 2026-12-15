package com.discogsimporter.feature.scanner

import android.annotation.SuppressLint
import android.util.Size
import android.view.MotionEvent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.discogsimporter.R
import com.discogsimporter.domain.model.ScannerMode
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Owns exactly its preview and analysis use cases, never other camera consumers' use cases. */
@SuppressLint("ClickableViewAccessibility") // Camera focus also works automatically; no essential gesture-only action.
@Composable
internal fun CameraScannerPreview(
    modifier: Modifier = Modifier,
    mode: ScannerMode,
    onBarcode: (String) -> Unit,
    onText: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnText by rememberUpdatedState(onText)
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var status by remember { mutableStateOf(ScanStatus.AIM) }
    var textStatus by remember { mutableStateOf<TextCaptureStatus?>(null) }
    var activeAnalyzer by remember { mutableStateOf<ScannerAnalyzer?>(null) }
    var failed by remember { mutableStateOf(false) }
    var streaming by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(0f) }

    DisposableEffect(previewView, owner, mode) {
        val disposed = AtomicBoolean(false)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analyzerExecutor = Executors.newSingleThreadExecutor()
        val preview = Preview.Builder().build().apply { surfaceProvider = previewView.surfaceProvider }
        val analyzer: ScannerAnalyzer = when (mode) {
            ScannerMode.BARCODE -> BarcodeAnalyzer(mainExecutor, { currentOnBarcode(it) }, { status = it })
            ScannerMode.TEXT -> TextCaptureAnalyzer(
                mainExecutor,
                { textStatus = null; currentOnText(it) },
                { textStatus = it },
            )
        }
        activeAnalyzer = analyzer
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                ).build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply { setAnalyzer(analyzerExecutor, analyzer) }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val torchObserver = Observer<Int> { torch = it == androidx.camera.core.TorchState.ON }
        val stateObserver = Observer<CameraState> { if (it.error != null) failed = true }
        val streamObserver = Observer<PreviewView.StreamState> {
            streaming = it == PreviewView.StreamState.STREAMING
        }
        previewView.previewStreamState.observe(owner, streamObserver)
        providerFuture.addListener({
            if (!disposed.get()) {
                try {
                    provider = providerFuture.get()
                    camera = provider!!.bindToLifecycle(
                        owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis,
                    )
                    camera?.cameraInfo?.torchState?.observe(owner, torchObserver)
                    camera?.cameraInfo?.cameraState?.observe(owner, stateObserver)
                    previewView.setOnTouchListener { view, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                            camera?.cameraControl?.startFocusAndMetering(
                                FocusMeteringAction.Builder(point)
                                    .setAutoCancelDuration(3, TimeUnit.SECONDS).build(),
                            )
                            view.performClick()
                        }
                        true
                    }
                } catch (_: Exception) {
                    failed = true
                }
            }
        }, mainExecutor)
        onDispose {
            disposed.set(true)
            analysis.clearAnalyzer()
            analyzer.close()
            activeAnalyzer = null
            camera?.cameraControl?.enableTorch(false)
            camera?.cameraInfo?.torchState?.removeObserver(torchObserver)
            camera?.cameraInfo?.cameraState?.removeObserver(stateObserver)
            previewView.previewStreamState.removeObserver(streamObserver)
            provider?.unbind(preview, analysis)
            camera = null
            streaming = false
            previewView.setOnTouchListener(null)
            analyzerExecutor.shutdown()
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (failed) {
            Text(stringResource(R.string.camera_unavailable), color = MaterialTheme.colorScheme.error)
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize().testTag("camera_preview"),
                )
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (mode == ScannerMode.TEXT) {
                    Button(
                        onClick = {
                            if (activeAnalyzer?.capture() == true) textStatus = TextCaptureStatus.READING
                        },
                        enabled = streaming && textStatus != TextCaptureStatus.READING,
                    ) { Text(stringResource(R.string.capture_text)) }
                    Text(
                        stringResource(
                            when (textStatus) {
                                TextCaptureStatus.READING -> R.string.text_reading
                                TextCaptureStatus.EMPTY -> R.string.text_empty
                                TextCaptureStatus.ERROR -> R.string.text_capture_error
                                null -> R.string.text_aim
                            },
                        ),
                    )
                } else {
                    Text(
                        stringResource(
                            when (status) {
                                ScanStatus.AIM -> R.string.scanner_aim
                                ScanStatus.MULTIPLE -> R.string.scanner_multiple
                                ScanStatus.ERROR -> R.string.scanner_error
                            },
                        ),
                    )
                }
                if (camera != null) {
                    if (streaming) {
                        Text(stringResource(R.string.camera_ready), modifier = Modifier.testTag("camera_ready"))
                    }
                    if (camera!!.cameraInfo.hasFlashUnit()) {
                        FilterChip(
                            selected = torch,
                            onClick = { camera?.cameraControl?.enableTorch(!torch) },
                            label = { Text(stringResource(R.string.flashlight)) },
                        )
                    }
                    if ((camera!!.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f) > 1f) {
                        Text(stringResource(R.string.camera_zoom))
                        Slider(
                            value = zoom,
                            onValueChange = { zoom = it; camera?.cameraControl?.setLinearZoom(it) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
