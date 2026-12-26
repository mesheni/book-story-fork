/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.file

import ua.acclorite.book_story.core.helpers.ContentHasher
import ua.acclorite.book_story.core.log.logE
import ua.acclorite.book_story.data.model.file.CachedFile
import ua.acclorite.book_story.data.parser.archive.ZipFb2Reader
import ua.acclorite.book_story.domain.model.library.Book
import java.io.ByteArrayInputStream
import java.io.File
import javax.inject.Inject

private const val TAG = "Fb2ZipFileParser"

/**
 * Parses every FB2 book inside an `.fb2.zip` archive. Any corrupt or invalid
 * entry rejects the whole archive so no partial import can happen.
 */
class Fb2ZipFileParser @Inject constructor(
    private val metadataParser: Fb2MetadataParser
) {
    suspend fun parseAll(cachedFile: CachedFile): List<Book> {
        val rawFile = cachedFile.rawFile ?: return emptyList()
        return try {
            parseArchive(rawFile, cachedFile.path)
        } catch (e: Exception) {
            logE(TAG, "Could not parse FB2.ZIP with message: ${e.message}.")
            emptyList()
        } finally {
            rawFile.delete()
        }
    }

    internal fun parseArchive(archive: File, filePath: String): List<Book> {
        val entries = ZipFb2Reader.readFb2Entries(archive)
        return entries.map { entry ->
            val fallback = entry.name.substringAfterLast('/').substringBeforeLast('.')
            val book = metadataParser.parse(
                stream = ByteArrayInputStream(entry.bytes),
                fallbackTitle = fallback,
                filePath = filePath,
                archiveEntry = entry.name
            ) ?: throw IllegalArgumentException("Invalid FB2 entry: ${entry.name}")
            val contentHash = ByteArrayInputStream(entry.bytes).use(ContentHasher::sha256Hex)
            book.copy(contentHash = contentHash)
        }
    }
}
