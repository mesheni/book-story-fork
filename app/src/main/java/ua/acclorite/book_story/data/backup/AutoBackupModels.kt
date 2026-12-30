/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import java.io.InputStream
import java.io.OutputStream

data class AutoBackupConfig(
    val enabled: Boolean,
    val folderUri: String,
    val intervalHours: Int,
    val keepCount: Int,
    val includeBooks: Boolean
)

sealed interface AutoBackupOutcome {
    data class Success(val archiveName: String) : AutoBackupOutcome
    data class Failure(val reason: String) : AutoBackupOutcome
}

object BackupErrors {
    const val DISABLED = "disabled"
    const val NO_FOLDER = "no_folder"
    const val ACCESS_REVOKED = "access_revoked"
    const val EXPORT_FAILED = "export_failed"
    const val VALIDATION_FAILED = "validation_failed"
    const val WRITE_FAILED = "write_failed"
}

interface BackupArchiveSnapshotValidator {
    suspend fun validateSnapshot(snapshot: BackupSnapshot)
}

data class BackupFolderEntry(
    val documentId: String,
    val name: String,
    val size: Long,
    val isDirectory: Boolean = false
)

interface BackupFolderStore {
    suspend fun hasAccess(folderUri: String): Boolean

    /** Each [BackupFolderEntry.documentId] is a raw SAF document id (not a full URI). */
    suspend fun list(folderUri: String): List<BackupFolderEntry>
    suspend fun write(
        folderUri: String,
        name: String,
        write: suspend (OutputStream) -> Unit
    ): String
    suspend fun read(
        folderUri: String,
        documentId: String,
        read: suspend (InputStream) -> Unit
    )
    suspend fun delete(folderUri: String, documentId: String)
}

interface BackupStatusSink {
    fun recordSuccess(timestamp: Long)
    fun recordFailure(reason: String)
}
