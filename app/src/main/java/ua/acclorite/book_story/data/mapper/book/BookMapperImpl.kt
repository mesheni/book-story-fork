/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.mapper.book

import androidx.core.net.toUri
import ua.acclorite.book_story.R
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.data.local.dto.BookEntity
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import javax.inject.Inject

class BookMapperImpl @Inject constructor() : BookMapper {
    override fun toBookEntity(book: Book): BookEntity {
        return BookEntity(
            id = book.id,
            title = book.title,
            filePath = book.filePath,
            scrollIndex = book.scrollIndex,
            scrollOffset = book.scrollOffset,
            progress = book.progress,
            author = book.author.getAsString() ?: "",
            description = book.description,
            image = book.coverImage?.toString(),
            categories = book.categories,
            sourceUri = book.sourceUri,
            pdfOpenMode = book.pdfOpenMode?.name,
            pdfPage = book.pdfPage,
            pdfProgress = book.pdfProgress,
            contentHash = book.contentHash,
            archiveEntry = book.archiveEntry,
            series = book.series,
            seriesIndex = book.seriesIndex,
            manualSeriesOrder = book.manualSeriesOrder,
            tags = book.tags.ifEmpty { null },
            estimatedMinutesLeft = book.estimatedMinutesLeft
        )
    }

    override fun toBook(bookEntity: BookEntity): Book {
        return Book(
            id = bookEntity.id,
            title = bookEntity.title,
            author = bookEntity.author.let { author ->
                if (author.isNotBlank()) UIText.StringValue(author)
                else UIText.StringResource(R.string.unknown_author)
            },
            description = bookEntity.description,
            scrollIndex = bookEntity.scrollIndex,
            scrollOffset = bookEntity.scrollOffset,
            progress = bookEntity.progress,
            filePath = bookEntity.filePath,
            lastOpened = null,
            coverImage = bookEntity.image?.toUri(),
            categories = bookEntity.categories,
            sourceUri = bookEntity.sourceUri,
            pdfOpenMode = bookEntity.pdfOpenMode?.let { mode ->
                runCatching { PdfOpenMode.valueOf(mode) }.getOrNull()
            },
            pdfPage = bookEntity.pdfPage,
            pdfProgress = bookEntity.pdfProgress,
            contentHash = bookEntity.contentHash,
            archiveEntry = bookEntity.archiveEntry,
            series = bookEntity.series,
            seriesIndex = bookEntity.seriesIndex,
            manualSeriesOrder = bookEntity.manualSeriesOrder,
            tags = bookEntity.tags.orEmpty(),
            estimatedMinutesLeft = bookEntity.estimatedMinutesLeft
        )
    }
}