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

    @Test
    fun emptyCategoriesWithDefaultTabVisibleProduceOneSafePage() {
        val books = listOf(
            SelectableBook(Book.default.copy(id = 1, title = "B", categories = listOf(1)), false),
            SelectableBook(Book.default.copy(id = 2, title = "A", categories = emptyList()), false)
        )

        val categories = libraryVisibleCategories(emptyList(), showDefaultCategory = true)
        val pages = buildCategorizedBooks(
            books = books,
            categories = emptyList(),
            showDefaultCategory = true,
            perCategorySort = false,
            sortOrder = LibrarySortOrder.NAME,
            sortOrderDescending = false
        )

        assertEquals(listOf(-1), categories.map { it.id })
        assertEquals(1, pages.size)
        assertEquals(listOf(2, 1), pages.single().map { it.data.id })
    }

    @Test
    fun missingDefaultCategorySynthesizesMatchingTabAndPage() {
        val custom = Category(id = 5, title = "Custom", order = 0)
        val books = listOf(
            SelectableBook(Book.default.copy(id = 1, title = "InCustom", categories = listOf(5)), false),
            SelectableBook(Book.default.copy(id = 2, title = "NoCategory", categories = emptyList()), false)
        )

        val categories = libraryVisibleCategories(listOf(custom), showDefaultCategory = true)
        val pages = buildCategorizedBooks(
            books = books,
            categories = listOf(custom),
            showDefaultCategory = true,
            perCategorySort = false,
            sortOrder = LibrarySortOrder.NAME,
            sortOrderDescending = false
        )

        assertEquals(listOf(-1, 5), categories.map { it.id })
        assertEquals(2, pages.size)
        assertEquals(listOf(2), pages[0].map { it.data.id })
        assertEquals(listOf(1), pages[1].map { it.data.id })
    }

    @Test
    fun pageCountAlwaysMatchesVisibleCategoryCount() {
        val default = Category(id = -1, title = "", order = -1)
        val custom = Category(id = 1, title = "Custom", order = 0)
        val books = listOf(
            SelectableBook(Book.default.copy(id = 1, title = "A", categories = listOf(1)), false),
            SelectableBook(Book.default.copy(id = 2, title = "B", categories = emptyList()), false)
        )
        val categoryLists = listOf(
            emptyList(),
            listOf(default),
            listOf(custom),
            listOf(default, custom)
        )

        categoryLists.forEach { categories ->
            listOf(true, false).forEach { showDefaultCategory ->
                val pages = buildCategorizedBooks(
                    books = books,
                    categories = categories,
                    showDefaultCategory = showDefaultCategory,
                    perCategorySort = false,
                    sortOrder = LibrarySortOrder.NAME,
                    sortOrderDescending = false
                )
                assertEquals(
                    libraryVisibleCategories(categories, showDefaultCategory).size,
                    pages.size
                )
            }
        }
    }
}
