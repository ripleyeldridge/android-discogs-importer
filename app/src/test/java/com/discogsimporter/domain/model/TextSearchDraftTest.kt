package com.discogsimporter.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSearchDraftTest {
    @Test
    fun `appended words are separated by exactly one space`() {
        assertEquals("Miles", TextSearchDraft.appendText("", "Miles"))
        assertEquals("Miles Davis", TextSearchDraft.appendText("Miles", "Davis"))
        assertEquals("Kind of Blue", TextSearchDraft.appendText("  Kind of  ", "  Blue "))
        assertEquals("Miles Davis", TextSearchDraft.appendText("Miles Davis", " \t "))
        assertEquals("The The", TextSearchDraft.appendText("The", "The"))
    }

    @Test
    fun `append preserves existing edits and field length limit`() {
        assertEquals("Miles Davis Quartet", TextSearchDraft.appendText("Miles Davis", "Quartet"))
        assertTrue(TextSearchDraft.appendText("x".repeat(199), "additional text").length <= 200)
    }

    @Test
    fun `lines are cleaned and deduplicated without guessing artist or title`() {
        val draft = TextSearchDraft.fromLines(
            listOf("  Björk  ", "BJÖRK", "", "---", "  Post\t  Album ", "12345"),
        )
        assertEquals(listOf("Björk", "Post Album", "12345"), draft.lines)
        assertEquals("", draft.artist)
        assertEquals("", draft.title)
        assertEquals("", draft.query)
    }

    @Test
    fun `only selected edited fields are included in search`() {
        val draft = TextSearchDraft(
            lines = listOf("Artist", "Album", "Copyright", "Track listing"),
            artist = "  Björk\u00a0 ",
            title = "  Post\n Deluxe  ",
        )
        assertEquals("Björk Post Deluxe", draft.query)
        assertEquals("Post", draft.copy(artist = "", title = "Post").query)
        assertEquals("Artist", draft.copy(artist = "Artist", title = "").query)
    }

    @Test
    fun `large captures and edited fields are bounded`() {
        val draft = TextSearchDraft.fromLines((1..100).map { "$it " + "x".repeat(500) })
        assertEquals(30, draft.lines.size)
        assertTrue(draft.lines.all { it.length <= 200 })
        assertTrue(draft.copy(artist = "x".repeat(1000), title = "y".repeat(1000)).query.length <= 401)
    }

    @Test
    fun `unreadable captures do not become search suggestions`() {
        assertTrue(TextSearchDraft.fromLines(listOf("", " \n\t ", "---", "\u0000")).lines.isEmpty())
    }
}
