package ua.acclorite.book_story.presentation.settings

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.data.backup.BACKUP_COVERS_DIR
import ua.acclorite.book_story.data.backup.BackupArchiveSnapshotValidator
import ua.acclorite.book_story.data.backup.BackupExporter
import ua.acclorite.book_story.data.backup.BackupSnapshotReader
import ua.acclorite.book_story.data.backup.BackupDatabaseRestorer
import ua.acclorite.book_story.data.backup.decodeBackupMetadata
import ua.acclorite.book_story.data.backup.BackupSnapshot
import ua.acclorite.book_story.data.backup.readBackupBundle
import ua.acclorite.book_story.data.backup.BackupValue
import ua.acclorite.book_story.data.backup.resolveExistingCoverFile
import ua.acclorite.book_story.data.backup.restoreBackupSafely
import ua.acclorite.book_story.data.backup.validateBackupBundle
import ua.acclorite.book_story.data.settings.SettingsManager
import ua.acclorite.book_story.data.speech.SpeechPlaybackController
import ua.acclorite.book_story.presentation.library.LibraryScreen
import ua.acclorite.book_story.presentation.history.HistoryScreen
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class BackupModel @Inject constructor(
    private val app: Application,
    private val snapshotReader: BackupSnapshotReader,
    private val restorer: BackupDatabaseRestorer,
    private val settings: SettingsManager,
    private val exporter: BackupExporter,
    private val validator: BackupArchiveSnapshotValidator,
    private val speechController: SpeechPlaybackController
) : ViewModel() {
    data class PreparedBackup(
        val snapshot: BackupSnapshot,
        val bookCount: Int,
        val directory: File,
        val createdCovers: List<File> = emptyList()
    )
    data class PendingRestoreSave(val prepared: PreparedBackup, val includeBooks: Boolean)
    private var staged: PreparedBackup? = null
    private var pendingRestoreSave: PendingRestoreSave? = null

    /**
     * Writes and validates the archive in a cache staging file first, so
     * exporter/validation failures never touch the chosen destination.
     */
    suspend fun export(uri: Uri, includeBooks: Boolean) = withContext(Dispatchers.IO) {
        val tempDirectory = File(app.cacheDir, "backup-export").apply { mkdirs() }
        val tempFile = File.createTempFile("backup-", ".zip.tmp", tempDirectory)
        try {
            val result = tempFile.outputStream().buffered().use { output ->
                exporter.export(output, includeBooks)
            }
            val expectedBookIds = if (result.includeBooks) result.bookIds else emptySet()
            val expectedCoverIds = if (result.includeBooks) result.coverIds else emptySet()
            tempFile.inputStream().buffered().use { input ->
                validateBackupBundle(
                    input,
                    expectedBookIds,
                    validator::validateSnapshot,
                    expectedCoverIds
                )
            }
            val output = app.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open backup file")
            output.buffered().use { destination ->
                tempFile.inputStream().buffered().use { source -> source.copyTo(destination) }
            }
        } finally {
            tempFile.delete()
            if (tempDirectory.listFiles()?.isEmpty() == true) tempDirectory.delete()
        }
    }

    /**
     * Survives configuration changes while the pre-restore file picker is open,
     * including the include-books choice used for that safety backup.
     */
    fun rememberPreparedForRestoreSave(prepared: PreparedBackup, includeBooks: Boolean) {
        pendingRestoreSave = PendingRestoreSave(prepared, includeBooks)
    }

    fun takePreparedForRestoreSave(): PendingRestoreSave? {
        val pending = pendingRestoreSave
        pendingRestoreSave = null
        return pending
    }

    fun clearPreparedForRestoreSave() {
        pendingRestoreSave = null
    }

    suspend fun prepareImport(uri: Uri): PreparedBackup = withContext(Dispatchers.IO) {
        discard()
        val directory = File(app.filesDir, "restored-books/${UUID.randomUUID()}")
        check(directory.mkdirs())
        val createdCovers = mutableListOf<File>()
        try {
            val files = mutableMapOf<Long, File>()
            val stagedCovers = mutableMapOf<Long, File>()
            val input = app.contentResolver.openInputStream(uri) ?: error("Cannot open backup file")
            val bytes = input.use {
                readBackupBundle(
                    input = it,
                    openBook = { id ->
                        File(directory, id.toString()).also { file ->
                            files[id] = file
                        }.outputStream().buffered()
                    },
                    openCover = { id ->
                        File(directory, "cover-$id").also { file ->
                            stagedCovers[id] = file
                        }.outputStream().buffered()
                    }
                )
            }
            val snapshot = decodeBackupMetadata(bytes.toString(Charsets.UTF_8))
            restorer.validate(snapshot.tables)
            settings.validateRestorePreferences(snapshot.preferences)
            val rows = snapshot.tables.getValue("BookEntity")
            val bookIds = rows.map { (it.getValue("id") as BackupValue.Integer).value }.toSet()
            require(files.keys.all { it in bookIds }) { "Book missing from metadata" }
            require(stagedCovers.keys.all { it in bookIds }) { "Cover missing from metadata" }
            val coversDirectory = File(app.filesDir, BACKUP_COVERS_DIR).apply { mkdirs() }
            val updated = rows.map { row ->
                val id = (row.getValue("id") as BackupValue.Integer).value
                var updatedRow = row
                val file = files[id]
                if (file != null) {
                    require(file.length() > 0) { "Empty book file" }
                    val path = (row.getValue("filePath") as BackupValue.Text).value
                    val ext = path.substringAfterLast('.', "").lowercase().takeIf { it in setOf("pdf", "epub", "fb2", "zip", "txt", "html", "htm", "md", "markdown") } ?: error("Unsupported book format")
                    val named = File(directory, "$id.$ext")
                    check(file.renameTo(named))
                    val localUri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", named)
                    updatedRow = updatedRow + ("sourceUri" to BackupValue.Text(localUri.toString()))
                }
                val stagedCover = stagedCovers[id]
                if (stagedCover != null) {
                    require(stagedCover.length() > 0) { "Empty cover file" }
                    val cover = File(coversDirectory, "${UUID.randomUUID()}.webp")
                    if (!stagedCover.renameTo(cover)) {
                        stagedCover.copyTo(cover, overwrite = true)
                        stagedCover.delete()
                    }
                    createdCovers += cover
                    updatedRow = updatedRow + ("image" to BackupValue.Text(cover.toUri().toString()))
                }
                updatedRow
            }
            val prepared = PreparedBackup(
                snapshot = snapshot.copy(tables = snapshot.tables + ("BookEntity" to updated)),
                bookCount = files.size,
                directory = directory,
                createdCovers = createdCovers
            )
            staged = prepared
            prepared
        } catch (error: Throwable) {
            createdCovers.forEach { it.delete() }
            directory.deleteRecursively()
            throw error
        }
    }

    suspend fun restore(prepared: PreparedBackup) = withContext(NonCancellable) {
        require(staged == prepared)
        // Once restoration starts, retain the files even on failure: an
        // unsuccessful rollback must never leave restored rows pointing to deleted files.
        staged = null
        // TTS must not keep writing positions/sessions into rows that are about to be replaced.
        speechController.stopAndAwait()
        val coversDirectory = File(app.filesDir, BACKUP_COVERS_DIR)
        val previousSnapshot = runCatching { snapshotReader.read() }.getOrNull()
        val previousCovers = previousSnapshot?.tables?.get("BookEntity").orEmpty().mapNotNull { row ->
            resolveExistingCoverFile((row["image"] as? BackupValue.Text)?.value, coversDirectory)
        }
        try {
            restoreBackupSafely(prepared.snapshot, snapshotReader::read, settings::validateRestorePreferences, restorer::restore, settings::restorePreferences)
        } catch (error: Throwable) {
            // Delete fresh covers only when rollback completed; otherwise restored
            // rows may still reference them.
            if (error.suppressed.isEmpty()) prepared.createdCovers.forEach { it.delete() }
            throw error
        }
        val keptCovers = prepared.snapshot.tables["BookEntity"].orEmpty().mapNotNull { row ->
            resolveExistingCoverFile((row["image"] as? BackupValue.Text)?.value, coversDirectory)
                ?.canonicalFile
        }.toSet()
        previousCovers.forEach { oldCover ->
            val canonical = runCatching { oldCover.canonicalFile }.getOrNull() ?: return@forEach
            if (canonical !in keptCovers) runCatching { oldCover.delete() }
        }
        if (prepared.bookCount == 0) prepared.directory.deleteRecursively()
        LibraryScreen.refreshListChannel.trySend(0)
        HistoryScreen.refreshListChannel.trySend(0)
    }

    fun discard() {
        staged?.let { prepared ->
            prepared.createdCovers.forEach { it.delete() }
            prepared.directory.deleteRecursively()
        }
        staged = null
    }
    override fun onCleared() {
        discard()
        pendingRestoreSave = null
        super.onCleared()
    }
}
