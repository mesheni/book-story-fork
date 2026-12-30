/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.file

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import ua.acclorite.book_story.R
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.parseSeriesNumber
import java.io.InputStream
import javax.inject.Inject

/**
 * Pure FB2 metadata parser shared by plain `.fb2` files and entries inside
 * `.fb2.zip` archives. A document without a `FictionBook` root is rejected.
 */
class Fb2MetadataParser @Inject constructor() {
    fun parse(
        stream: InputStream,
        fallbackTitle: String,
        filePath: String,
        archiveEntry: String? = null
    ): Book? {
        return try {
            val document = Jsoup.parse(stream, null, "", Parser.xmlParser())
            if (document.selectFirst("FictionBook") == null) return null

            val title = document.selectFirst("book-title")?.text()?.trim()
                .takeUnless { it.isNullOrBlank() }
                ?: fallbackTitle

            val author = document.selectFirst("author")?.text()?.trim()
                .takeUnless { it.isNullOrBlank() }
                ?.let { UIText.StringValue(it) }
                ?: UIText.StringResource(R.string.unknown_author)

            val description = document.selectFirst("annotation")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }

            val sequence = document.selectFirst("title-info > sequence")
                ?: document.selectFirst("sequence")
            val series = sequence?.attr("name")?.trim()?.takeIf { it.isNotBlank() }
            val seriesIndex = parseSeriesNumber(sequence?.attr("number"))

            Book(
                title = title,
                author = author,
                description = description,
                scrollIndex = 0,
                scrollOffset = 0,
                progress = 0f,
                filePath = filePath,
                lastOpened = null,
                categories = emptyList(),
                coverImage = null,
                archiveEntry = archiveEntry,
                series = series,
                seriesIndex = seriesIndex
            )
        } catch (e: Exception) {
            null
        }
    }
}
