/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.notes

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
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
import ua.acclorite.book_story.R
import ua.acclorite.book_story.data.export.QuoteImageData
import ua.acclorite.book_story.data.export.QuoteImageRenderer
import ua.acclorite.book_story.domain.model.export.notesExportFileName
import ua.acclorite.book_story.domain.model.export.quoteImageFileName
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.StudyCardKind
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.repository.NoteRepository
import ua.acclorite.book_story.domain.repository.StudyCardRepository
import ua.acclorite.book_story.domain.use_case.book.GetTextUseCase
import ua.acclorite.book_story.domain.use_case.note.ExportNotesUseCase
import ua.acclorite.book_story.domain.use_case.note.NotesExportEntry
import ua.acclorite.book_story.domain.use_case.note.NotesExportOptions
import ua.acclorite.book_story.domain.use_case.note.NotesExportTemplate
import java.io.File
import javax.inject.Inject

data class NotesExportPayload(
    val fileName: String,
    val content: String
)

@HiltViewModel
class NotesModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val studyCardRepository: StudyCardRepository,
    private val bookRepository: BookRepository,
    private val exportNotesUseCase: ExportNotesUseCase,
    private val getTextUseCase: GetTextUseCase,
    private val application: Application
) : ViewModel() {

    val notes: StateFlow<List<Note>> = noteRepository.getAllNotes()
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

    suspend fun updateNote(note: Note): Result<Unit> = noteRepository.updateNote(note)

    suspend fun deleteNote(noteId: Int): Result<Unit> = noteRepository.deleteNote(noteId)

    suspend fun setFavorite(note: Note, favorite: Boolean): Result<Unit> =
        noteRepository.updateNote(note.copy(favorite = favorite))

    suspend fun createFlashcard(note: Note): Result<Long> {
        val now = System.currentTimeMillis()
        return studyCardRepository.insertCard(
            StudyCard(
                kind = StudyCardKind.FLASHCARD,
                bookId = note.bookId,
                noteId = note.id,
                front = note.selectedText,
                back = note.note,
                context = note.selectedText,
                tags = note.tags,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun createDictionaryEntry(note: Note): Result<Long> {
        val now = System.currentTimeMillis()
        return studyCardRepository.insertCard(
            StudyCard(
                kind = StudyCardKind.DICTIONARY,
                bookId = note.bookId,
                noteId = note.id,
                front = note.selectedText,
                back = note.note,
                context = note.selectedText,
                tags = note.tags,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun buildExport(
        notesToExport: List<Note>,
        template: NotesExportTemplate
    ): NotesExportPayload? {
        if (notesToExport.isEmpty()) return null
        val booksById = _books.value.associateBy { it.id }
        val entries = notesToExport
            .filter { it.bookId in booksById }
            .groupBy { it.bookId }
            .mapNotNull { (bookId, bookNotes) ->
                val book = booksById[bookId] ?: return@mapNotNull null
                NotesExportEntry(
                    book = book,
                    author = book.author.asString(application),
                    notes = bookNotes.sortedByDescending { it.createdAt },
                    // Load the book text so chapter locations and Obsidian
                    // chapter fragment links resolve for library exports too.
                    text = if (bookNotes.any { it.segments.isNotEmpty() }) {
                        getTextUseCase(book.id)
                    } else emptyList(),
                    pdfPageLabel = { page ->
                        application.getString(R.string.note_pdf_page, page + 1)
                    }
                )
            }
            .sortedBy { it.book.title.lowercase() }
        if (entries.isEmpty()) return null
        val content = exportNotesUseCase(entries, NotesExportOptions(template = template))
        if (content.isBlank()) return null
        return NotesExportPayload(
            fileName = notesExportFileName(entries.map { it.book.title }),
            content = content
        )
    }

    suspend fun shareExport(payload: NotesExportPayload): Result<Uri> = withContext(Dispatchers.IO) {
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

    suspend fun shareQuoteImage(note: Note): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val book = _books.value.firstOrNull { it.id == note.bookId }
            val author = book?.author?.asString(application).orEmpty()
            val data = QuoteImageData(
                quote = note.selectedText,
                bookTitle = book?.title.orEmpty(),
                author = author,
                accentColor = note.color.toArgb()
            )
            QuoteImageRenderer.saveToCache(
                context = application,
                fileName = quoteImageFileName(note.id),
                data = data
            )
        }
    }
}
