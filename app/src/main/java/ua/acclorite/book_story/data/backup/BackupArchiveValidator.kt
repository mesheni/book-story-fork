/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

private const val MAX_METADATA_BYTES = 32L * 1024 * 1024
private const val MAX_BOOK_BYTES = 512L * 1024 * 1024
private const val MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024
private const val MAX_BOOKS = 100_000
private val BOOK_ENTRY = Regex("books/([1-9][0-9]*)")

/**
 * Reads and validates a backup bundle completely (ZIP CRC, exact entry set,
 * metadata decode and book ids) before the caller writes or prunes anything.
 */
suspend fun validateBackupBundle(
    input: InputStream,
    expectedBookIds: Set<Long>?,
    validateSnapshot: suspend (BackupSnapshot) -> Unit
): BackupSnapshot {
    var metadataBytes: ByteArray? = null
    val seenBooks = mutableSetOf<Long>()
    var totalBytes = 0L

    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            require(!entry.isDirectory) { "Directories are not allowed" }
            val bookId: Long?
            if (entry.name == "metadata.json") {
                require(metadataBytes == null) { "Duplicate metadata" }
                bookId = null
            } else {
                val parsed = BOOK_ENTRY.matchEntire(entry.name)?.groupValues?.get(1)?.toLongOrNull()
                require(parsed != null && seenBooks.add(parsed) && seenBooks.size <= MAX_BOOKS) {
                    "Invalid book entry"
                }
                bookId = parsed
            }

            val limit = if (bookId == null) MAX_METADATA_BYTES else MAX_BOOK_BYTES
            val output = if (bookId == null) ByteArrayOutputStream() else null
            val buffer = ByteArray(8192)
            var entryBytes = 0L
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                entryBytes += count
                totalBytes += count
                require(entryBytes <= limit && totalBytes <= MAX_TOTAL_BYTES) { "Backup is too large" }
                output?.write(buffer, 0, count)
            }
            if (output != null) metadataBytes = output.toByteArray()
            zip.closeEntry()
        }
    }

    val metadata = requireNotNull(metadataBytes) { "Missing backup metadata" }
    val snapshot = decodeBackupMetadata(metadata.toString(Charsets.UTF_8))
    val bookIdsInMetadata = snapshot.tables["BookEntity"].orEmpty()
        .mapNotNull { (it["id"] as? BackupValue.Integer)?.value }
        .toSet()

    if (expectedBookIds != null) {
        require(bookIdsInMetadata == expectedBookIds) { "Archive metadata books do not match" }
        require(seenBooks == expectedBookIds) { "Archive book entries do not match" }
    } else {
        require(seenBooks.all { it in bookIdsInMetadata }) { "Archive has books missing from metadata" }
    }

    validateSnapshot(snapshot)
    return snapshot
}
