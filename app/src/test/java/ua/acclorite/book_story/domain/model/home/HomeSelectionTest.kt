/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.note.Note

class HomeSelectionTest {
    @Test
    fun normalizesOrderDeduplicatesAndAppendsMissingBlocks() {
        assertEquals(
            listOf(
                HomeBlock.QUOTE,
                HomeBlock.DAILY_GOAL,
                HomeBlock.CONTINUE_READING,
                HomeBlock.RECENT_BOOKS
            ),
            normalizeHomeBlockOrder(listOf("quote", "unknown", "quote", "goal"))
        )
        assertEquals(
            HomeBlock.entries.toList(),
            normalizeHomeBlockOrder(emptyList())
        )
    }

    @Test
    fun filtersHiddenBlocksKeepingOrder() {
        val order = listOf(
            HomeBlock.QUOTE,
            HomeBlock.DAILY_GOAL,
            HomeBlock.RECENT_BOOKS
        )
        assertEquals(
            listOf(HomeBlock.QUOTE, HomeBlock.RECENT_BOOKS),
            visibleHomeBlocks(order, setOf(HomeBlock.DAILY_GOAL.id))
        )
    }

    @Test
    fun continueReadingUsesLastOpenedThenHighestProgress() {
        val recent = Book.default.copy(id = 1, lastOpened = 30L, progress = 0.1f)
        val older = Book.default.copy(id = 2, lastOpened = 10L, progress = 0.9f)
        assertEquals(recent, continueReadingBook(listOf(older, recent)))

        val started = Book.default.copy(id = 3, lastOpened = null, progress = 0.4f)
        val moreStarted = Book.default.copy(id = 4, lastOpened = null, progress = 0.7f)
        val untouched = Book.default.copy(id = 5, lastOpened = null, progress = 0f)
        assertEquals(moreStarted, continueReadingBook(listOf(started, untouched, moreStarted)))
        assertNull(continueReadingBook(listOf(untouched)))
        assertNull(continueReadingBook(emptyList()))
    }

    @Test
    fun continueReadingUsesNativePdfProgress() {
        val pdf = Book.default.copy(
            id = 6,
            lastOpened = null,
            pdfOpenMode = PdfOpenMode.NATIVE_PDF,
            progress = 0f,
            pdfProgress = 0.5f
        )
        val epub = Book.default.copy(id = 7, lastOpened = null, progress = 0.3f)
        val untouchedPdf = Book.default.copy(
            id = 8,
            lastOpened = null,
            pdfOpenMode = PdfOpenMode.NATIVE_PDF,
            progress = 0f,
            pdfProgress = 0f
        )

        assertEquals(pdf, continueReadingBook(listOf(epub, untouchedPdf, pdf)))
        assertNull(continueReadingBook(listOf(untouchedPdf)))
    }

    @Test
    fun dailyQuoteIsDeterministicAndIgnoresBlankQuotes() {
        val notes = listOf(
            Note(id = 1, bookId = 1, selectedText = "  "),
            Note(id = 2, bookId = 1, selectedText = "First quote"),
            Note(id = 3, bookId = 2, selectedText = "Second quote"),
            Note(id = 4, bookId = 2, selectedText = "Third quote")
        )
        assertEquals(2, pickDailyQuote(notes, 0L)?.id)
        assertEquals(2, pickDailyQuote(notes, 3L)?.id)
        assertEquals(3, pickDailyQuote(notes, 1L)?.id)
        assertEquals(4, pickDailyQuote(notes, 2L)?.id)
        assertNull(pickDailyQuote(listOf(Note(id = 1, bookId = 1, selectedText = "")), 0L))
    }
}
