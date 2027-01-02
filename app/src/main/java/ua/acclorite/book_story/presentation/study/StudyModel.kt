/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.study

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.domain.model.export.ankiExportFileName
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.repository.StudyCardRepository
import ua.acclorite.book_story.domain.use_case.study.ExportAnkiCardsUseCase
import java.io.File
import javax.inject.Inject

data class StudyExportPayload(
    val fileName: String,
    val content: String
)

@HiltViewModel
class StudyModel @Inject constructor(
    private val studyCardRepository: StudyCardRepository,
    private val bookRepository: BookRepository,
    private val exportAnkiCardsUseCase: ExportAnkiCardsUseCase,
    private val application: Application
) : ViewModel() {

    val cards: StateFlow<List<StudyCard>> = studyCardRepository.getAllCards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    init {
        refreshBooks()
    }

    fun refreshBooks() {
        viewModelScope.launch {
            _books.value = bookRepository.searchBooks("").getOrDefault(emptyList())
        }
    }

    suspend fun saveCard(card: StudyCard): Result<*> {
        val now = System.currentTimeMillis()
        return if (card.id == 0) {
            studyCardRepository.insertCard(
                card.copy(
                    createdAt = if (card.createdAt == 0L) now else card.createdAt,
                    updatedAt = now
                )
            )
        } else {
            studyCardRepository.updateCard(card.copy(updatedAt = now))
        }
    }

    suspend fun deleteCard(cardId: Int): Result<Unit> = studyCardRepository.deleteCard(cardId)

    suspend fun recordReview(card: StudyCard, known: Boolean): Result<Unit> =
        studyCardRepository.updateCard(
            card.copy(
                reviewCount = card.reviewCount + 1,
                knownCount = card.knownCount + if (known) 1 else 0,
                updatedAt = System.currentTimeMillis()
            )
        )

    suspend fun buildAnkiExport(cardsToExport: List<StudyCard>): StudyExportPayload? {
        if (cardsToExport.isEmpty()) return null
        val booksById = _books.value.associateBy { it.id }
        val titles = booksById.mapValues { it.value.title }
        val content = exportAnkiCardsUseCase(cardsToExport, titles)
        val usedBookTitles = cardsToExport
            .mapNotNull { it.bookId }
            .distinct()
            .mapNotNull { booksById[it]?.title }
        return StudyExportPayload(
            fileName = ankiExportFileName(usedBookTitles),
            content = content
        )
    }

    suspend fun shareAnkiExport(payload: StudyExportPayload): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val directory = File(application.cacheDir, "notes").apply { mkdirs() }
                val file = File(directory, payload.fileName)
                file.writeText(payload.content, Charsets.UTF_8)
                FileProvider.getUriForFile(
                    application,
                    "${application.packageName}.fileprovider",
                    file
                )
            }
        }
}
