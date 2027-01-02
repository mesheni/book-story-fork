/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.study

import android.os.Parcelable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.parcelize.Parcelize
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.ui.navigator.LocalNavigator
import ua.acclorite.book_story.ui.study.StudyContent

@Parcelize
object StudyScreen : Screen, Parcelable {

    @Composable
    override fun Content() {
        val model = hiltViewModel<StudyModel>()
        val cards by model.cards.collectAsStateWithLifecycle()
        val books by model.books.collectAsStateWithLifecycle()
        val navigator = LocalNavigator.current

        LaunchedEffect(Unit) { model.refreshBooks() }

        StudyContent(
            cards = cards,
            books = books,
            onSaveCard = model::saveCard,
            onDeleteCard = model::deleteCard,
            onReviewCard = model::recordReview,
            onBuildAnkiExport = model::buildAnkiExport,
            onShareAnkiExport = model::shareAnkiExport,
            onNavigateBack = { navigator.pop() }
        )
    }
}
