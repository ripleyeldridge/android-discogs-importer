package com.discogsimporter.feature.scanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.discogsimporter.domain.model.TextSearchDraft
import com.discogsimporter.ui.theme.DiscogsImporterTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TextReviewDialogTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun lineAssignmentAndEditsAreReviewedBeforeSearch() {
        var draft by mutableStateOf(TextSearchDraft.fromLines(listOf("MILES DAVIS", "KIND OF BLUE")))
        var searches = 0
        compose.setContent {
            DiscogsImporterTheme {
                TextReviewDialog(
                    draft, { draft = draft.copy(artist = it) }, { draft = draft.copy(title = it) },
                    { searches++ }, {}, {},
                )
            }
        }
        compose.onNodeWithText("Search Discogs").assertIsNotEnabled()
        compose.onNodeWithTag("text_review").performScrollToNode(hasTestTag("text_line_0"))
        compose.onNode(hasText("Add to artist") and hasAnyAncestor(hasTestTag("text_line_0"))).performClick()
        compose.onNodeWithTag("text_review").performScrollToNode(hasTestTag("text_line_1"))
        compose.onNode(hasText("Add to title") and hasAnyAncestor(hasTestTag("text_line_1"))).performClick()
        assertEquals(0, searches)
        assertEquals("MILES DAVIS KIND OF BLUE", draft.query)
        compose.onNodeWithTag("text_review").performScrollToNode(hasText("Artist"))
        compose.onNodeWithText("Artist").performTextReplacement("Miles Davis")
        compose.onNodeWithText("Search Discogs").performClick()
        assertEquals(1, searches)
        assertEquals("Miles Davis KIND OF BLUE", draft.query)
    }

    @Test
    fun separateWordsAppendToEachFieldWithSpaces() {
        var draft by mutableStateOf(
            TextSearchDraft.fromLines(listOf("Miles", "Davis", "Kind", "of", "Blue")),
        )
        compose.setContent {
            DiscogsImporterTheme {
                TextReviewDialog(
                    draft, { draft = draft.copy(artist = it) }, { draft = draft.copy(title = it) },
                    {}, {}, {},
                )
            }
        }
        fun add(index: Int, label: String) {
            compose.onNodeWithTag("text_review").performScrollToNode(hasTestTag("text_line_$index"))
            compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("text_line_$index"))).performClick()
        }
        add(0, "Add to artist")
        add(1, "Add to artist")
        add(2, "Add to title")
        add(3, "Add to title")
        add(4, "Add to title")
        assertEquals("Miles Davis", draft.artist)
        assertEquals("Kind of Blue", draft.title)
        assertEquals("Miles Davis Kind of Blue", draft.query)
    }

    @Test
    fun cancelAndRetakeNeverSearch() {
        var cancels = 0
        var retakes = 0
        var searches = 0
        compose.setContent {
            DiscogsImporterTheme {
                TextReviewDialog(
                    TextSearchDraft(listOf("Artist")), {}, {}, { searches++ }, { retakes++ }, { cancels++ },
                )
            }
        }
        compose.onNodeWithText("Retake").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, retakes)
        assertEquals(1, cancels)
        assertEquals(0, searches)
    }
}
