package com.discogsimporter.data.auth

import com.discogsimporter.data.remote.DiscogsClient
import com.discogsimporter.data.remote.DiscogsException
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DiscogsSessionsTest {
    private lateinit var server: MockWebServer
    private lateinit var store: MemoryTokenStore
    private lateinit var sessions: DiscogsSessions

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        store = MemoryTokenStore()
        sessions = DiscogsSessions(store) { token -> DiscogsClient.create({ token }, server.url("/")) }
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `connect validates identity before saving and trims input`() = runTest {
        identity()
        val session = sessions.connect(" fake-token ")
        assertEquals("collector", session.username)
        assertEquals("fake-token", store.saved)
        assertEquals("/oauth/identity", server.takeRequest().path)
    }

    @Test
    fun `invalid candidate never overwrites a previously saved token`() = runTest {
        store.saved = "previous-fake-token"
        server.enqueue(MockResponse().setResponseCode(401))
        try {
            sessions.connect("bad-token")
            error("Expected authentication failure")
        } catch (_: DiscogsException.AuthenticationRequired) {
            assertEquals("previous-fake-token", store.saved)
        }
    }

    @Test
    fun `restore empty store makes no network request`() = runTest {
        assertNull(sessions.restore())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `restored revoked token is removed`() = runTest {
        store.saved = "revoked-fake-token"
        server.enqueue(MockResponse().setResponseCode(401))
        try {
            sessions.restore()
            error("Expected authentication failure")
        } catch (_: DiscogsException.AuthenticationRequired) {
            assertNull(store.saved)
        }
    }

    @Test
    fun `transient restore failure preserves saved credential`() = runTest {
        store.saved = "fake-token"
        server.enqueue(MockResponse().setResponseCode(503))
        try {
            sessions.restore()
            error("Expected server failure")
        } catch (_: DiscogsException.Http) {
            assertEquals("fake-token", store.saved)
        }
    }

    @Test
    fun `disconnect clears persistence`() = runTest {
        store.saved = "fake-token"
        sessions.disconnect()
        assertNull(store.saved)
    }

    @Test
    fun `storage failure prevents successful connection`() = runTest {
        store.failWrites = true
        identity()
        try {
            sessions.connect("fake-token")
            error("Expected storage failure")
        } catch (error: TokenStorageException) {
            assertFalse(error.toString().contains("fake-token"))
            assertNull(store.saved)
        }
    }

    @Test
    fun `clients stay bound to original session credentials`() = runTest {
        identity()
        val first = sessions.connect("first-fake-token")
        identity()
        sessions.connect("second-fake-token")
        server.enqueue(MockResponse().setBody("""{"pagination":{},"results":[]}"""))
        first.repository.search("Album")
        server.takeRequest()
        server.takeRequest()
        val request = server.takeRequest()
        assertTrue(request.getHeader("Authorization")!!.contains("first-fake-token"))
    }

    private fun identity() {
        server.enqueue(MockResponse().setBody("""{"id":1,"username":"collector"}"""))
    }

    private class MemoryTokenStore : TokenStore {
        var saved: String? = null
        var failWrites = false
        override suspend fun read(): String? = saved
        override suspend fun write(token: String) {
            if (failWrites) throw TokenStorageException()
            saved = token
        }
        override suspend fun clear() { saved = null }
    }
}
