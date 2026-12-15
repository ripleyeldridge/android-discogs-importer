package com.discogsimporter.domain.model

/** Retail-only identifiers. QR codes and arbitrary numeric inventory codes are not album barcodes. */
object RetailBarcode {
    enum class Format { UPC_A, UPC_E, EAN_8, EAN_13, ITF_14 }

    fun normalize(raw: String?, format: Format): String? {
        val value = raw?.trim() ?: return null
        if (value.any { it !in '0'..'9' }) return null
        val expanded = when (format) {
            Format.UPC_A -> value.takeIf { it.length == 12 }
            Format.EAN_8 -> value.takeIf { it.length == 8 }
            Format.EAN_13 -> value.takeIf { it.length == 13 }
            Format.ITF_14 -> value.takeIf { it.length == 14 }
            Format.UPC_E -> expandUpce(value)
        } ?: return null
        return expanded.takeIf(::hasValidCheckDigit)
    }

    fun hasValidCheckDigit(value: String): Boolean =
        value.length in setOf(8, 12, 13, 14) && value.all { it in '0'..'9' } &&
            value.reversed().mapIndexed { index, digit ->
                digit.digitToInt() * if (index % 2 == 0) 1 else 3
            }.sum() % 10 == 0

    private fun expandUpce(value: String): String? {
        if (value.length != 8 || value.first() !in "01") return null
        val numberSystem = value.first()
        val digits = value.substring(1, 7)
        val check = value.last()
        return when (val last = digits.last()) {
            '0', '1', '2' -> "$numberSystem${digits.take(2)}${last}0000${digits.substring(2, 5)}$check"
            '3' -> "$numberSystem${digits.take(3)}00000${digits.substring(3, 5)}$check"
            '4' -> "$numberSystem${digits.take(4)}00000${digits[4]}$check"
            else -> "$numberSystem${digits.take(5)}0000$last$check"
        }
    }
}
