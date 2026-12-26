/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.file

import ua.acclorite.book_story.core.log.logE
import ua.acclorite.book_story.data.model.file.CachedFile
import ua.acclorite.book_story.domain.model.library.Book
import javax.inject.Inject

private const val TAG = "Fb2FileParser"

class Fb2FileParser @Inject constructor(
    private val metadataParser: Fb2MetadataParser
) : FileParser {

    override suspend fun parse(cachedFile: CachedFile): Book? {
        return try {
            val fallback = cachedFile.name.substringBeforeLast(".").trim()
            cachedFile.openInputStream()?.use { stream ->
                metadataParser.parse(
                    stream = stream,
                    fallbackTitle = fallback,
                    filePath = cachedFile.path
                )
            }
        } catch (e: Exception) {
            logE(TAG, "Could not parse file with message: ${e.message}.")
            null
        }
    }
}
