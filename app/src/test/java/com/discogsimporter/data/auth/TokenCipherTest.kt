package com.discogsimporter.data.auth

import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class TokenCipherTest {
    private fun cipher(): TokenCipher {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return TokenCipher { key }
    }

    @Test
    fun `encryption round trips without plaintext and uses fresh IVs`() {
        val cipher = cipher()
        val first = cipher.encrypt("fake-token-for-test")
        val second = cipher.encrypt("fake-token-for-test")
        assertEquals("fake-token-for-test", cipher.decrypt(first))
        assertFalse(first.contentEquals(second))
        assertFalse(first.toString(Charsets.ISO_8859_1).contains("fake-token-for-test"))
    }

    @Test
    fun `tampered ciphertext is rejected`() {
        val cipher = cipher()
        val bytes = cipher.encrypt("fake-token")
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(bytes) }
    }

    @Test
    fun `wrong key is rejected`() {
        val bytes = cipher().encrypt("fake-token")
        assertThrows(GeneralSecurityException::class.java) { cipher().decrypt(bytes) }
    }

    @Test
    fun `invalid versions and truncated envelopes are rejected`() {
        val cipher = cipher()
        for (bytes in listOf(byteArrayOf(), byteArrayOf(1, 2), ByteArray(30) { 2 })) {
            assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(bytes) }
        }
    }

    @Test
    fun `token format validation rejects header injection and excessive input`() {
        assertFalse(validToken(""))
        assertFalse(validToken("abc\ninjected"))
        assertFalse(validToken("a".repeat(513)))
        assertFalse(validToken("abc token"))
    }
}
