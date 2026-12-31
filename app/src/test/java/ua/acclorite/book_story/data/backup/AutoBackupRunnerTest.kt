/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneOffset

class AutoBackupRunnerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private class FakeExportWriter(
        val fail: Boolean = false,
        val reportMissingCover: Boolean = false
    ) : BackupExportWriter {
        var includeBooksRequested: Boolean? = null
        var calls = 0

        override suspend fun export(output: OutputStream, includeBooks: Boolean): BackupExportResult {
            calls++
            includeBooksRequested = includeBooks
            if (fail) throw IOException("export failed")
            val metadata = encodeBackupMetadata(
                BackupSnapshot(
                    tables = mapOf("BookEntity" to listOf(mapOf("id" to BackupValue.Integer(1)))),
                    preferences = mapOf("reading_statistics_enabled" to BackupValue.Flag(true))
                )
            ).toByteArray(Charsets.UTF_8)
            val ids = if (includeBooks) listOf(1L) else emptyList()
            writeBackupBundle(output, metadata, ids, openBook = { id ->
                ByteArrayInputStream("book-$id".toByteArray())
            })
            val coverIds = if (includeBooks && reportMissingCover) setOf(1L) else emptySet()
            return BackupExportResult(includeBooks, ids.toSet(), coverIds)
        }
    }

    private class FakeFolderStore : BackupFolderStore {
        var accessible = true
        var writeError: Exception? = null
        var deleteError: Exception? = null
        var cancelOnRead = false
        val files = linkedMapOf<String, Pair<String, ByteArray>>()
        val directories = mutableListOf<Pair<String, String>>()
        val deleted = mutableListOf<String>()
        var folderCalls = 0
        private var nextId = 1

        fun addExisting(name: String, bytes: ByteArray = "old-archive".toByteArray()) {
            files["old-${nextId++}"] = name to bytes
        }

        fun addDirectory(name: String) {
            directories.add("dir-${nextId++}" to name)
        }

        private fun requireRawDocumentId(documentId: String) {
            require(!documentId.contains("://")) { "documentId must be a raw SAF document id, got $documentId" }
        }

        override suspend fun hasAccess(folderUri: String): Boolean {
            folderCalls++
            return accessible
        }

        override suspend fun list(folderUri: String): List<BackupFolderEntry> {
            folderCalls++
            val fileEntries = files.map { (id, value) ->
                BackupFolderEntry(documentId = id, name = value.first, size = value.second.size.toLong())
            }
            val directoryEntries = directories.map { (id, name) ->
                BackupFolderEntry(documentId = id, name = name, size = 0L, isDirectory = true)
            }
            return fileEntries + directoryEntries
        }

        override suspend fun write(
            folderUri: String,
            name: String,
            write: suspend (OutputStream) -> Unit
        ): String {
            folderCalls++
            writeError?.let { throw it }
            val out = ByteArrayOutputStream()
            write(out)
            val id = "new-${nextId++}"
            files[id] = name to out.toByteArray()
            return id
        }

        override suspend fun read(
            folderUri: String,
            documentId: String,
            read: suspend (InputStream) -> Unit
        ) {
            folderCalls++
            requireRawDocumentId(documentId)
            if (cancelOnRead) throw kotlinx.coroutines.CancellationException("cancelled")
            read(ByteArrayInputStream(files.getValue(documentId).second))
        }

        override suspend fun delete(folderUri: String, documentId: String) {
            folderCalls++
            requireRawDocumentId(documentId)
            deleteError?.let { throw it }
            deleted.add(documentId)
            files.remove(documentId)
        }

        fun names() = files.values.map { it.first }.toSet()
    }

    private class FakeValidator : BackupArchiveSnapshotValidator {
        var calls = 0
        var throwOnCall: Int? = null
        override suspend fun validateSnapshot(snapshot: BackupSnapshot) {
            calls++
            if (calls == throwOnCall) error("invalid archive")
        }
    }

    private class FakeStatus : BackupStatusSink {
        val successes = mutableListOf<Long>()
        val failures = mutableListOf<String>()
        override fun recordSuccess(timestamp: Long) {
            successes.add(timestamp)
        }
        override fun recordFailure(reason: String) {
            failures.add(reason)
        }
    }

    private val now = 1_800_000_000_000L // 2027-01-15 08:00 UTC
    private val config = AutoBackupConfig(
        enabled = true,
        folderUri = "content://tree/backups",
        intervalHours = 24,
        keepCount = 2,
        includeBooks = true
    )

    private fun runner(
        exporter: FakeExportWriter = FakeExportWriter(),
        folder: FakeFolderStore = FakeFolderStore(),
        status: FakeStatus = FakeStatus(),
        validator: FakeValidator = FakeValidator()
    ) = AutoBackupRunner(exporter, folder, status, validator, temp.root)

    @Test
    fun successVerifiesThenWritesReadsBackAndPrunesOldArchives(): Unit = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20261225-030000.zip")
            addExisting("bookstory-backup-20261224-030000.zip")
            addExisting("notes.txt")
        }
        val status = FakeStatus()
        val validator = FakeValidator()
        val exporter = FakeExportWriter()

        val outcome = runner(exporter, folder, status, validator).run(config, now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Success("bookstory-backup-20270115-080000.zip"), outcome)
        assertEquals(true, exporter.includeBooksRequested)
        assertEquals(2, validator.calls) // temp archive + read-back from folder
        assertEquals(listOf(now), status.successes)
        assertTrue(status.failures.isEmpty())
        assertEquals(
            setOf(
                "bookstory-backup-20270115-080000.zip",
                "bookstory-backup-20261225-030000.zip",
                "notes.txt"
            ),
            folder.names()
        )
        assertEquals(emptyList<Any>(), temp.root.listFiles()?.toList().orEmpty())
    }

    @Test
    fun validationFailureKeepsOldArchivesAndRecordsReason(): Unit = runBlocking {
        val folder = FakeFolderStore().apply { addExisting("bookstory-backup-20261225-030000.zip") }
        val status = FakeStatus()
        val validator = FakeValidator().apply { throwOnCall = 1 }

        val outcome = runner(folder = folder, status = status, validator = validator).run(config, now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Failure(BackupErrors.VALIDATION_FAILED), outcome)
        assertEquals(setOf("bookstory-backup-20261225-030000.zip"), folder.names())
        assertTrue(folder.deleted.isEmpty())
        assertEquals(listOf(BackupErrors.VALIDATION_FAILED), status.failures)
        assertTrue(status.successes.isEmpty())
        assertEquals(emptyList<Any>(), temp.root.listFiles()?.toList().orEmpty())
    }

    @Test
    fun missingCoversFailValidationAndKeepOldArchives(): Unit = runBlocking {
        val folder = FakeFolderStore().apply { addExisting("bookstory-backup-20261225-030000.zip") }
        val status = FakeStatus()

        val outcome = runner(
            exporter = FakeExportWriter(reportMissingCover = true),
            folder = folder,
            status = status
        ).run(config, now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Failure(BackupErrors.VALIDATION_FAILED), outcome)
        assertEquals(setOf("bookstory-backup-20261225-030000.zip"), folder.names())
        assertTrue(folder.deleted.isEmpty())
        assertTrue(status.successes.isEmpty())
        assertEquals(listOf(BackupErrors.VALIDATION_FAILED), status.failures)
    }

    @Test
    fun writeFailureLeavesExistingArchivesUntouched(): Unit = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20261225-030000.zip")
            writeError = IOException("no space left")
        }
        val status = FakeStatus()

        val outcome = runner(folder = folder, status = status).run(config, now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Failure(BackupErrors.WRITE_FAILED), outcome)
        assertEquals(setOf("bookstory-backup-20261225-030000.zip"), folder.names())
        assertTrue(folder.deleted.isEmpty())
        assertEquals(listOf(BackupErrors.WRITE_FAILED), status.failures)
    }

    @Test
    fun readBackValidationFailureDeletesOnlyNewArchive(): Unit = runBlocking {
        val folder = FakeFolderStore().apply { addExisting("bookstory-backup-20261225-030000.zip") }
        val status = FakeStatus()
        val validator = FakeValidator().apply { throwOnCall = 2 }

        val outcome = runner(folder = folder, status = status, validator = validator).run(config, now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Failure(BackupErrors.VALIDATION_FAILED), outcome)
        assertEquals(setOf("bookstory-backup-20261225-030000.zip"), folder.names())
        assertEquals(1, folder.deleted.size)
        assertEquals(listOf(BackupErrors.VALIDATION_FAILED), status.failures)
        assertEquals(emptyList<Any>(), temp.root.listFiles()?.toList().orEmpty())
    }

    @Test
    fun accessRevokedFailsWithoutTouchingFolder(): Unit = runBlocking {
        val folder = FakeFolderStore().apply {
            accessible = false
            addExisting("bookstory-backup-20261225-030000.zip")
        }
        val status = FakeStatus()

        val outcome = runner(folder = folder, status = status).run(config, now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Failure(BackupErrors.ACCESS_REVOKED), outcome)
        assertEquals(setOf("bookstory-backup-20261225-030000.zip"), folder.names())
        assertTrue(folder.deleted.isEmpty())
        assertEquals(listOf(BackupErrors.ACCESS_REVOKED), status.failures)
    }

    @Test
    fun missingFolderAndExportFailureRecordReasons(): Unit = runBlocking {
        val status = FakeStatus()
        val folder = FakeFolderStore()
        val noFolder = runner(FakeExportWriter(), folder, status).run(config.copy(folderUri = ""), now, ZoneOffset.UTC)
        assertEquals(AutoBackupOutcome.Failure(BackupErrors.NO_FOLDER), noFolder)
        assertEquals(listOf(BackupErrors.NO_FOLDER), status.failures)

        val exportStatus = FakeStatus()
        val exportOutcome = runner(FakeExportWriter(fail = true), FakeFolderStore(), exportStatus)
            .run(config, now, ZoneOffset.UTC)
        assertEquals(AutoBackupOutcome.Failure(BackupErrors.EXPORT_FAILED), exportOutcome)
        assertEquals(listOf(BackupErrors.EXPORT_FAILED), exportStatus.failures)
    }

    @Test
    fun sameSecondBackupKeepsNewSuffixedArchive() = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20270115-080000.zip")
        }
        val status = FakeStatus()

        val outcome = runner(folder = folder, status = status)
            .run(config.copy(keepCount = 1), now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Success("bookstory-backup-20270115-080000-1.zip"), outcome)
        assertEquals(setOf("bookstory-backup-20270115-080000-1.zip"), folder.names())
        assertEquals(listOf(now), status.successes)
    }

    @Test
    fun clockRollbackKeepsNewlyCreatedArchive() = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20280115-080000.zip")
        }
        val status = FakeStatus()

        val outcome = runner(folder = folder, status = status)
            .run(config.copy(keepCount = 1), now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Success("bookstory-backup-20270115-080000.zip"), outcome)
        assertEquals(setOf("bookstory-backup-20270115-080000.zip"), folder.names())
    }

    @Test
    fun cancellationDuringReadBackRemovesUnvalidatedArchive() = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20261225-030000.zip")
            cancelOnRead = true
        }
        val status = FakeStatus()
        var cancelled = false

        try {
            runner(folder = folder, status = status).run(config, now, ZoneOffset.UTC)
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelled = true
        }

        assertTrue(cancelled)
        assertEquals(setOf("bookstory-backup-20261225-030000.zip"), folder.names())
        assertEquals(1, folder.deleted.size)
        assertTrue(status.successes.isEmpty())
        assertTrue(status.failures.isEmpty())
        assertEquals(emptyList<Any>(), temp.root.listFiles()?.toList().orEmpty())
    }

    @Test
    fun deleteFailureIsReportedAndKeepsVerifiedNewArchive() = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20261225-030000.zip")
            deleteError = IOException("locked")
        }
        val status = FakeStatus()

        val outcome = runner(folder = folder, status = status)
            .run(config.copy(keepCount = 1), now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Failure(BackupErrors.WRITE_FAILED), outcome)
        assertEquals(listOf(BackupErrors.WRITE_FAILED), status.failures)
        assertTrue(folder.names().contains("bookstory-backup-20270115-080000.zip"))
    }

    @Test
    fun directoriesWithArchiveNamesAreNeverDeletedByRetention(): Unit = runBlocking {
        val folder = FakeFolderStore().apply {
            addExisting("bookstory-backup-20261224-030000.zip")
            addExisting("bookstory-backup-20261225-030000.zip")
            addDirectory("bookstory-backup-20261223-030000.zip")
        }
        val status = FakeStatus()

        val outcome = runner(folder = folder, status = status)
            .run(config.copy(keepCount = 2), now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Success("bookstory-backup-20270115-080000.zip"), outcome)
        assertTrue(folder.deleted.none { it.startsWith("dir-") })
        assertTrue(folder.directories.any { it.second == "bookstory-backup-20261223-030000.zip" })
        assertEquals(
            setOf(
                "bookstory-backup-20270115-080000.zip",
                "bookstory-backup-20261225-030000.zip"
            ),
            folder.names()
        )
    }

    @Test
    fun archiveWithoutBooksSkipsBookEntriesAndStillSucceeds(): Unit = runBlocking {
        val folder = FakeFolderStore()
        val status = FakeStatus()
        val exporter = FakeExportWriter()
        val validator = FakeValidator()

        val outcome = runner(exporter, folder, status, validator)
            .run(config.copy(includeBooks = false), now, ZoneOffset.UTC)

        assertEquals(AutoBackupOutcome.Success("bookstory-backup-20270115-080000.zip"), outcome)
        assertEquals(false, exporter.includeBooksRequested)
        assertEquals(2, validator.calls)
        assertEquals(1, folder.names().size)
        assertFalse(folder.names().any { it == "notes.txt" })
    }
}
