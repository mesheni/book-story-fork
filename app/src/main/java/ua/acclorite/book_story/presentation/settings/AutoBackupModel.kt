/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.data.backup.BackupFolderStore
import ua.acclorite.book_story.data.backup.BackupScheduler
import ua.acclorite.book_story.data.backup.BackupStatusStore
import ua.acclorite.book_story.data.settings.SettingsManager
import javax.inject.Inject

@HiltViewModel
class AutoBackupModel @Inject constructor(
    private val application: Application,
    private val settings: SettingsManager,
    private val statusStore: BackupStatusStore,
    private val folderStore: BackupFolderStore,
    private val scheduler: BackupScheduler
) : ViewModel() {
    val status = statusStore.status

    private val _folderAccess = MutableStateFlow<Boolean?>(null)
    val folderAccess = _folderAccess.asStateFlow()

    init {
        refreshFolderAccess()
    }

    fun refreshFolderAccess() {
        viewModelScope.launch {
            val folderUri = settings.backupFolderUri.lastValue
            _folderAccess.value = if (folderUri.isBlank()) {
                false
            } else {
                withContext(Dispatchers.IO) {
                    runCatching { folderStore.hasAccess(folderUri) }.getOrDefault(false)
                }
            }
        }
    }

    fun onFolderPicked(uri: Uri) {
        runCatching {
            application.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        settings.backupFolderUri.update(uri.toString())
        scheduler.sync()
        refreshFolderAccess()
    }

    fun setAutoEnabled(enabled: Boolean) {
        settings.backupAutoEnabled.update(enabled)
        scheduler.sync()
        refreshFolderAccess()
    }

    fun setIntervalHours(hours: Int) {
        settings.backupIntervalHours.update(hours)
        scheduler.sync()
    }

    fun setKeepCount(count: Int) {
        settings.backupKeepCount.update(count)
    }

    fun setIncludeBooks(include: Boolean) {
        settings.backupIncludeBooks.update(include)
    }

    fun runNow() {
        scheduler.runNow()
    }
}
