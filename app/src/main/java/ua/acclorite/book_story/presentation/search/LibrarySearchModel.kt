/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.acclorite.book_story.data.repository.LibrarySearchIndexer
import ua.acclorite.book_story.domain.model.search.LibraryIndexState
import ua.acclorite.book_story.domain.model.search.LibrarySearchResult
import javax.inject.Inject

data class LibrarySearchState(
    val query: String = "",
    val results: List<LibrarySearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val indexState: LibraryIndexState = LibraryIndexState()
)

@HiltViewModel
class LibrarySearchModel @Inject constructor(
    private val indexer: LibrarySearchIndexer
) : ViewModel() {

    private val _state = MutableStateFlow(LibrarySearchState(indexState = indexer.state.value))
    val state: StateFlow<LibrarySearchState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        indexer.requestIndex()
        viewModelScope.launch {
            indexer.state.collect { indexState ->
                _state.update { it.copy(indexState = indexState) }
            }
        }
        viewModelScope.launch {
            indexer.revision.collect {
                val query = _state.value.query
                if (query.isNotBlank()) runSearch(query)
            }
        }
    }

    /**
     * Called when the search screen enters composition. The ViewModel is
     * activity-scoped, so reset the query and refresh results against the
     * current index (and request an index pass if needed) on every visit.
     */
    fun onScreenStarted(initialQuery: String) {
        indexer.requestIndex()
        searchJob?.cancel()
        _state.value = LibrarySearchState(
            query = initialQuery,
            results = emptyList(),
            isSearching = initialQuery.isNotBlank(),
            indexState = indexer.state.value
        )
        if (initialQuery.isNotBlank()) {
            searchJob = viewModelScope.launch { runSearch(initialQuery) }
        }
    }

    fun onQueryChange(query: String) {
        submitQuery(query, debounce = true)
    }

    private fun submitQuery(query: String, debounce: Boolean) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(results = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            if (debounce) delay(250)
            runSearch(query)
        }
    }

    private suspend fun runSearch(query: String) {
        _state.update { it.copy(isSearching = true) }
        val results = try {
            indexer.search(query)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            emptyList()
        }
        if (_state.value.query.trim() == query.trim()) {
            _state.update { it.copy(results = results, isSearching = false) }
        }
    }
}
