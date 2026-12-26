/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.general.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.acclorite.book_story.R
import ua.acclorite.book_story.data.backup.BackupErrors
import ua.acclorite.book_story.presentation.settings.AutoBackupModel
import ua.acclorite.book_story.ui.common.components.settings.SliderWithTitle
import ua.acclorite.book_story.ui.common.components.settings.SwitchWithTitle
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoBackupOption() {
    val settings = LocalSettings.current
    val model = hiltViewModel<AutoBackupModel>()
    val status by model.status.collectAsStateWithLifecycle()
    val folderAccess by model.folderAccess.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) model.onFolderPicked(uri)
    }
    LaunchedEffect(Unit) { model.refreshFolderAccess() }

    val enabled = settings.backupAutoEnabled.value
    val folderUri = settings.backupFolderUri.value
    val intervalHours = settings.backupIntervalHours.value
    val keepCount = settings.backupKeepCount.value
    val includeBooks = settings.backupIncludeBooks.value
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())
    }
    val folderTitle = remember(folderUri) {
        if (folderUri.isBlank()) null
        else Uri.decode(folderUri).substringAfterLast('/').ifBlank { folderUri }
    }

    Text(
        text = stringResource(R.string.backup_auto_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
    SwitchWithTitle(
        selected = enabled,
        title = stringResource(R.string.backup_auto_enabled),
        description = stringResource(R.string.backup_auto_enabled_desc),
        onClick = { model.setAutoEnabled(!enabled) }
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.backup_folder), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = folderTitle ?: stringResource(R.string.backup_folder_not_selected),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        TextButton(onClick = { folderPicker.launch(null) }) {
            Text(
                stringResource(
                    if (folderUri.isBlank()) R.string.backup_choose_folder else R.string.backup_change_folder
                )
            )
        }
    }
    if (enabled && folderUri.isNotBlank() && folderAccess == false) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
            Text(
                text = stringResource(R.string.backup_folder_access_revoked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = { folderPicker.launch(null) }) {
                Text(stringResource(R.string.backup_choose_folder_again))
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.backup_interval), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(12, 24, 72, 168).forEach { hours ->
                FilterChip(
                    selected = intervalHours == hours,
                    onClick = { model.setIntervalHours(hours) },
                    label = { Text(stringResource(R.string.backup_interval_hours, hours)) }
                )
            }
        }
    }
    SliderWithTitle(
        value = keepCount to "",
        fromValue = 1,
        toValue = 10,
        title = stringResource(R.string.backup_keep_count),
        onValueChange = { model.setKeepCount(it) }
    )
    SwitchWithTitle(
        selected = includeBooks,
        title = stringResource(R.string.backup_include_books_auto),
        description = stringResource(R.string.backup_include_books_auto_desc),
        onClick = { model.setIncludeBooks(!includeBooks) }
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
        val lastSuccess = status.lastSuccessAt
        if (lastSuccess != null) {
            Text(
                text = stringResource(
                    R.string.backup_last_success,
                    dateFormatter.format(Instant.ofEpochMilli(lastSuccess))
                ),
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Text(
                text = stringResource(R.string.backup_never_run),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        status.lastError?.let { reason ->
            val reasonText = backupErrorText(reason)
            Text(
                text = stringResource(R.string.backup_last_error, reasonText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        TextButton(
            enabled = enabled && folderUri.isNotBlank() && folderAccess != false,
            onClick = model::runNow
        ) {
            Text(stringResource(R.string.backup_run_now))
        }
    }
}

@Composable
private fun backupErrorText(reason: String): String = stringResource(
    when (reason) {
        BackupErrors.NO_FOLDER -> R.string.backup_error_no_folder
        BackupErrors.ACCESS_REVOKED -> R.string.backup_error_access_revoked
        BackupErrors.EXPORT_FAILED -> R.string.backup_error_export_failed
        BackupErrors.VALIDATION_FAILED -> R.string.backup_error_validation_failed
        BackupErrors.WRITE_FAILED -> R.string.backup_error_write_failed
        else -> R.string.backup_error_unknown
    }
)
