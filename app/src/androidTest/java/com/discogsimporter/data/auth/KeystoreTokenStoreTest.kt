package com.discogsimporter.data.auth

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class KeystoreTokenStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val alias = "discogs.instrumentation.test"
    private val fileName = "discogs-instrumentation.enc"
    private fun store() = KeystoreTokenStore(context, alias, fileName)

    @Before
    fun setUp() = runBlocking { store().clear() }

    @After
    fun tearDown() = runBlocking { store().clear() }

    @Test
    fun ciphertextSurvivesNewStoreAndIsRemovedOnDisconnect() = runBlocking {
        store().write("instrumentation-fake-token")
        val bytes = File(context.noBackupFilesDir, fileName).readBytes()
        assertFalse(bytes.toString(Charsets.ISO_8859_1).contains("instrumentation-fake-token"))
        assertEquals("instrumentation-fake-token", store().read())
        store().clear()
        assertNull(store().read())
        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias))
    }

    @Test
    fun corruptCiphertextFailsClosedAndResetRecovers() = runBlocking {
        store().write("instrumentation-fake-token")
        val file = File(context.noBackupFilesDir, fileName)
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        file.writeBytes(bytes)
        try {
            store().read()
            error("Expected secure storage failure")
        } catch (_: TokenStorageException) {
            store().clear()
        }
        store().write("replacement-fake-token")
        assertEquals("replacement-fake-token", store().read())
    }

    @Test
    fun missingKeystoreKeyRequiresReset() = runBlocking {
        store().write("instrumentation-fake-token")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        try {
            store().read()
            error("Expected secure storage failure")
        } catch (_: TokenStorageException) {
            store().clear()
        }
        assertNull(store().read())
    }
}
