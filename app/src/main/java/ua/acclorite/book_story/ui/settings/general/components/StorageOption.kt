/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.general.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.acclorite.book_story.R
import ua.acclorite.book_story.data.storage.formatStorageSize
import ua.acclorite.book_story.presentation.settings.StorageModel

@Composable
fun StorageOption() {
    val model = hiltViewModel<StorageModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val usage = state.usage

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(stringResource(R.string.storage_title), style = MaterialTheme.typography.titleMedium)

        StorageRow(
            title = stringResource(R.string.storage_cache),
            description = stringResource(R.string.storage_cache_desc),
            size = usage?.let { formatStorageSize(it.cacheBytes) },
            actionText = stringResource(R.string.storage_clear_cache),
            enabled = usage != null && usage.cacheBytes > 0L,
            onClick = model::requestClearCache
        )

        StorageRow(
            title = stringResource(R.string.storage_books),
            description = stringResource(R.string.storage_books_desc),
            size = usage?.let { formatStorageSize(it.bookCopyBytes) },
            actionText = stringResource(R.string.storage_clear_books),
            enabled = usage != null && usage.removableBookCopyBytes > 0L,
            onClick = model::requestClearBooks
        )

        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.storage_user_data),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = usage?.let { formatStorageSize(it.userDataBytes) } ?: stringResource(R.string.backup_working),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = stringResource(R.string.storage_user_data_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (state.showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = model::dismissClearCache,
            title = { Text(stringResource(R.string.storage_clear_cache)) },
            text = { Text(stringResource(R.string.storage_clear_cache_confirm)) },
            confirmButton = {
                TextButton(onClick = model::confirmClearCache) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = model::dismissClearCache) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (state.showClearBooksDialog) {
        AlertDialog(
            onDismissRequest = model::dismissClearBooks,
            title = { Text(stringResource(R.string.storage_clear_books)) },
            text = { Text(stringResource(R.string.storage_clear_books_confirm)) },
            confirmButton = {
                TextButton(onClick = model::confirmClearBooks) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = model::dismissClearBooks) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun StorageRow(
    title: String,
    description: String,
    size: String?,
    actionText: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = size ?: stringResource(R.string.backup_working),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(enabled = enabled, onClick = onClick) {
            Text(actionText)
        }
    }
}
