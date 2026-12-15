package com.discogsimporter

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.discogsimporter.data.auth.AccountSessions
import com.discogsimporter.data.auth.DiscogsSession
import com.discogsimporter.data.repository.ReleaseRepository
import com.discogsimporter.domain.model.CollectionAddition
import com.discogsimporter.domain.model.CollectionFolder
import com.discogsimporter.domain.model.MediaFormat
import com.discogsimporter.domain.model.Release
import com.discogsimporter.domain.model.ReleaseSearchPage
import com.discogsimporter.feature.home.HomeScreen
import com.discogsimporter.feature.home.HomeViewModel
import com.discogsimporter.feature.scanner.BarcodeFixtures
import com.discogsimporter.feature.scanner.RetailBarcodeDecoder
import com.discogsimporter.feature.scanner.AlbumTextRecognizer
import com.discogsimporter.feature.scanner.TextImageFixtures
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import java.util.concurrent.TimeUnit
import com.discogsimporter.ui.theme.DiscogsImporterTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountFlowTest {
    @get:Rule
    val compose = createComposeRule()
    private val repository = FakeRepository()
    private lateinit var screenModel: HomeViewModel
    private val sessions = object : AccountSessions {
        override suspend fun restore(): DiscogsSession? = null
        override suspend fun connect(token: String) = DiscogsSession("test-collector", repository)
        override suspend fun disconnect() = Unit
    }

    @Test
    fun tokenEntryIsMaskedAndNeverRestored() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Content() }
        compose.onNodeWithText("Connect").assertIsNotEnabled()
        compose.onNodeWithText("Personal access token").performTextInput("ui-fake-token")
        compose.onNodeWithText("Personal access token")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Connect").assertIsNotEnabled()
    }

    @Test
    fun searchRequiresExplicitReviewAndConfirmationBeforeAdding() {
        compose.setContent { Content() }
        compose.onNodeWithText("Personal access token").performTextInput("ui-fake-token")
        compose.onNodeWithText("Connect").performScrollTo().performClick()
        compose.onNodeWithText("Artist or album title").performScrollTo().performTextInput("Album")
        compose.onNodeWithText("Search").performScrollTo().performClick()
        compose.onNodeWithTag("home_list").performScrollToNode(hasText("Review release"))
        compose.onNodeWithText("Review release").performClick()
        compose.onNodeWithText("Confirm this release").assertIsDisplayed()
        assertEquals(0, repository.addCount)
        compose.onNodeWithText("Add to collection").performClick()
        compose.onNodeWithTag("home_list")
            .performScrollToNode(hasText("Release added to your Discogs collection."))
        compose.onNodeWithText("Release added to your Discogs collection.").assertIsDisplayed()
        assertEquals(1, repository.addCount)
    }

    @Test
    fun decodedCameraResultSearchesDiscogsWithoutAutomaticallyAdding() {
        val code = RetailBarcodeDecoder().use {
            Tasks.await(
                it.decode(
                    InputImage.fromBitmap(
                        BarcodeFixtures.barcode("012345678905", BarcodeFormat.UPC_A), 0,
                    ),
                ),
                30, TimeUnit.SECONDS,
            ).single()
        }
        compose.setContent { Content() }
        compose.onNodeWithText("Personal access token").performTextInput("ui-fake-token")
        compose.onNodeWithText("Connect").performScrollTo().performClick()
        compose.onNodeWithText("Scan barcode").performScrollTo().performClick()
        // Feed the real bundled decoder's result through the same callback used by CameraX.
        compose.runOnUiThread { screenModel.barcodeScanned(code) }
        compose.onNodeWithTag("home_list").performScrollToNode(hasText("Review release"))
        assertEquals("012345678905", repository.searchedBarcode)
        assertEquals(0, repository.addCount)
        compose.onNodeWithText("Review release").performClick()
        compose.onNodeWithText("Confirm this release").assertIsDisplayed()
    }

    @Test
    fun recognizedTextRequiresEditedReviewBeforeSearch() {
        val lines = AlbumTextRecognizer().use {
            Tasks.await(it.recognize(InputImage.fromBitmap(TextImageFixtures.album(), 0)), 30, TimeUnit.SECONDS)
        }
        compose.setContent { Content() }
        compose.onNodeWithText("Personal access token").performTextInput("ui-fake-token")
        compose.onNodeWithText("Connect").performScrollTo().performClick()
        compose.onNodeWithTag("home_list").performScrollToNode(hasText("Scan artist/title"))
        compose.onNodeWithText("Scan artist/title").performClick()
        compose.runOnUiThread { screenModel.textCaptured(lines) }
        compose.onNodeWithText("Review recognized text").assertIsDisplayed()
        compose.onNodeWithText("Search Discogs").assertIsNotEnabled()
        assertEquals(null, repository.searchedQuery)
        compose.onNodeWithText("Artist").performTextReplacement("Miles Davis")
        compose.onNodeWithTag("text_review").performScrollToNode(hasText("Album title"))
        compose.onNodeWithText("Album title").performTextReplacement("Kind of Blue")
        compose.onNodeWithText("Search Discogs").performClick()
        compose.onNodeWithTag("home_list").performScrollToNode(hasText("Review release"))
        assertEquals("Miles Davis Kind of Blue", repository.searchedQuery)
        assertEquals(null, repository.searchedBarcode)
        assertEquals(0, repository.addCount)
    }

    @Test
    fun disconnectReturnsToTokenEntry() {
        compose.setContent { Content() }
        compose.onNodeWithText("Personal access token").performTextInput("ui-fake-token")
        compose.onNodeWithText("Connect").performScrollTo().performClick()
        compose.onNodeWithText("Disconnect and forget token").performScrollTo().performClick()
        compose.onNodeWithText("Personal access token").performScrollTo().assertIsDisplayed()
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        val model = remember { HomeViewModel(sessions).also { screenModel = it } }
        val state by model.state.collectAsState()
        DiscogsImporterTheme { HomeScreen(state, model) }
    }

    private class FakeRepository : ReleaseRepository {
        private val release = Release(42, "Album", "Artist", MediaFormat.CD)
        var addCount = 0
        var searchedBarcode: String? = null
        var searchedQuery: String? = null
        override suspend fun search(query: String, format: MediaFormat?) = listOf(release)
        override suspend fun searchPage(query: String, format: MediaFormat?, page: Int, perPage: Int): ReleaseSearchPage {
            searchedQuery = query
            return ReleaseSearchPage(listOf(release), page, 1, perPage, 1)
        }
        override suspend fun searchBarcode(barcode: String, format: MediaFormat?, page: Int, perPage: Int): ReleaseSearchPage {
            searchedBarcode = barcode
            return searchPage(barcode, format, page, perPage)
        }
        override suspend fun getRelease(releaseId: Long) = release
        override suspend fun getCollectionFolders() = listOf(CollectionFolder(1, "Uncategorized", 0))
        override suspend fun addToCollection(releaseId: Long, folderId: Long): CollectionAddition {
            addCount++
            return CollectionAddition(releaseId, 1, folderId)
        }
    }
}
