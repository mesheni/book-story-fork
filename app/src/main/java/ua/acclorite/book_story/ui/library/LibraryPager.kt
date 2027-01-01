/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import ua.acclorite.book_story.core.helpers.compareByWithOrder
import ua.acclorite.book_story.domain.model.library.Category
import ua.acclorite.book_story.domain.model.library.LibraryGrouping
import ua.acclorite.book_story.domain.model.library.displayProgress
import ua.acclorite.book_story.domain.model.library.librarySections
import ua.acclorite.book_story.presentation.library.LibraryEvent
import ua.acclorite.book_story.presentation.library.model.LibraryLayout
import ua.acclorite.book_story.presentation.library.model.LibrarySortOrder
import ua.acclorite.book_story.presentation.library.model.LibraryTitlePosition
import ua.acclorite.book_story.presentation.library.model.SelectableBook
import ua.acclorite.book_story.ui.theme.DefaultTransition

/**
 * Categories shown as library tabs/pages, in the same order in both places.
 * A synthetic default category is added when the default tab is visible but
 * the default category row is not in [categories] yet (e.g. before the
 * settings database finishes loading), so the tab and page counts always match.
 */
internal fun libraryVisibleCategories(
    categories: List<Category>,
    showDefaultCategory: Boolean
): List<Category> {
    val defaultCategory = categories.firstOrNull { it.id == -1 }
        ?: Category(id = -1, title = "")
    val customCategories = categories
        .filterNot { it.id == -1 }
        .sortedBy { it.order }
    return if (showDefaultCategory) {
        listOf(defaultCategory) + customCategories
    } else {
        customCategories
    }
}

internal fun buildCategorizedBooks(
    books: List<SelectableBook>,
    categories: List<Category>,
    showDefaultCategory: Boolean,
    perCategorySort: Boolean,
    sortOrder: LibrarySortOrder,
    sortOrderDescending: Boolean
): List<List<SelectableBook>> {
    fun List<SelectableBook>.sortBooks(
        librarySortOrder: LibrarySortOrder,
        librarySortOrderDescending: Boolean
    ): List<SelectableBook> = sortedWith(
        compareByWithOrder(librarySortOrderDescending) { book ->
            when (librarySortOrder) {
                LibrarySortOrder.NAME -> book.data.title.trim()
                LibrarySortOrder.LAST_READ -> book.data.lastOpened
                LibrarySortOrder.PROGRESS -> book.data.displayProgress()
                LibrarySortOrder.AUTHOR -> book.data.author.getAsString()
            }
        }
    )

    val categoryIds = categories.map { it.id }.toSet()
    val categorizedBooks = libraryVisibleCategories(categories, showDefaultCategory)
        .map { category ->
            books.filter { book ->
                if (category.id == -1) {
                    book.data.categories.none { it in categoryIds }
                } else {
                    book.data.categories.any { it == category.id }
                }
            }.let { categoryBooks ->
                if (perCategorySort) {
                    categoryBooks.sortBooks(
                        category.sortOrder,
                        category.sortOrderDescending
                    )
                } else {
                    categoryBooks
                }
            }
        }
    return if (perCategorySort) {
        categorizedBooks
    } else {
        categorizedBooks.map { categoryBooks ->
            categoryBooks.sortBooks(sortOrder, sortOrderDescending)
        }
    }
}

@Composable
fun LibraryPager(
    categorizedBooks: State<List<List<SelectableBook>>>,
    pagerState: PagerState,
    layout: LibraryLayout,
    gridSize: Int,
    autoGridSize: Boolean,
    grouping: LibraryGrouping,
    twoPane: Boolean,
    onSelectBookForPane: (Int) -> Unit,
    hasSelectedItems: Boolean,
    titlePosition: LibraryTitlePosition,
    readButton: Boolean,
    showProgress: Boolean,
    isLoading: Boolean,
    isRefreshing: Boolean,
    selectBook: (LibraryEvent.OnSelectBook) -> Unit,
    navigateToBrowse: (LibraryEvent.OnNavigateToBrowse) -> Unit,
    navigateToBookInfo: (LibraryEvent.OnNavigateToBookInfo) -> Unit,
    navigateToReader: (LibraryEvent.OnNavigateToReader) -> Unit,
) {
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { index ->
        val category = remember(categorizedBooks, index) {
            derivedStateOf {
                categorizedBooks.value.getOrNull(index).orEmpty()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            DefaultTransition(visible = !isLoading) {
                val sections = remember(category.value, grouping) {
                    val byId = category.value.associateBy { it.data.id }
                    librarySections(category.value.map { it.data }, grouping).map { section ->
                        LibraryBookSection(
                            title = section.title,
                            books = section.books.mapNotNull { byId[it.id] }
                        )
                    }
                }
                LibraryLayout(
                    sections = sections,
                    grouping = grouping,
                    gridSize = gridSize,
                    autoGridSize = autoGridSize,
                    layout = layout
                ) { book ->
                    LibraryItem(
                        book = book,
                        layout = layout,
                        hasSelectedItems = hasSelectedItems,
                        titlePosition = titlePosition,
                        readButton = readButton,
                        showProgress = showProgress,
                        selectBook = { select ->
                            selectBook(
                                LibraryEvent.OnSelectBook(
                                    id = book.data.id,
                                    select = select
                                )
                            )
                        },
                        navigateToBookInfo = {
                            if (twoPane) {
                                onSelectBookForPane(book.data.id)
                            } else {
                                navigateToBookInfo(
                                    LibraryEvent.OnNavigateToBookInfo(
                                        book.data.id
                                    )
                                )
                            }
                        },
                        navigateToReader = {
                            navigateToReader(
                                LibraryEvent.OnNavigateToReader(
                                    book.data.id
                                )
                            )
                        }
                    )
                }
            }

            LibraryEmptyPlaceholder(
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                isBooksEmpty = category.value.isEmpty(),
                navigateToBrowse = navigateToBrowse
            )
        }
    }
}