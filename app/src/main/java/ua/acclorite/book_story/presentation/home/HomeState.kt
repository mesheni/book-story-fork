/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.home

import androidx.compose.runtime.Immutable
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.statistics.StatisticsSummary

@Immutable
data class HomeState(
    val books: List<Book> = emptyList(),
    val summary: StatisticsSummary? = null,
    val notes: List<Note> = emptyList(),
    val isLoading: Boolean = true
)
