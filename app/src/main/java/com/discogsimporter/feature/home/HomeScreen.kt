package com.discogsimporter.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.discogsimporter.R
import com.discogsimporter.domain.model.MediaFormat
import com.discogsimporter.domain.model.Release
import com.discogsimporter.feature.scanner.CameraScannerDialog
import com.discogsimporter.feature.scanner.TextReviewDialog
import com.discogsimporter.domain.model.ScannerMode

@Composable
fun HomeScreen(state: HomeUiState, model: HomeViewModel, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding().testTag("home_list"),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.home_intro), style = MaterialTheme.typography.bodyLarge)
            }
            if (state.busy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            state.notice?.let { notice ->
                item {
                    Text(
                        stringResource(notice),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (!state.initializing && state.username == null) {
                item { AccountEntry(state.busy, model::connect) }
                item {
                    FlowRow {
                        TextButton(onClick = model::restore, enabled = !state.busy) {
                            Text(stringResource(R.string.retry_saved_account))
                        }
                        TextButton(onClick = model::disconnect, enabled = !state.busy) {
                            Text(stringResource(R.string.reset_account))
                        }
                    }
                }
            }
            state.username?.let { username ->
                item {
                    Text(stringResource(R.string.connected_as, username))
                    TextButton(onClick = model::disconnect, enabled = !state.adding) {
                        Text(stringResource(R.string.disconnect))
                    }
                }
                item { SearchControls(state, model) }
                state.searchPage?.let { page ->
                    item {
                        Text(stringResource(R.string.results_page, page.page, page.pages.coerceAtLeast(1)))
                        if (page.releases.isEmpty()) Text(stringResource(R.string.no_results))
                    }
                    items(page.releases, key = { it.id }) { release ->
                        ReleaseCard(
                            release = release,
                            busy = state.busy,
                            added = release.id in state.addedIds,
                            uncertain = release.id in state.uncertainIds,
                            onReview = { model.review(release.id) },
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { model.search(page.page - 1) },
                                enabled = !state.busy && page.page > 1,
                            ) { Text(stringResource(R.string.previous_page)) }
                            OutlinedButton(
                                onClick = { model.search(page.page + 1) },
                                enabled = !state.busy && page.hasNextPage,
                            ) { Text(stringResource(R.string.next_page)) }
                        }
                    }
                }
            }
            item { Text(stringResource(R.string.discogs_attribution), style = MaterialTheme.typography.bodySmall) }
        }
    }
    state.textDraft?.let { draft ->
        TextReviewDialog(
            draft = draft,
            onArtistChanged = model::capturedArtistChanged,
            onTitleChanged = model::capturedTitleChanged,
            onSearch = model::searchCapturedText,
            onRetake = { model.openScanner(ScannerMode.TEXT) },
            onCancel = model::dismissTextReview,
        )
    }
    if (state.detail != null) ReleaseReview(state, model)
    if (state.scannerVisible) {
        CameraScannerDialog(
            mode = state.scannerMode,
            onModeChanged = model::scannerModeChanged,
            onBarcode = model::barcodeScanned,
            onText = model::textCaptured,
            onDismiss = model::dismissScanner,
        )
    }
}

@Composable
private fun AccountEntry(busy: Boolean, onConnect: (String) -> Unit) {
    // Intentionally not rememberSaveable: credentials must never enter an Activity saved-state Bundle.
    var token by remember { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { token = "" }
    val uriHandler = LocalUriHandler.current
    val connect = {
        val candidate = token
        token = ""
        onConnect(candidate)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.connect_heading), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.token_help))
        OutlinedTextField(
            value = token,
            onValueChange = { token = it.take(512) },
            label = { Text(stringResource(R.string.personal_token)) },
            enabled = !busy,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { if (!busy && token.isNotBlank()) connect() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { connect() }, enabled = !busy && token.isNotBlank()) {
            Text(stringResource(R.string.connect))
        }
        TextButton(onClick = { uriHandler.openUri("https://www.discogs.com/settings/developers") }) {
            Text(stringResource(R.string.get_token))
        }
    }
}

