package com.discogsimporter.data.auth

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Versioned authenticated envelope: [version][12-byte random IV][ciphertext and 128-bit tag]. */
internal class TokenCipher(private val key: () -> SecretKey) {
    fun encrypt(token: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad)
        val plaintext = token.toByteArray(Charsets.UTF_8)
        return try {
            check(cipher.iv.size == 12)
            byteArrayOf(1) + cipher.iv + cipher.doFinal(plaintext)
        } finally {
            plaintext.fill(0)
        }
    }

    fun decrypt(envelope: ByteArray): String {
        if (envelope.size !in 30..1024 || envelope[0] != 1.toByte()) {
            throw GeneralSecurityException("Invalid credential envelope")
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, envelope, 1, 12))
        cipher.updateAAD(aad)
        val plaintext = cipher.doFinal(envelope, 13, envelope.size - 13)
        return try {
            plaintext.toString(Charsets.UTF_8)
        } finally {
            plaintext.fill(0)
        }
    }

    private val aad = "com.discogsimporter.token.v1".toByteArray(Charsets.UTF_8)
}
