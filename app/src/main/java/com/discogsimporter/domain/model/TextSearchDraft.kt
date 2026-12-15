package com.discogsimporter.domain.model

enum class ScannerMode { BARCODE, TEXT }

/** OCR lines are suggestions, never inferred artist/title facts or automatic searches. */
data class TextSearchDraft(
    val lines: List<String>,
    val artist: String = "",
    val title: String = "",
) {
    val query: String
        get() = listOf(cleanText(artist), cleanText(title)).filter { it.isNotEmpty() }.joinToString(" ")

    companion object {
        private val whitespace = Regex("[\\p{Z}\\s]+")

        fun appendText(existing: String, addition: String): String =
            cleanText(listOf(cleanText(existing), cleanText(addition)).filter { it.isNotEmpty() }.joinToString(" "))

        fun cleanText(text: String): String = text
            .replace(whitespace, " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(200)

        fun fromLines(lines: List<String>): TextSearchDraft = TextSearchDraft(
            lines = lines.asSequence().map(::cleanText)
                .filter { line -> line.any { it.isLetterOrDigit() } }
                .distinctBy { it.lowercase(java.util.Locale.ROOT) }
                .take(30)
                .toList(),
        )
    }
}
