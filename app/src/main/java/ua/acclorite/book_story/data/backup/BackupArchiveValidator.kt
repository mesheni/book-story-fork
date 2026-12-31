/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Reads and validates a backup bundle completely (ZIP CRC, exact entry set,
 * metadata decode and book/cover ids) before the caller writes or prunes anything.
 * Archives from older versions without cover entries stay valid.
 */
suspend fun validateBackupBundle(
    input: InputStream,
    expectedBookIds: Set<Long>?,
    validateSnapshot: suspend (BackupSnapshot) -> Unit,
    expectedCoverIds: Set<Long>? = null
): BackupSnapshot {
    var metadataBytes: ByteArray? = null
    val seenBooks = mutableSetOf<Long>()
    val seenCovers = mutableSetOf<Long>()
    var totalBytes = 0L

    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            require(!entry.isDirectory) { "Directories are not allowed" }
            val metadataBuffer: ByteArrayOutputStream?
            val limit: Long
            if (entry.name == "metadata.json") {
                require(metadataBytes == null) { "Duplicate metadata" }
                metadataBuffer = ByteArrayOutputStream()
                limit = MAX_BACKUP_METADATA_BYTES
            } else {
                val bookId = BACKUP_BOOK_ENTRY.matchEntire(entry.name)
                    ?.groupValues?.get(1)?.toLongOrNull()
                val coverId = BACKUP_COVER_ENTRY.matchEntire(entry.name)
                    ?.groupValues?.get(1)?.toLongOrNull()
                when {
                    bookId != null -> {
                        require(seenBooks.add(bookId) && seenBooks.size <= MAX_BACKUP_ENTRIES) {
                            "Invalid book entry"
                        }
                        metadataBuffer = null
                        limit = MAX_BACKUP_BOOK_BYTES
                    }

                    coverId != null -> {
                        require(seenCovers.add(coverId) && seenCovers.size <= MAX_BACKUP_ENTRIES) {
                            "Invalid cover entry"
                        }
                        metadataBuffer = null
                        limit = MAX_BACKUP_COVER_BYTES
                    }

                    else -> throw IllegalArgumentException("Invalid book entry")
                }
            }

            val buffer = ByteArray(8192)
            var entryBytes = 0L
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                entryBytes += count
                totalBytes += count
                require(entryBytes <= limit && totalBytes <= MAX_BACKUP_TOTAL_BYTES) {
                    "Backup is too large"
                }
                metadataBuffer?.write(buffer, 0, count)
            }
            if (metadataBuffer != null) metadataBytes = metadataBuffer.toByteArray()
            zip.closeEntry()
        }
    }

    val metadata = requireNotNull(metadataBytes) { "Missing backup metadata" }
    val snapshot = decodeBackupMetadata(metadata.toString(Charsets.UTF_8))
    val bookIdsInMetadata = snapshot.tables["BookEntity"].orEmpty()
        .mapNotNull { (it["id"] as? BackupValue.Integer)?.value }
        .toSet()

    require(seenBooks.all { it in bookIdsInMetadata }) { "Archive has books missing from metadata" }
    require(seenCovers.all { it in bookIdsInMetadata }) { "Archive has covers missing from metadata" }
    if (expectedBookIds != null) {
        require(seenBooks == expectedBookIds) { "Archive book entries do not match" }
    }
    if (expectedCoverIds != null) {
        require(seenCovers == expectedCoverIds) { "Archive cover entries do not match" }
    }

    validateSnapshot(snapshot)
    return snapshot
}
