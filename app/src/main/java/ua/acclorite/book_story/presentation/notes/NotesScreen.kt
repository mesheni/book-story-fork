/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.notes

import android.os.Parcelable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.parcelize.Parcelize
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.presentation.reader.ReaderScreen
import ua.acclorite.book_story.presentation.study.StudyScreen
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.navigator.LocalNavigator
import ua.acclorite.book_story.ui.notes.NotesContent

@Parcelize
object NotesScreen : Screen, Parcelable {

    @Composable
    override fun Content() {
        val model = hiltViewModel<NotesModel>()
        val notes by model.notes.collectAsStateWithLifecycle()
        val books by model.books.collectAsStateWithLifecycle()
        val settings = LocalSettings.current
        val colorNames = settings.noteColorNames.value
        val navigator = LocalNavigator.current

        LaunchedEffect(Unit) { model.refreshBooks() }

        NotesContent(
            notes = notes,
            books = books,
            colorNames = colorNames,
            onUpdateColorNames = { names -> settings.noteColorNames.update(names) },
            onSaveNote = model::updateNote,
            onDeleteNote = model::deleteNote,
            onToggleFavorite = model::setFavorite,
            onCreateFlashcard = model::createFlashcard,
            onCreateDictionary = model::createDictionaryEntry,
            onBuildExport = model::buildExport,
            onShareExport = model::shareExport,
            onShareQuoteImage = model::shareQuoteImage,
            onOpenNote = { note ->
                HistoryScreen.insertHistoryChannel.trySend(note.bookId)
                navigator.push(ReaderScreen(note.bookId, note.id))
            },
            onOpenStudy = { navigator.push(StudyScreen) },
            onNavigateBack = { navigator.pop() }
        )
    }
}
