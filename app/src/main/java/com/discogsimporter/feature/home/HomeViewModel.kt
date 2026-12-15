package com.discogsimporter.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.discogsimporter.R
import com.discogsimporter.data.auth.AccountSessions
import com.discogsimporter.data.auth.DiscogsSession
import com.discogsimporter.data.auth.TokenStorageException
import com.discogsimporter.data.remote.DiscogsException
import com.discogsimporter.domain.model.CollectionFolder
import com.discogsimporter.domain.model.MediaFormat
import com.discogsimporter.domain.model.Release
import com.discogsimporter.domain.model.ReleaseSearchPage
import com.discogsimporter.domain.model.RetailBarcode
import com.discogsimporter.domain.model.ScannerMode
import com.discogsimporter.domain.model.TextSearchDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

data class HomeUiState(
    val initializing: Boolean = true,
    val busy: Boolean = false,
    val adding: Boolean = false,
    val username: String? = null,
    val query: String = "",
    val barcodeMode: Boolean = false,
    val format: MediaFormat? = null,
    val searchPage: ReleaseSearchPage? = null,
    val detail: Release? = null,
    val folders: List<CollectionFolder> = emptyList(),
    val folderId: Long = 1,
    val addedIds: Set<Long> = emptySet(),
    val uncertainIds: Set<Long> = emptySet(),
    val notice: Int? = null,
    val scannerVisible: Boolean = false,
    val scannerMode: ScannerMode = ScannerMode.BARCODE,
    val textDraft: TextSearchDraft? = null,
)

