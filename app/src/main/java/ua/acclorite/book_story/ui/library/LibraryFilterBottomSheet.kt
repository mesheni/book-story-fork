/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.acclorite.book_story.domain.model.library.Category
import ua.acclorite.book_story.domain.model.library.LibrarySmartCollection
import ua.acclorite.book_story.presentation.library.LibraryEvent
import ua.acclorite.book_story.presentation.library.model.LibrarySortOrder
import ua.acclorite.book_story.presentation.settings.SettingsEvent
import ua.acclorite.book_story.ui.common.components.common.LazyColumnWithScrollbar
import ua.acclorite.book_story.ui.common.components.modal_bottom_sheet.ModalBottomSheet
import ua.acclorite.book_story.ui.settings.library.display.LibraryDisplaySubcategory
import ua.acclorite.book_story.ui.settings.library.sort.components.LibrarySortOption
import ua.acclorite.book_story.ui.settings.library.tabs.LibraryTabsSubcategory

private var initialPage = 0

@Composable
fun LibraryFilterBottomSheet(
    categories: List<Category>,
    showDefaultCategory: Boolean,
    categoriesPagerState: PagerState,
    sortOrder: LibrarySortOrder,
    sortOrderDescending: Boolean,
    perCategorySort: Boolean,
    activeSmartCollection: LibrarySmartCollection?,
    selectedTag: String?,
    availableTags: List<String>,
    hasReadingEstimates: Boolean,
    changeSortOrder: (LibrarySortOrder) -> Unit,
    changeSortOrderDescending: (Boolean) -> Unit,
    updateCategory: (SettingsEvent.OnUpdateCategory) -> Unit,
    selectSmartCollection: (LibraryEvent.OnSelectSmartCollection) -> Unit,
    selectTag: (LibraryEvent.OnSelectTag) -> Unit,
    dismissBottomSheet: (LibraryEvent.OnDismissBottomSheet) -> Unit
) {
    val currentCategory = remember(
        categories,
        showDefaultCategory,
        categoriesPagerState.currentPage
    ) {
        derivedStateOf {
            val visibleCategories = libraryVisibleCategories(categories, showDefaultCategory)
            visibleCategories.getOrNull(categoriesPagerState.currentPage)
                ?: visibleCategories.firstOrNull()
        }
    }

    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage) { 3 }
    DisposableEffect(Unit) { onDispose { initialPage = pagerState.currentPage } }

    ModalBottomSheet(
        hasFixedHeight = true,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.5f),
        dragHandle = {},
        onDismissRequest = {
            dismissBottomSheet(LibraryEvent.OnDismissBottomSheet)
        },
        sheetGesturesEnabled = false
    ) {
        LibraryFilterBottomSheetTabRow(
            currentPage = pagerState.currentPage,
            scrollToPage = {
                scope.launch {
                    pagerState.animateScrollToPage(it)
                }
            }
        )

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> {
                    LazyColumnWithScrollbar(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 18.dp)
                    ) {
                        val category = currentCategory.value
                        LibrarySortOption(
                            sortOrder = if (perCategorySort) category?.sortOrder ?: sortOrder
                            else sortOrder,
                            sortOrderDescending = if (perCategorySort) category?.sortOrderDescending ?: sortOrderDescending
                            else sortOrderDescending,
                            onChange = { sortOrder, sortOrderDescending ->
                                if (perCategorySort) {
                                    category?.copy(
                                        sortOrder = sortOrder,
                                        sortOrderDescending = sortOrderDescending
                                    )?.let { updated ->
                                        updateCategory(
                                            SettingsEvent.OnUpdateCategory(updated)
                                        )
                                    }
                                } else {
                                    changeSortOrder(sortOrder)
                                    changeSortOrderDescending(sortOrderDescending)
                                }
                            }
                        )
                    }
                }

                1 -> {
                    LazyColumnWithScrollbar(modifier = Modifier.fillMaxSize()) {
                        LibraryDisplaySubcategory(
                            showTitle = false
                        )
                        LibraryTabsSubcategory(
                            titleColor = { MaterialTheme.colorScheme.onSurface },
                            showDivider = false
                        )
                    }
                }

                2 -> {
                    LibrarySmartCollectionsPage(
                        activeSmartCollection = activeSmartCollection,
                        selectedTag = selectedTag,
                        availableTags = availableTags,
                        hasReadingEstimates = hasReadingEstimates,
                        selectSmartCollection = { collection ->
                            selectSmartCollection(
                                LibraryEvent.OnSelectSmartCollection(collection)
                            )
                        },
                        selectTag = { tag ->
                            selectTag(LibraryEvent.OnSelectTag(tag))
                        }
                    )
                }
            }
        }
    }
}