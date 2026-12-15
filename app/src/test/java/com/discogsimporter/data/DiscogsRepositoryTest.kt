package com.discogsimporter.data

import com.discogsimporter.data.remote.DiscogsClient
import com.discogsimporter.data.remote.DiscogsException
import com.discogsimporter.data.repository.DiscogsReleaseRepository
import com.discogsimporter.data.repository.ReleaseRepository
import com.discogsimporter.domain.model.MediaFormat
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DiscogsRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: ReleaseRepository
    private var credential: String? = "test-credential"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        repository = DiscogsReleaseRepository(
            DiscogsClient.create({ credential }, server.url("/")),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `text search authenticates and maps release metadata and pagination`() = runTest {
        respond(
            """{
              "pagination":{"page":2,"pages":3,"per_page":10,"items":25},
              "results":[{"id":42,"title":"Artist - Album - Deluxe","year":"1994",
                "format":["Vinyl","LP"],"label":["Label"],"catno":"CAT-1","country":"US",
                "unknown_future_field":true}]
            }""",
        )
        val result = repository.searchPage(" Artist & Album ", MediaFormat.VINYL, 2, 10)
        val release = result.releases.single()
        assertEquals("Artist", release.artist)
        assertEquals("Album - Deluxe", release.title)
        assertEquals(1994, release.year)
        assertEquals("Label", release.label)
        assertEquals("CAT-1", release.catalogNumber)
        assertEquals("US", release.country)
        assertEquals(25, result.totalResults)
        assertTrue(result.hasNextPage)
        val request = takeRequest()
        assertEquals("Discogs token=test-credential", request.getHeader("Authorization"))
        assertTrue(request.getHeader("User-Agent")!!.startsWith("DiscogsImporter/"))
        assertEquals("/database/search", request.requestUrl!!.encodedPath)
        assertEquals("Artist & Album", request.requestUrl!!.queryParameter("q"))
        assertEquals("release", request.requestUrl!!.queryParameter("type"))
        assertEquals("Vinyl", request.requestUrl!!.queryParameter("format"))
        assertEquals("2", request.requestUrl!!.queryParameter("page"))
        assertEquals("10", request.requestUrl!!.queryParameter("per_page"))
        assertFalse(request.path!!.contains("test-credential"))
    }

    @Test
    fun `barcode search preserves leading zero and uses barcode parameter`() = runTest {
        respond(emptySearch)
        repository.searchBarcode("0 12345-67890 5", MediaFormat.CD)
        val url = takeRequest().requestUrl!!
        assertEquals("012345678905", url.queryParameter("barcode"))
        assertEquals(null, url.queryParameter("q"))
        assertEquals("CD", url.queryParameter("format"))
    }

    @Test
    fun `unsupported formats and master records are excluded and mixed media preserved`() = runTest {
        respond(
            """{"pagination":{"page":1,"pages":1,"items":4},"results":[
              {"id":1,"title":"Artist - Digital","format":["File"]},
              {"id":2,"title":"Artist - Master","type":"master","format":["Vinyl"]},
              {"id":3,"title":"Compilation","format":["CD","Cassette"],"year":"unknown"},
              {"id":3,"title":"Compilation","format":["CD"]}
            ]}""",
        )
        val releases = repository.search("Compilation")
        assertEquals(1, releases.size)
        assertEquals("", releases.single().artist)
        assertEquals(null, releases.single().year)
        assertEquals(setOf(MediaFormat.CD, MediaFormat.CASSETTE), releases.single().formats)
    }

    @Test
    fun `requested format is primary for mixed media`() = runTest {
        respond(
            """{"pagination":{},"results":[
              {"id":1,"title":"A - B","format":["Vinyl","CD"]},
              {"id":2,"title":"C - D","format":["Cassette"]}
            ]}""",
        )
        assertEquals(MediaFormat.CD, repository.search("A", MediaFormat.CD).single().format)
    }

    @Test
    fun `details use separate artist and title fields`() = runTest {
        respond(
            """{"id":42,"title":"Album","artists":[{"name":"A","join":"&"},{"name":"B"}],
              "formats":[{"name":"CD"},{"name":"Vinyl"}],"year":0,
              "labels":[{"name":"Label","catno":"CAT-2"}],"country":"UK"}""",
        )
        val release = repository.getRelease(42)
        assertEquals("A & B", release.artist)
        assertEquals("Album", release.title)
        assertEquals(null, release.year)
        assertEquals(setOf(MediaFormat.CD, MediaFormat.VINYL), release.formats)
        assertEquals("/releases/42", takeRequest().path)
    }

    @Test
    fun `unsupported detail format reports clear failure`() = runTest {
        respond("""{"id":42,"title":"Digital","formats":[{"name":"File"}]}""")
        expect<DiscogsException.UnsupportedFormat> { repository.getRelease(42) }
    }

    @Test
    fun `folders resolve identity and omit read-only All folder`() = runTest {
        respond(identity)
        respond("""{"folders":[{"id":0,"name":"All"},{"id":1,"name":"Uncategorized","count":3}]}""")
        val folders = repository.getCollectionFolders()
        assertEquals(1L, folders.single().id)
        assertEquals(3, folders.single().count)
        assertEquals("/oauth/identity", takeRequest().path)
        assertEquals("/users/collector/collection/folders", takeRequest().path)
    }

    @Test
    fun `addition returns instance receipt and posts to chosen folder`() = runTest {
        respond(identity)
        respond("""{"instance_id":123,"resource_url":"ignored"}""", 201)
        val added = repository.addToCollection(42, 7)
        assertEquals(42L, added.releaseId)
        assertEquals(123L, added.instanceId)
        assertEquals(7L, added.folderId)
        takeRequest()
        val post = takeRequest()
        assertEquals("POST", post.method)
        assertEquals("/users/collector/collection/folders/7/releases/42", post.path)
    }

    @Test
    fun `changed credentials resolve identity again`() = runTest {
        respond(identity)
        respond("""{"instance_id":1}""", 201)
        repository.addToCollection(42)
        credential = "new-test-credential"
        respond("""{"id":2,"username":"other"}""")
        respond("""{"instance_id":2}""", 201)
        repository.addToCollection(42)
        takeRequest()
        takeRequest()
        assertEquals("/oauth/identity", takeRequest().path)
        val post = takeRequest()
        assertEquals("Discogs token=new-test-credential", post.getHeader("Authorization"))
        assertEquals("/users/other/collection/folders/1/releases/42", post.path)
    }

    @Test
    fun `missing and invalid credentials fail before sending HTTP`() = runTest {
        for (invalid in listOf(null, "", " \n ", "invalid\nheader")) {
            credential = invalid
            expect<DiscogsException.AuthenticationRequired> { repository.search("Album") }
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `bad input is rejected before network access`() = runTest {
        expect<IllegalArgumentException> { repository.search(" ") }
        expect<IllegalArgumentException> { repository.searchBarcode("abc") }
        expect<IllegalArgumentException> { repository.searchPage("A", page = 0) }
        expect<IllegalArgumentException> { repository.searchPage("A", perPage = 101) }
        expect<IllegalArgumentException> { repository.getRelease(-1) }
        expect<IllegalArgumentException> { repository.addToCollection(1, 0) }
        expect<IllegalArgumentException> { repository.addToCollection(0) }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `HTTP failures become safe typed errors`() = runTest {
        val statuses = mapOf(
            401 to DiscogsException.AuthenticationRequired::class.java,
            403 to DiscogsException.Forbidden::class.java,
            404 to DiscogsException.NotFound::class.java,
            422 to DiscogsException.Http::class.java,
            500 to DiscogsException.Http::class.java,
        )
        for ((code, type) in statuses) {
            respond("""{"message":"sensitive response text"}""", code)
            val error = expect<DiscogsException> { repository.search("Album") }
            assertEquals(type, error.javaClass)
            assertFalse(error.toString().contains("sensitive"))
        }
    }

    @Test
    fun `rate limits expose retry-after without retrying`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))
        val error = expect<DiscogsException.RateLimited> { repository.search("Album") }
        assertEquals(60L, error.retryAfterSeconds)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `malformed or incomplete JSON is an invalid response`() = runTest {
        for (body in listOf("{invalid", """{"results":[]}""")) {
            respond(body)
            expect<DiscogsException.InvalidResponse> { repository.search("Album") }
        }
    }

    @Test
    fun `connection failure is mapped to network error`() = runTest {
        server.shutdown()
        expect<DiscogsException.Network> { repository.search("Album") }
    }

    @Test
    fun `POST 503 is not replayed even with immediate retry-after`() = runTest {
        respond(identity)
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"))
        respond("""{"instance_id":999}""", 201)
        expect<DiscogsException.CollectionUpdateUncertain> { repository.addToCollection(42) }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `empty successful responses are handled explicitly`() = runTest {
        respond("", 204)
        expect<DiscogsException.InvalidResponse> { repository.search("Album") }
        respond(identity)
        respond("", 204)
        expect<DiscogsException.CollectionUpdateUncertain> { repository.addToCollection(42) }
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `lost POST response is uncertain and never replayed`() = runTest {
        respond(identity)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        expect<DiscogsException.CollectionUpdateUncertain> { repository.addToCollection(42) }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `unreadable mutation response is uncertain not a safe retry`() = runTest {
        respond(identity)
        respond("""{}""", 201)
        expect<DiscogsException.CollectionUpdateUncertain> { repository.addToCollection(42) }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `failed identity prevents collection mutation`() = runTest {
        respond("{}", 401)
        expect<DiscogsException.AuthenticationRequired> { repository.addToCollection(42) }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `redirects are not followed with credentials`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(302).setHeader("Location", server.url("/other")),
        )
        val error = expect<DiscogsException.Http> { repository.search("Album") }
        assertEquals(302, error.statusCode)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `cancellation remains cancellation`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val deferred = async { repository.search("Album") }
        testScheduler.runCurrent()
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        deferred.cancelAndJoin()
        assertTrue(deferred.isCancelled)
    }

    private fun respond(body: String, code: Int = 200) {
        server.enqueue(
            MockResponse().setResponseCode(code)
                .setHeader("Content-Type", "application/json")
                .setBody(body),
        )
    }

    private fun takeRequest() = checkNotNull(server.takeRequest(5, TimeUnit.SECONDS))

    private suspend inline fun <reified T : Throwable> expect(block: suspend () -> Any?): T {
        try {
            block()
        } catch (error: Throwable) {
            if (error is T) return error
            throw AssertionError("Expected ${T::class.java.simpleName}, got ${error.javaClass.simpleName}", error)
        }
        throw AssertionError("Expected ${T::class.java.simpleName}")
    }

    private val identity = """{"id":1,"username":"collector"}"""
    private val emptySearch = """{"pagination":{"pages":0,"items":0},"results":[]}"""
}