@Composable
private fun SearchControls(state: HomeUiState, model: HomeViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.query,
            onValueChange = model::queryChanged,
            label = {
                Text(stringResource(if (state.barcodeMode) R.string.barcode_label else R.string.search_label))
            },
            enabled = !state.busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (state.barcodeMode) KeyboardType.Number else KeyboardType.Text,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { if (!state.busy) model.search() }),
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !state.barcodeMode,
                onClick = { model.barcodeModeChanged(false) },
                enabled = !state.busy,
                label = { Text(stringResource(R.string.title_mode)) },
            )
            FilterChip(
                selected = state.barcodeMode,
                onClick = { model.barcodeModeChanged(true) },
                enabled = !state.busy,
                label = { Text(stringResource(R.string.barcode_mode)) },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.format == null,
                onClick = { model.formatChanged(null) },
                enabled = !state.busy,
                label = { Text(stringResource(R.string.all_formats)) },
            )
            MediaFormat.entries.forEach { format ->
                FilterChip(
                    selected = state.format == format,
                    onClick = { model.formatChanged(format) },
                    enabled = !state.busy,
                    label = { Text(format.discogsValue) },
                )
            }
        }
        Button(onClick = { model.search() }, enabled = !state.busy && state.query.isNotBlank()) {
            Text(stringResource(R.string.search))
        }
        OutlinedButton(
            onClick = { keyboard?.hide(); model.openScanner() },
            enabled = !state.busy,
        ) { Text(stringResource(R.string.scan_barcode)) }
        OutlinedButton(
            onClick = { keyboard?.hide(); model.openScanner(ScannerMode.TEXT) },
            enabled = !state.busy,
        ) { Text(stringResource(R.string.scan_artist_title)) }
        Text(stringResource(R.string.manual_barcode_hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ReleaseCard(
    release: Release,
    busy: Boolean,
    added: Boolean,
    uncertain: Boolean,
    onReview: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReleaseMetadata(release)
            if (added) Text(stringResource(R.string.added_this_session))
            if (uncertain) Text(stringResource(R.string.update_uncertain))
            OutlinedButton(onClick = onReview, enabled = !busy && !added && !uncertain) {
                Text(stringResource(R.string.review_release))
            }
            DiscogsReleaseLink(release.id)
        }
    }
}

@Composable
private fun ReleaseMetadata(release: Release) {
    Text(release.title, style = MaterialTheme.typography.titleMedium)
    Text(release.artist, style = MaterialTheme.typography.bodyLarge)
    Text(
        listOfNotNull(
            release.formats.joinToString(" + ") { it.discogsValue },
            release.year?.toString(), release.country, release.label, release.catalogNumber,
        ).joinToString(" · "),
    )
    Text(stringResource(R.string.release_id, release.id), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun DiscogsReleaseLink(releaseId: Long) {
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri("https://www.discogs.com/release/$releaseId") }) {
        Text(stringResource(R.string.view_on_discogs))
    }
}

@Composable
private fun ReleaseReview(state: HomeUiState, model: HomeViewModel) {
    val release = checkNotNull(state.detail)
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = model::dismissReview,
        title = { Text(stringResource(R.string.confirm_release)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ReleaseMetadata(release)
                DiscogsReleaseLink(release.id)
                Text(stringResource(R.string.confirm_help))
                Box {
                    OutlinedButton(onClick = { expanded = true }, enabled = !state.busy) {
                        Text(
                            stringResource(
                                R.string.folder_label,
                                state.folders.firstOrNull { it.id == state.folderId }?.name.orEmpty(),
                            ),
                        )
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        state.folders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.name) },
                                onClick = { model.folderChanged(folder.id); expanded = false },
                            )
                        }
                    }
                }
                state.notice?.let { Text(stringResource(it)) }
            }
        },
        confirmButton = {
            Button(
                onClick = model::addConfirmed,
                enabled = !state.busy && state.folders.isNotEmpty() &&
                    release.id !in state.addedIds && release.id !in state.uncertainIds,
            ) { Text(stringResource(R.string.confirm_add)) }
        },
        dismissButton = {
            TextButton(onClick = model::dismissReview, enabled = !state.busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
