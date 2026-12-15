package com.discogsimporter.data.auth

import com.discogsimporter.data.remote.DiscogsApi
import com.discogsimporter.data.remote.DiscogsClient
import com.discogsimporter.data.remote.DiscogsException
import com.discogsimporter.data.repository.DiscogsReleaseRepository
import com.discogsimporter.data.repository.ReleaseRepository
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException

class DiscogsSession(val username: String, val repository: ReleaseRepository)

interface AccountSessions {
    suspend fun restore(): DiscogsSession?
    suspend fun connect(token: String): DiscogsSession
    suspend fun disconnect()
}

class DiscogsSessions(
    private val store: TokenStore,
    private val apiFactory: (String) -> DiscogsApi = { credential -> DiscogsClient.create { credential } },
) : AccountSessions {
    private val mutex = Mutex()

    override suspend fun restore(): DiscogsSession? = mutex.withLock {
        val token = store.read() ?: return@withLock null
        try {
            validate(token)
        } catch (exception: DiscogsException.AuthenticationRequired) {
            store.clear()
            throw exception
        }
    }

    override suspend fun connect(token: String): DiscogsSession = mutex.withLock {
        val candidate = token.trim()
        if (!validToken(candidate)) throw DiscogsException.AuthenticationRequired()
        val session = validate(candidate)
        store.write(candidate)
        session
    }

    override suspend fun disconnect() = mutex.withLock { store.clear() }

    private suspend fun validate(token: String): DiscogsSession {
        try {
            // Each API instance captures one immutable token, never a mutable global credential.
            val api = apiFactory(token)
            val response = api.identity()
            if (!response.isSuccessful) {
                val retryAfter = response.headers()["Retry-After"]?.toLongOrNull()?.coerceAtLeast(0)
                response.errorBody()?.close()
                throw when (response.code()) {
                    401 -> DiscogsException.AuthenticationRequired()
                    403 -> DiscogsException.Forbidden()
                    429 -> DiscogsException.RateLimited(retryAfter)
                    else -> DiscogsException.Http(response.code())
                }
            }
            val username = response.body()?.username?.takeIf { it.isNotBlank() }
                ?: throw DiscogsException.InvalidResponse()
            return DiscogsSession(username, DiscogsReleaseRepository(api))
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: DiscogsException) {
            throw exception
        } catch (exception: SerializationException) {
            throw DiscogsException.InvalidResponse()
        } catch (exception: IOException) {
            throw DiscogsException.Network()
        }
    }
}
