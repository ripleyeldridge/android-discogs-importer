package com.discogsimporter.feature.scanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.discogsimporter.R
import com.discogsimporter.domain.model.TextSearchDraft

@Composable
internal fun TextReviewDialog(
    draft: TextSearchDraft,
    onArtistChanged: (String) -> Unit,
    onTitleChanged: (String) -> Unit,
    onSearch: () -> Unit,
    onRetake: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            modifier = Modifier.imePadding(),
            bottomBar = {
                FlowRow(
                    modifier = Modifier.padding(16.dp).navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onSearch, enabled = draft.query.isNotBlank()) {
                        Text(stringResource(R.string.search_discogs))
                    }
                    TextButton(onClick = onRetake) { Text(stringResource(R.string.retake_text)) }
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                }
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).testTag("text_review"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(stringResource(R.string.review_text), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.review_text_help))
                }
                item {
                    OutlinedTextField(
                        value = draft.artist,
                        onValueChange = onArtistChanged,
                        label = { Text(stringResource(R.string.ocr_artist)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = onTitleChanged,
                        label = { Text(stringResource(R.string.ocr_title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item { Text(stringResource(R.string.recognized_lines), style = MaterialTheme.typography.titleMedium) }
                itemsIndexed(draft.lines) { index, line ->
                    Card(modifier = Modifier.fillMaxWidth().testTag("text_line_$index")) {
                        Column(Modifier.padding(12.dp)) {
                            Text(line)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = draft.artist == line,
                                    onClick = { onArtistChanged(line) },
                                    label = { Text(stringResource(R.string.use_as_artist)) },
                                )
                                FilterChip(
                                    selected = draft.title == line,
                                    onClick = { onTitleChanged(line) },
                                    label = { Text(stringResource(R.string.use_as_title)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