class HomeViewModel(private val sessions: AccountSessions) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state = mutableState.asStateFlow()
    private var session: DiscogsSession? = null
    private var operation: Job? = null

    init {
        restore()
    }

    fun restore() = runAction {
        val restored = sessions.restore()
        coroutineContext.ensureActive()
        session = restored
        mutableState.value = HomeUiState(initializing = false, username = restored?.username)
    }

    fun connect(token: String) {
        if (session != null) return
        runAction {
            val connected = sessions.connect(token)
            coroutineContext.ensureActive()
            session = connected
            mutableState.value = HomeUiState(initializing = false, username = connected.username)
        }
    }

    fun scannerModeChanged(mode: ScannerMode) {
        if (state.value.scannerVisible && !state.value.busy) {
            mutableState.update { it.copy(scannerMode = mode, notice = null) }
        }
    }

    fun disconnect() {
        if (state.value.adding) return
        operation?.cancel()
        session = null
        mutableState.value = HomeUiState(initializing = false)
        runAction {
            sessions.disconnect()
            coroutineContext.ensureActive()
            mutableState.update { it.copy(notice = R.string.disconnected) }
        }
    }

    fun queryChanged(query: String) {
        if (!state.value.busy) mutableState.update { it.copy(query = query, searchPage = null, notice = null) }
    }

    fun barcodeModeChanged(barcode: Boolean) {
        if (!state.value.busy) mutableState.update { it.copy(barcodeMode = barcode, searchPage = null) }
    }

    fun formatChanged(format: MediaFormat?) {
        if (!state.value.busy) mutableState.update { it.copy(format = format, searchPage = null) }
    }

    fun openScanner(mode: ScannerMode = ScannerMode.BARCODE) {
        if (session != null && !state.value.busy && state.value.detail == null) {
            mutableState.update { it.copy(scannerVisible = true, scannerMode = mode, textDraft = null, notice = null) }
        }
    }

    fun dismissScanner() {
        mutableState.update { it.copy(scannerVisible = false) }
    }

    fun barcodeScanned(barcode: String) {
        // Callbacks from closing cameras must not overwrite a newer search or disconnected session.
        if (!state.value.scannerVisible || state.value.scannerMode != ScannerMode.BARCODE ||
            state.value.busy || session == null
        ) return
        if (!RetailBarcode.hasValidCheckDigit(barcode)) {
            mutableState.update { it.copy(notice = R.string.invalid_scanned_barcode) }
            return
        }
        mutableState.update {
            it.copy(scannerVisible = false, query = barcode, barcodeMode = true, searchPage = null, notice = null)
        }
        search()
    }

    fun textCaptured(lines: List<String>) {
        if (!state.value.scannerVisible || state.value.scannerMode != ScannerMode.TEXT ||
            state.value.busy || session == null
        ) return
        val draft = TextSearchDraft.fromLines(lines)
        if (draft.lines.isEmpty()) {
            mutableState.update { it.copy(notice = R.string.text_empty) }
            return
        }
        mutableState.update { it.copy(scannerVisible = false, textDraft = draft, notice = null) }
    }

    fun capturedArtistChanged(artist: String) {
        if (!state.value.busy) {
            mutableState.update { it.copy(textDraft = it.textDraft?.copy(artist = artist.take(200))) }
        }
    }

    fun capturedTitleChanged(title: String) {
        if (!state.value.busy) {
            mutableState.update { it.copy(textDraft = it.textDraft?.copy(title = title.take(200))) }
        }
    }

    fun dismissTextReview() {
        mutableState.update { it.copy(textDraft = null) }
    }

    fun searchCapturedText() {
        if (session == null || state.value.busy) return
        val query = state.value.textDraft?.query?.takeIf { it.isNotBlank() } ?: return
        mutableState.update {
            it.copy(textDraft = null, query = query, barcodeMode = false, searchPage = null, notice = null)
        }
        search()
    }

    fun search(page: Int = 1) {
        val repository = session?.repository ?: return
        val input = state.value
        if (input.query.isBlank()) {
            mutableState.update { it.copy(notice = R.string.invalid_search) }
            return
        }
        runAction {
            val result = if (input.barcodeMode) {
                repository.searchBarcode(input.query, input.format, page)
            } else {
                repository.searchPage(input.query, input.format, page)
            }
            coroutineContext.ensureActive()
            mutableState.update { it.copy(searchPage = result) }
        }
    }

    fun review(releaseId: Long) {
        val repository = session?.repository ?: return
        runAction {
            val detail = repository.getRelease(releaseId)
            val folders = repository.getCollectionFolders()
            coroutineContext.ensureActive()
            mutableState.update {
                it.copy(detail = detail, folders = folders, folderId = folders.firstOrNull()?.id ?: 1)
            }
        }
    }

    fun folderChanged(id: Long) {
        if (!state.value.busy && state.value.folders.any { it.id == id }) {
            mutableState.update { it.copy(folderId = id) }
        }
    }

    fun dismissReview() {
        if (!state.value.busy) mutableState.update { it.copy(detail = null) }
    }

    fun addConfirmed() {
        val repository = session?.repository ?: return
        val input = state.value
        val release = input.detail ?: return
        if (release.id in input.addedIds || release.id in input.uncertainIds) return
        if (input.folders.none { it.id == input.folderId }) return
        runAction(adding = true) {
            try {
                repository.addToCollection(release.id, input.folderId)
                coroutineContext.ensureActive()
                mutableState.update {
                    it.copy(detail = null, addedIds = it.addedIds + release.id, notice = R.string.add_success)
                }
            } catch (exception: DiscogsException.CollectionUpdateUncertain) {
                mutableState.update {
                    it.copy(
                        detail = null,
                        uncertainIds = it.uncertainIds + release.id,
                        notice = R.string.update_uncertain,
                    )
                }
            }
        }
    }

    private fun runAction(adding: Boolean = false, block: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, adding = adding, notice = null) }
        operation = viewModelScope.launch {
            try {
                block()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                coroutineContext.ensureActive()
                if (exception is DiscogsException.AuthenticationRequired) {
                    session = null
                    mutableState.value = HomeUiState(initializing = false, busy = true)
                    try {
                        sessions.disconnect()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        mutableState.update { it.copy(notice = R.string.storage_error) }
                    }
                }
                mutableState.update { it.copy(notice = it.notice ?: errorMessage(exception)) }
            } finally {
                // A cancelled operation must not change the state of a subsequent connection.
                if (coroutineContext[Job]?.isActive == true) {
                    mutableState.update { it.copy(initializing = false, busy = false, adding = false) }
                }
            }
        }
    }

    private fun errorMessage(exception: Exception): Int = when (exception) {
        is TokenStorageException -> R.string.storage_error
        is DiscogsException.AuthenticationRequired -> R.string.authentication_error
        is DiscogsException.RateLimited -> R.string.rate_limit_error
        is DiscogsException.Network -> R.string.network_error
        is DiscogsException.Forbidden -> R.string.forbidden_error
        is DiscogsException.NotFound -> R.string.not_found_error
        is DiscogsException.UnsupportedFormat -> R.string.unsupported_format_error
        is IllegalArgumentException -> R.string.invalid_search
        else -> R.string.request_error
    }
}
