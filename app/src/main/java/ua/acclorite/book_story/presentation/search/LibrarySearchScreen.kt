/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.search

import android.os.Parcelable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.parcelize.Parcelize
import ua.acclorite.book_story.domain.model.search.SearchLocationType
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.presentation.reader.ReaderScreen
import ua.acclorite.book_story.ui.navigator.LocalNavigator
import ua.acclorite.book_story.ui.search.LibrarySearchContent

@Parcelize
data class LibrarySearchScreen(
    val initialQuery: String = "",
    /** Identifies this navigation instance so returning from a book keeps state. */
    val sessionKey: String = ""
) : Screen, Parcelable {

    @Composable
    override fun Content() {
        val model = hiltViewModel<LibrarySearchModel>()
        val state by model.state.collectAsStateWithLifecycle()
        val navigator = LocalNavigator.current

        LaunchedEffect(sessionKey) { model.onScreenStarted(sessionKey, initialQuery) }

        LibrarySearchContent(
            state = state,
            onQueryChange = model::onQueryChange,
            onNavigateBack = { navigator.pop() },
            onOpenResult = { result ->
                HistoryScreen.insertHistoryChannel.trySend(result.bookId)
                navigator.push(
                    ReaderScreen(
                        bookId = result.bookId,
                        textItemIndex = if (result.locationType == SearchLocationType.TEXT) {
                            result.locationValue
                        } else null,
                        pdfPage = if (result.locationType == SearchLocationType.PDF_PAGE) {
                            result.locationValue
                        } else null
                    )
                )
            }
        )
    }
}
