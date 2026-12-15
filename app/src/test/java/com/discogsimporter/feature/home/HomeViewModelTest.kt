package com.discogsimporter.feature.home

import com.discogsimporter.R
import com.discogsimporter.data.auth.AccountSessions
import com.discogsimporter.data.auth.DiscogsSession
import com.discogsimporter.data.auth.TokenStorageException
import com.discogsimporter.data.remote.DiscogsException
import com.discogsimporter.data.repository.ReleaseRepository
import com.discogsimporter.domain.model.CollectionAddition
import com.discogsimporter.domain.model.CollectionFolder
import com.discogsimporter.domain.model.MediaFormat
import com.discogsimporter.domain.model.Release
import com.discogsimporter.domain.model.ReleaseSearchPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var sessions: FakeSessions
    private lateinit var repository: FakeRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeRepository()
        sessions = FakeSessions(repository)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `restore exposes username but no credential`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        assertEquals("collector", model.state.value.username)
        assertFalse(model.state.value.toString().contains("fake-token"))
        assertFalse(model.state.value.busy)
    }

    @Test
    fun `connect handles authentication failure and stays signed out`() = runTest {
        sessions.saved = false
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        sessions.failure = DiscogsException.AuthenticationRequired()
        model.connect("fake-token")
        advanceUntilIdle()
        assertNull(model.state.value.username)
        assertEquals(R.string.authentication_error, model.state.value.notice)
        assertFalse(model.state.value.busy)
    }

    @Test
    fun `storage error offers safe recoverable signed-out state`() = runTest {
        sessions.failure = TokenStorageException()
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        assertNull(model.state.value.username)
        assertEquals(R.string.storage_error, model.state.value.notice)
    }

    @Test
    fun `search passes filters and pagination and changing input clears results`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        model.queryChanged("Album")
        model.formatChanged(MediaFormat.CD)
        model.search(2)
        advanceUntilIdle()
        assertEquals(Triple("Album", MediaFormat.CD, 2), repository.lastSearch)
        assertEquals(2, model.state.value.searchPage!!.page)
        model.queryChanged("Other")
        assertNull(model.state.value.searchPage)
    }

    @Test
    fun `barcode search uses barcode method`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        model.queryChanged("012345678905")
        model.barcodeModeChanged(true)
        model.search()
        advanceUntilIdle()
        assertTrue(repository.barcodeCalled)
    }

    @Test
    fun `review alone never adds and confirmation adds only once`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        model.review(42)
        advanceUntilIdle()
        assertEquals(0, repository.addCount)
        assertEquals(42L, model.state.value.detail!!.id)
        model.folderChanged(7)
        model.addConfirmed()
        model.addConfirmed()
        advanceUntilIdle()
        assertEquals(1, repository.addCount)
        assertEquals(7L, repository.lastFolder)
        assertTrue(42L in model.state.value.addedIds)
        assertNull(model.state.value.detail)
    }

    @Test
    fun `uncertain addition blocks repeated adds for session`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        model.review(42)
        advanceUntilIdle()
        repository.addFailure = DiscogsException.CollectionUpdateUncertain()
        model.addConfirmed()
        advanceUntilIdle()
        assertEquals(R.string.update_uncertain, model.state.value.notice)
        assertTrue(42L in model.state.value.uncertainIds)
        model.review(42)
        advanceUntilIdle()
        model.addConfirmed()
        advanceUntilIdle()
        assertEquals(1, repository.addCount)
    }

    @Test
    fun `disconnect cancels search and removes all account data`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        repository.searchGate = CompletableDeferred()
        model.queryChanged("Album")
        model.search()
        runCurrent()
        model.disconnect()
        advanceUntilIdle()
        repository.searchGate!!.complete(Unit)
        advanceUntilIdle()
        assertNull(model.state.value.username)
        assertNull(model.state.value.searchPage)
        assertEquals("", model.state.value.query)
        assertTrue(sessions.disconnected)
        assertFalse(model.state.value.busy)
    }

    @Test
    fun `unauthorized search forgets session and requests reconnect`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        repository.searchFailure = DiscogsException.AuthenticationRequired()
        model.queryChanged("Album")
        model.search()
        advanceUntilIdle()
        assertNull(model.state.value.username)
        assertTrue(sessions.disconnected)
        assertEquals(R.string.authentication_error, model.state.value.notice)
    }

    @Test
    fun `rate limit keeps account and shows safe message`() = runTest {
        val model = HomeViewModel(sessions)
        advanceUntilIdle()
        repository.searchFailure = DiscogsException.RateLimited(60)
        model.queryChanged("Album")
        model.search()
        advanceUntilIdle()
        assertEquals("collector", model.state.value.username)
        assertEquals(R.string.rate_limit_error, model.state.value.notice)
    }

    private class FakeSessions(private val repository: ReleaseRepository) : AccountSessions {
        var saved = true
        var disconnected = false
        var failure: Exception? = null
        override suspend fun restore(): DiscogsSession? {
            failure?.let { throw it }
            return if (saved) DiscogsSession("collector", repository) else null
        }
        override suspend fun connect(token: String): DiscogsSession {
            failure?.let { throw it }
            return DiscogsSession("collector", repository)
        }
        override suspend fun disconnect() { disconnected = true; saved = false }
    }

    private class FakeRepository : ReleaseRepository {
        val release = Release(42, "Album", "Artist", MediaFormat.CD)
        var lastSearch: Triple<String, MediaFormat?, Int>? = null
        var barcodeCalled = false
        var addCount = 0
        var lastFolder: Long? = null
        var addFailure: Exception? = null
        var searchFailure: Exception? = null
        var searchGate: CompletableDeferred<Unit>? = null
        override suspend fun search(query: String, format: MediaFormat?) = listOf(release)
        override suspend fun searchPage(
            query: String, format: MediaFormat?, page: Int, perPage: Int,
        ): ReleaseSearchPage {
            searchGate?.await()
            searchFailure?.let { throw it }
            lastSearch = Triple(query, format, page)
            return ReleaseSearchPage(listOf(release), page, 3, perPage, 101)
        }
        override suspend fun searchBarcode(
            barcode: String, format: MediaFormat?, page: Int, perPage: Int,
        ): ReleaseSearchPage {
            barcodeCalled = true
            return searchPage(barcode, format, page, perPage)
        }
        override suspend fun getRelease(releaseId: Long) = release
        override suspend fun getCollectionFolders() = listOf(
            CollectionFolder(1, "Uncategorized", 0), CollectionFolder(7, "Shelf", 0),
        )
        override suspend fun addToCollection(releaseId: Long, folderId: Long): CollectionAddition {
            addCount++
            lastFolder = folderId
            addFailure?.let { throw it }
            return CollectionAddition(releaseId, 123, folderId)
        }
    }
}
