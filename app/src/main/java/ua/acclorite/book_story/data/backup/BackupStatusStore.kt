/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import android.app.Application
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class BackupStatus(
    val lastSuccessAt: Long? = null,
    val lastError: String? = null
)

@Singleton
class BackupStatusStore @Inject constructor(application: Application) : BackupStatusSink {
    private val preferences = application.getSharedPreferences("backup_status", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(readStatus())
    val status = _status.asStateFlow()

    private fun readStatus(): BackupStatus = BackupStatus(
        lastSuccessAt = preferences.getLong(KEY_LAST_SUCCESS, 0L).takeIf { it > 0L },
        lastError = preferences.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() }
    )

    override fun recordSuccess(timestamp: Long) {
        preferences.edit()
            .putLong(KEY_LAST_SUCCESS, timestamp)
            .remove(KEY_LAST_ERROR)
            .apply()
        _status.value = BackupStatus(lastSuccessAt = timestamp, lastError = null)
    }

    override fun recordFailure(reason: String) {
        preferences.edit().putString(KEY_LAST_ERROR, reason).apply()
        _status.update { it.copy(lastError = reason) }
    }

    private companion object {
        const val KEY_LAST_SUCCESS = "last_success_at"
        const val KEY_LAST_ERROR = "last_error"
    }
}
