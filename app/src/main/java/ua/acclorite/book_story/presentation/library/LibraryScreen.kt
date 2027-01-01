/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.library

import android.os.Parcelable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.presentation.settings.SettingsModel
import ua.acclorite.book_story.ui.common.helpers.LocalActivity
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.library.LibraryContent
import ua.acclorite.book_story.ui.library.LibraryDetailPane
import ua.acclorite.book_story.ui.library.LibraryEffects
import ua.acclorite.book_story.ui.library.buildCategorizedBooks

@Parcelize
object LibraryScreen : Screen, Parcelable {

    @IgnoredOnParcel
    const val MOVE_DIALOG = "move_dialog"

    @IgnoredOnParcel
    const val DELETE_DIALOG = "delete_dialog"

    @IgnoredOnParcel
    const val FILTER_BOTTOM_SHEET = "filter_bottom_sheet"

    @IgnoredOnParcel
    val refreshListChannel: Channel<Long> = Channel(Channel.CONFLATED)

    @IgnoredOnParcel
    val scrollToPageCompositionChannel: Channel<Int> = Channel(Channel.CONFLATED)

    @IgnoredOnParcel
    private var initialPage = 0

    @OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3WindowSizeClassApi::class)
    @Composable
    override fun Content() {
        val screenModel = hiltViewModel<LibraryModel>()
        val settingsModel = hiltViewModel<SettingsModel>()
        val settings = LocalSettings.current

        val state = screenModel.state.collectAsStateWithLifecycle()
        val settingsState = settingsModel.state.collectAsStateWithLifecycle()

        val showDefaultCategory = remember(
            state.value.books,
            settingsState.value.categories,
            settings.libraryShowDefaultTab.value
        ) {
            derivedStateOf {
                val categories = settingsState.value.categories.filterNot { it.id == -1 }
                val categoryIds = categories.map { it.id }.toSet()
                state.value.books.any { book ->
                    book.data.categories.none { category -> category in categoryIds }
                } || categories.isEmpty() || settings.libraryShowDefaultTab.lastValue
            }
        }

        val focusRequester = remember { FocusRequester() }
        val refreshState = rememberPullRefreshState(
            refreshing = state.value.isRefreshing,
            onRefresh = {
                screenModel.onEvent(
                    LibraryEvent.OnRefreshList(
                        loading = false,
                        hideSearch = true
                    )
                )
            }
        )

        val booksState = state.value.books
        val categoriesState = settingsState.value.categories
        val showDefaultValue = showDefaultCategory.value
        val perCategorySortValue = settings.libraryPerCategorySort.value
        val sortOrderValue = settings.librarySortOrder.value
        val sortOrderDescendingValue = settings.librarySortOrderDescending.value
        // Single source of truth for the library pager: the same list drives
        // both the page count and the page content, so they cannot diverge.
        val categorizedBooks = remember(
            booksState,
            categoriesState,
            showDefaultValue,
            perCategorySortValue,
            sortOrderValue,
            sortOrderDescendingValue
        ) {
            derivedStateOf {
                buildCategorizedBooks(
                    books = booksState,
                    categories = categoriesState,
                    showDefaultCategory = showDefaultValue,
                    perCategorySort = perCategorySortValue,
                    sortOrder = sortOrderValue,
                    sortOrderDescending = sortOrderDescendingValue
                )
            }
        }

        val pagerState = rememberPagerState(
            initialPage = initialPage
        ) {
            categorizedBooks.value.size
        }
        DisposableEffect(Unit) { onDispose { initialPage = pagerState.currentPage } }

        LaunchedEffect(Unit) {
            scrollToPageCompositionChannel.receiveAsFlow().collectLatest {
                pagerState.scrollToPage(it)
            }
        }

        LibraryEffects(
            effects = screenModel.effects,
            focusRequester = focusRequester
        )

        val windowClass = calculateWindowSizeClass(activity = LocalActivity.current)
        val twoPane = windowClass.widthSizeClass == WindowWidthSizeClass.Expanded
        var selectedBookId by rememberSaveable { mutableStateOf<Int?>(null) }
        val currentPage = pagerState.currentPage
        val pageBooks = if (!twoPane) emptyList() else {
            categorizedBooks.value.getOrNull(currentPage).orEmpty()
        }
        LaunchedEffect(twoPane, pageBooks) {
            if (twoPane) {
                val visibleIds = pageBooks.map { it.data.id }.toSet()
                if (selectedBookId == null || selectedBookId !in visibleIds) {
                    selectedBookId = pageBooks.firstOrNull()?.data?.id
                }
            }
        }
        val detailBook = pageBooks
            .firstOrNull { it.data.id == selectedBookId }?.data
            ?: pageBooks.firstOrNull()?.data

        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .weight(if (twoPane) 0.58f else 1f)
                    .fillMaxHeight()
            ) {
                LibraryContent(
                    books = state.value.books,
                    selectedItemsCount = state.value.selectedItemsCount,
                    hasSelectedItems = state.value.hasSelectedItems,
                    titlePosition = settings.libraryTitlePosition.value,
                    readButton = settings.libraryShowReadButton.value,
                    showProgress = settings.libraryShowProgress.value,
                    showCategoryTabs = settings.libraryShowCategoryTabs.value,
                    showBookCount = settings.libraryShowBookCount.value,
                    showSearch = state.value.showSearch,
                    searchQuery = state.value.searchQuery,
                    bookCount = state.value.books.count(),
                    focusRequester = focusRequester,
                    pagerState = pagerState,
                    categorizedBooks = categorizedBooks,
                    isLoading = state.value.isLoading,
                    isRefreshing = state.value.isRefreshing,
                    doublePressExit = settings.doublePressExit.value,
                    layout = settings.libraryLayout.value,
                    gridSize = settings.libraryGridSize.value,
                    autoGridSize = settings.libraryAutoGridSize.value,
                    grouping = settings.libraryGrouping.value,
                    twoPane = twoPane,
                    onSelectBookForPane = { selectedBookId = it },
                    activeSmartCollection = state.value.activeSmartCollection,
                    selectedTag = state.value.selectedTag,
                    availableTags = state.value.availableTags,
                    hasReadingEstimates = state.value.hasReadingEstimates,
                    categories = categoriesState,
                    showDefaultCategory = showDefaultValue,
                    sortOrder = settings.librarySortOrder.value,
                    sortOrderDescending = settings.librarySortOrderDescending.value,
                    perCategorySort = settings.libraryPerCategorySort.value,
                    refreshState = refreshState,
                    dialog = state.value.dialog,
                    bottomSheet = state.value.bottomSheet,
                    updateCategory = settingsModel::onEvent,
                    changeSortOrder = { settings.librarySortOrder.update(it) },
                    changeSortOrderDescending = { settings.librarySortOrderDescending.update(it) },
                    selectBook = screenModel::onEvent,
                    searchVisibility = screenModel::onEvent,
                    requestFocus = screenModel::onEvent,
                    searchQueryChange = screenModel::onEvent,
                    search = screenModel::onEvent,
                    selectBooks = screenModel::onEvent,
                    clearSelectedBooks = screenModel::onEvent,
                    showMoveDialog = screenModel::onEvent,
                    actionMoveDialog = screenModel::onEvent,
                    actionDeleteDialog = screenModel::onEvent,
                    showDeleteDialog = screenModel::onEvent,
                    showFilterBottomSheet = screenModel::onEvent,
                    dismissBottomSheet = screenModel::onEvent,
                    selectSmartCollection = screenModel::onEvent,
                    selectTag = screenModel::onEvent,
                    dismissDialog = screenModel::onEvent,
                    navigateToBrowse = screenModel::onEvent,
                    navigateToReader = screenModel::onEvent,
                    navigateToBookInfo = screenModel::onEvent,
                    navigateToLibrarySettings = screenModel::onEvent
                )
            }
            if (twoPane) {
                Box(
                    Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                ) {
                    LibraryDetailPane(
                        book = detailBook,
                        allBooks = state.value.allBooks,
                        navigateToReader = { id ->
                            screenModel.onEvent(LibraryEvent.OnNavigateToReader(id))
                        },
                        navigateToBookInfo = { id ->
                            screenModel.onEvent(LibraryEvent.OnNavigateToBookInfo(id))
                        }
                    )
                }
            }
        }
    }
}