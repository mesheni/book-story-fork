/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AutoBackupTempDirectory

/**
 * Performs one automatic backup: exports to a temp file, validates it,
 * writes it to the chosen folder, reads it back and only then prunes old
 * archives. Any failure keeps previous archives intact and records a reason.
 */
@Singleton
class AutoBackupRunner @Inject constructor(
    private val exporter: BackupExportWriter,
    private val folders: BackupFolderStore,
    private val status: BackupStatusSink,
    private val validator: BackupArchiveSnapshotValidator,
    @AutoBackupTempDirectory private val tempDirectory: File
) {
    suspend fun run(
        config: AutoBackupConfig,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): AutoBackupOutcome = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext AutoBackupOutcome.Failure(BackupErrors.DISABLED)
        if (config.folderUri.isBlank()) return@withContext fail(BackupErrors.NO_FOLDER)

        val accessible = runCatching { folders.hasAccess(config.folderUri) }.getOrDefault(false)
        if (!accessible) return@withContext fail(BackupErrors.ACCESS_REVOKED)

        runCatching { tempDirectory.mkdirs() }
        val temporary = try {
            File.createTempFile("auto-backup-", ".zip.tmp", tempDirectory)
        } catch (_: Exception) {
            File(tempDirectory, "auto-backup-$now-${Thread.currentThread().id}.tmp")
        }
        var stage = BackupErrors.EXPORT_FAILED
        var createdDocumentId: String? = null

        try {
            val exportResult = temporary.outputStream().buffered().use { output ->
                exporter.export(output, config.includeBooks)
            }
            val expectedBookIds = if (exportResult.includeBooks) exportResult.bookIds else emptySet()
            val expectedCoverIds = if (exportResult.includeBooks) exportResult.coverIds else emptySet()

            stage = BackupErrors.VALIDATION_FAILED
            temporary.inputStream().buffered().use { input ->
                validateBackupBundle(
                    input,
                    expectedBookIds,
                    validator::validateSnapshot,
                    expectedCoverIds
                )
            }

            stage = BackupErrors.WRITE_FAILED
            val existingNames = folders.list(config.folderUri).map { it.name }.toSet()
            val archiveName = chooseArchiveName(existingNames, now, zone)
            val documentId = folders.write(config.folderUri, archiveName) { output ->
                temporary.inputStream().buffered().use { input -> input.copyTo(output) }
            }
            createdDocumentId = documentId

            stage = BackupErrors.VALIDATION_FAILED
            folders.read(config.folderUri, documentId) { input ->
                validateBackupBundle(
                    input,
                    expectedBookIds,
                    validator::validateSnapshot,
                    expectedCoverIds
                )
            }

            stage = BackupErrors.WRITE_FAILED
            val entries = folders.list(config.folderUri)
                .filterNot { it.isDirectory }
                .associateBy { it.name }
            // The new archive is verified and accepted. Cleanup failures below
            // must not delete it; they are still reported as a failure.
            createdDocumentId = null
            retentionDeleteCandidates(
                names = entries.keys.toList(),
                keepCount = config.keepCount,
                protectedName = archiveName
            ).forEach { name ->
                entries[name]?.let { entry -> folders.delete(config.folderUri, entry.documentId) }
            }
            status.recordSuccess(now)
            AutoBackupOutcome.Success(archiveName)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                createdDocumentId?.let { id ->
                    runCatching { folders.delete(config.folderUri, id) }
                }
                temporary.delete()
            }
            throw e
        } catch (e: Throwable) {
            createdDocumentId?.let { id ->
                runCatching { folders.delete(config.folderUri, id) }
            }
            fail(if (e is SecurityException) BackupErrors.ACCESS_REVOKED else stage)
        } finally {
            temporary.delete()
        }
    }

    private fun fail(reason: String): AutoBackupOutcome {
        status.recordFailure(reason)
        return AutoBackupOutcome.Failure(reason)
    }
}
