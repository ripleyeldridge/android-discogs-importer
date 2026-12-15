package com.discogsimporter.feature.scanner

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.discogsimporter.ui.theme.DiscogsImporterTheme
import com.discogsimporter.domain.model.ScannerMode
import androidx.compose.ui.test.assertIsDisplayed
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CameraScannerTest {
    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun cameraBindsAndUnbindsWhenScannerCloses() {
        var visible by mutableStateOf(true)
        compose.setContent {
            DiscogsImporterTheme {
                if (visible) CameraScannerDialog(onBarcode = {}, onDismiss = { visible = false })
            }
        }
        waitForCamera()
        compose.onNodeWithText("Close scanner / manual entry").performClick()
        compose.waitForIdle()
        waitForClosedCamera()
    }

    @Test
    fun textModeCanSwitchBackToBarcodeAndReleaseCamera() {
        var mode by mutableStateOf(ScannerMode.TEXT)
        var visible by mutableStateOf(true)
        compose.setContent {
            DiscogsImporterTheme {
                if (visible) CameraScannerDialog(
                    mode = mode,
                    onModeChanged = { mode = it },
                    onBarcode = {},
                    onDismiss = { visible = false },
                )
            }
        }
        waitForCamera()
        compose.onNodeWithText("Capture text").assertIsDisplayed()
        compose.onNodeWithText("Barcode").performClick()
        waitForCamera()
        compose.onNodeWithText("Capture text").assertDoesNotExist()
        compose.onNodeWithText("Close scanner / manual entry").performClick()
        compose.waitForIdle()
        waitForClosedCamera()
    }

    @Test
    fun textCameraRestartsAfterBackgroundWithoutAutoCapture() {
        compose.setContent {
            DiscogsImporterTheme {
                CameraScannerDialog(mode = ScannerMode.TEXT, onBarcode = {}, onDismiss = {})
            }
        }
        waitForCamera()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        waitForClosedCamera()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForCamera()
        compose.onNodeWithText("Capture text").assertIsDisplayed()
        compose.onNodeWithText("Review recognized text").assertDoesNotExist()
    }

    @Test
    fun backgroundStopsCameraAndForegroundRebindsIt() {
        compose.setContent {
            DiscogsImporterTheme { CameraScannerDialog(onBarcode = {}, onDismiss = {}) }
        }
        waitForCamera()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        waitForClosedCamera()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForCamera()
    }

    private fun waitForCamera() {
        val provider = provider()
        assertTrue(provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("camera_ready").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun provider() = ProcessCameraProvider.getInstance(
        InstrumentationRegistry.getInstrumentation().targetContext,
    ).get(20, TimeUnit.SECONDS)

    private fun waitForClosedCamera() {
        val info = provider().getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA)
        compose.waitUntil(10_000) {
            var closed = false
            compose.runOnUiThread { closed = info.cameraState.value?.type == CameraState.Type.CLOSED }
            closed
        }
    }
}
