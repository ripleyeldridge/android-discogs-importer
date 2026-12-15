package com.discogsimporter.feature.scanner

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.discogsimporter.ui.theme.DiscogsImporterTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CameraPermissionHelpTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun firstRequestExplainsCameraAccessAndRequiresUserAction() {
        var requests = 0
        compose.setContent {
            DiscogsImporterTheme {
                CameraPermissionHelp(false, onRequest = { requests++ }, onSettings = {})
            }
        }
        assertEquals(0, requests)
        compose.onNodeWithText("Allow camera").assertIsDisplayed().performClick()
        assertEquals(1, requests)
    }

    @Test
    fun permanentDenialOffersSettingsInsteadOfRepeatedPermissionPrompts() {
        var settings = 0
        compose.setContent {
            DiscogsImporterTheme {
                CameraPermissionHelp(true, onRequest = {}, onSettings = { settings++ })
            }
        }
        compose.onNodeWithText("Allow camera").assertDoesNotExist()
        compose.onNodeWithText("Open app settings").performClick()
        assertEquals(1, settings)
    }
}
