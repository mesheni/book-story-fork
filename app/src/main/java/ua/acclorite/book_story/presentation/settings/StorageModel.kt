/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.acclorite.book_story.data.storage.StorageManager
import ua.acclorite.book_story.data.storage.StorageUsage
import javax.inject.Inject

@Immutable
data class StorageState(
    val usage: StorageUsage? = null,
    val isLoading: Boolean = true,
    val showClearCacheDialog: Boolean = false,
    val showClearBooksDialog: Boolean = false
)

@HiltViewModel
class StorageModel @Inject constructor(
    private val storageManager: StorageManager
) : ViewModel() {
    private val _state = MutableStateFlow(StorageState())
    val state = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching { storageManager.usage() }
                .onSuccess { usage -> _state.update { it.copy(usage = usage, isLoading = false) } }
                .onFailure { _state.update { it.copy(isLoading = false) } }
        }
    }

    fun requestClearCache() {
        _state.update { it.copy(showClearCacheDialog = true) }
    }

    fun dismissClearCache() {
        _state.update { it.copy(showClearCacheDialog = false) }
    }

    fun confirmClearCache() {
        viewModelScope.launch {
            runCatching { storageManager.clearCache() }
            _state.update { it.copy(showClearCacheDialog = false) }
            refresh()
        }
    }

    fun requestClearBooks() {
        _state.update { it.copy(showClearBooksDialog = true) }
    }

    fun dismissClearBooks() {
        _state.update { it.copy(showClearBooksDialog = false) }
    }

    fun confirmClearBooks() {
        viewModelScope.launch {
            runCatching { storageManager.clearRestorableBookCopies() }
            _state.update { it.copy(showClearBooksDialog = false) }
            refresh()
        }
    }
}
