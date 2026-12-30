/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.domain.repository.NoteRepository
import ua.acclorite.book_story.domain.use_case.book.SearchBooksUseCase
import ua.acclorite.book_story.domain.use_case.statistics.GetStatisticsSummaryUseCase
import javax.inject.Inject

@HiltViewModel
class HomeModel @Inject constructor(
    private val searchBooksUseCase: SearchBooksUseCase,
    private val getStatisticsSummaryUseCase: GetStatisticsSummaryUseCase,
    noteRepository: NoteRepository
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            noteRepository.getAllNotes().collect { notes ->
                _state.update { it.copy(notes = notes) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val books = withContext(Dispatchers.Default) {
                runCatching { searchBooksUseCase("") }.getOrDefault(emptyList())
            }
            val summary = withContext(Dispatchers.Default) {
                runCatching { getStatisticsSummaryUseCase() }.getOrNull()
            }
            _state.update {
                it.copy(
                    books = books,
                    summary = summary,
                    isLoading = false
                )
            }
        }
    }
}
