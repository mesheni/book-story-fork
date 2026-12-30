/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.Category
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.presentation.library.model.LibrarySortOrder
import ua.acclorite.book_story.presentation.library.model.SelectableBook

class LibraryPagingTest {
    @Test
    fun progressSortUsesNativePdfProgress() {
        val pdf = Book.default.copy(
            id = 1,
            title = "PDF",
            pdfOpenMode = PdfOpenMode.NATIVE_PDF,
            progress = 0f,
            pdfProgress = 0.9f,
            categories = listOf(1)
        )
        val epub = Book.default.copy(
            id = 2,
            title = "EPUB",
            progress = 0.4f,
            categories = listOf(1)
        )
        val pages = buildCategorizedBooks(
            books = listOf(SelectableBook(epub, false), SelectableBook(pdf, false)),
            categories = listOf(Category(id = 1, title = "All")),
            showDefaultCategory = false,
            perCategorySort = false,
            sortOrder = LibrarySortOrder.PROGRESS,
            sortOrderDescending = true
        )

        assertEquals(listOf(1, 2), pages.single().map { it.data.id })
    }
}
