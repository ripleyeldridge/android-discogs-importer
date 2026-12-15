package com.discogsimporter.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetailBarcodeTest {
    @Test
    fun `valid retail codes preserve all leading zeros`() {
        val examples = mapOf(
            RetailBarcode.Format.UPC_A to "012345678905",
            RetailBarcode.Format.EAN_13 to "0012345678905",
            RetailBarcode.Format.EAN_8 to "96385074",
            RetailBarcode.Format.ITF_14 to "10012345000017",
        )
        for ((format, value) in examples) {
            assertEquals(value, RetailBarcode.normalize(value, format))
        }
    }

    @Test
    fun `UPC-E expands to full UPC-A including number system and check digit`() {
        assertEquals("042100005264", RetailBarcode.normalize("04252614", RetailBarcode.Format.UPC_E))
    }

    @Test
    fun `all UPC-E expansion branches produce the expected full identifier`() {
        val examples = mapOf(
            "0123450" to "01200000345",
            "0123451" to "01210000345",
            "0123452" to "01220000345",
            "0123453" to "01230000045",
            "0123454" to "01234000005",
            "0123455" to "01234500005",
            "1123459" to "11234500009",
        )
        for ((short, full) in examples) {
            val check = (0..9).first { RetailBarcode.hasValidCheckDigit(full + it) }
            assertEquals(full + check, RetailBarcode.normalize(short + check, RetailBarcode.Format.UPC_E))
        }
    }

    @Test
    fun `bad checksums and wrong lengths never become scans`() {
        assertNull(RetailBarcode.normalize("012345678906", RetailBarcode.Format.UPC_A))
        assertNull(RetailBarcode.normalize("012345678905", RetailBarcode.Format.EAN_13))
        assertNull(RetailBarcode.normalize("123456", RetailBarcode.Format.UPC_E))
        assertNull(RetailBarcode.normalize("24252614", RetailBarcode.Format.UPC_E))
        assertNull(RetailBarcode.normalize(null, RetailBarcode.Format.UPC_A))
        assertNull(RetailBarcode.normalize("hello", RetailBarcode.Format.UPC_A))
        assertFalse(RetailBarcode.hasValidCheckDigit(""))
        assertFalse(RetailBarcode.hasValidCheckDigit("https://example.com"))
        assertTrue(RetailBarcode.hasValidCheckDigit("012345678905"))
    }
}
