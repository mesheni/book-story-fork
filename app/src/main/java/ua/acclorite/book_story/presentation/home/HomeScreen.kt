/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.home

import android.os.Parcelable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.parcelize.Parcelize
import ua.acclorite.book_story.domain.model.home.normalizeHomeBlockOrder
import ua.acclorite.book_story.domain.model.home.visibleHomeBlocks
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.presentation.reader.ReaderScreen
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.home.HomeBackHandler
import ua.acclorite.book_story.ui.home.HomeContent
import ua.acclorite.book_story.ui.navigator.LocalNavigator

@Parcelize
object HomeScreen : Screen, Parcelable {

    @Composable
    override fun Content() {
        val model = hiltViewModel<HomeModel>()
        val state = model.state.collectAsStateWithLifecycle()
        val settings = LocalSettings.current
        val navigator = LocalNavigator.current

        val orderValue = settings.homeBlockOrder.value
        val hiddenValue = settings.homeHiddenBlocks.value
        val goalMinutes = settings.dailyReadingGoalMinutes.value
        val blocks = remember(orderValue, hiddenValue) {
            visibleHomeBlocks(normalizeHomeBlockOrder(orderValue), hiddenValue.toSet())
        }

        LaunchedEffect(Unit) { model.refresh() }

        HomeContent(
            state = state.value,
            blocks = blocks,
            goalMinutes = goalMinutes,
            openBook = { book ->
                HistoryScreen.insertHistoryChannel.trySend(book.id)
                navigator.push(ReaderScreen(book.id))
            },
            openNote = { note ->
                HistoryScreen.insertHistoryChannel.trySend(note.bookId)
                navigator.push(ReaderScreen(note.bookId, note.id))
            }
        )
        HomeBackHandler(doublePressExit = settings.doublePressExit.value)
    }
}
