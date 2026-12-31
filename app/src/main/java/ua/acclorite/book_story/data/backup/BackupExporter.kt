/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.domain.repository.BookRepository
import java.io.File
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class BackupExportResult(
    val includeBooks: Boolean,
    val bookIds: Set<Long>,
    val coverIds: Set<Long> = emptySet()
)

/** Shared backup writer used by both manual export and periodic automatic backups. */
interface BackupExportWriter {
    suspend fun export(output: OutputStream, includeBooks: Boolean): BackupExportResult
}

@Singleton
class BackupExporter @Inject constructor(
    private val snapshotReader: BackupSnapshotReader,
    private val books: BookRepository,
    private val application: Application
) : BackupExportWriter {
    override suspend fun export(output: OutputStream, includeBooks: Boolean): BackupExportResult =
        withContext(Dispatchers.IO) {
            val snapshot = snapshotReader.read()
            val metadata = encodeBackupMetadata(snapshot).toByteArray(Charsets.UTF_8)
            require(metadata.size <= 32 * 1024 * 1024) { "Backup metadata is too large" }
            val ids = if (includeBooks) {
                snapshot.tables.getValue("BookEntity")
                    .map { (it.getValue("id") as BackupValue.Integer).value }
            } else {
                emptyList()
            }
            val files = ids.associateWith { id ->
                books.getFileFromBook(Math.toIntExact(id)).getOrThrow().uri
            }
            val coversDirectory = File(application.filesDir, BACKUP_COVERS_DIR)
            val covers = if (includeBooks) {
                snapshot.tables.getValue("BookEntity").mapNotNull { row ->
                    val id = (row["id"] as? BackupValue.Integer)?.value ?: return@mapNotNull null
                    val image = (row["image"] as? BackupValue.Text)?.value
                    val cover = resolveExistingCoverFile(image, coversDirectory) ?: return@mapNotNull null
                    id to cover
                }.toMap()
            } else {
                emptyMap()
            }
            writeBackupBundle(
                output = output,
                metadata = metadata,
                bookIds = ids,
                openBook = { id ->
                    val uri = files.getValue(id)
                    application.contentResolver.openInputStream(Uri.parse(uri))
                        ?: error("Cannot read book")
                },
                coverIds = covers.keys.sorted(),
                openCover = { id -> covers.getValue(id).inputStream() }
            )
            BackupExportResult(
                includeBooks = includeBooks,
                bookIds = ids.toSet(),
                coverIds = covers.keys.toSet()
            )
        }
}
