package com.discogsimporter.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaFormatTest {
    @Test
    fun `supported formats use Discogs search values`() {
        assertEquals(
            listOf("Vinyl", "Cassette", "CD"),
            MediaFormat.entries.map { it.discogsValue },
        )
    }
}
