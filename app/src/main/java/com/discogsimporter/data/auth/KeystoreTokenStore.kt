package com.discogsimporter.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class KeystoreTokenStore internal constructor(
    context: Context,
    private val alias: String,
    fileName: String,
) : TokenStore {
    constructor(context: Context) : this(context, "discogs.account.aes.v1", "discogs-account.enc")

    private val file = AtomicFile(File(context.applicationContext.noBackupFilesDir, fileName))
    private val mutex = Mutex()
    private val cipher = TokenCipher(::getOrCreateKey)

    override suspend fun read(): String? = storage {
        if (!storedFileExists()) return@storage null
        val envelope = file.openRead().use { stream ->
            val bytes = ByteArray(1025)
            var size = 0
            while (size < bytes.size) {
                val count = stream.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
            if (size > 1024) throw TokenStorageException()
            bytes.copyOf(size)
        }
        cipher.decrypt(envelope).also { if (!validToken(it)) throw TokenStorageException() }
    }

    private fun storedFileExists(): Boolean =
        file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()

    override suspend fun write(token: String) = storage {
        require(validToken(token)) { "Invalid token" }
        val encrypted = cipher.encrypt(token)
        val output = file.startWrite()
        try {
            output.write(encrypted)
            file.finishWrite(output)
        } catch (exception: Exception) {
            file.failWrite(output)
            throw exception
        }
    }

    override suspend fun clear() = storage {
        // Destroy the key first: even a failed file deletion leaves no decryptable credential.
        keyStore().deleteEntry(alias)
        file.delete()
        if (storedFileExists()) throw TokenStorageException()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        (keyStore().getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    private suspend fun <T> storage(block: () -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                block()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                // Do not attach a cause that may expose sensitive input or platform internals.
                throw TokenStorageException()
            }
        }
    }
}

internal fun validToken(token: String): Boolean =
    token.length in 1..512 &&
        token.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "-._~" }
