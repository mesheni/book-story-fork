/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.search.BookSearchIndexEntry
import ua.acclorite.book_story.domain.model.search.LibraryIndexState
import ua.acclorite.book_story.domain.model.search.LibrarySearchResult
import ua.acclorite.book_story.domain.model.search.SearchLocationType
import ua.acclorite.book_story.domain.model.search.normalizeSearchText
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.repository.LibrarySearchRepository
import ua.acclorite.book_story.domain.use_case.book.GetPdfPageTextsUseCase
import ua.acclorite.book_story.domain.use_case.book.GetTextUseCase
import ua.acclorite.book_story.domain.use_case.search.searchLibraryEntries
import ua.acclorite.book_story.domain.use_case.search.searchQueryTerms
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds and queries the derived local full-text index in the background.
 * Books are parsed only when their signature changed; deleted books are
 * dropped from the index. The index itself is not part of backups.
 */
@Singleton
class LibrarySearchIndexer @Inject constructor(
    private val bookRepository: BookRepository,
    private val getTextUseCase: GetTextUseCase,
    private val getPdfPageTextsUseCase: GetPdfPageTextsUseCase,
    private val searchRepository: LibrarySearchRepository,
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexMutex = Mutex()
    private var indexJob: Job? = null

    private val _state = MutableStateFlow(LibraryIndexState())
    val state: StateFlow<LibraryIndexState> = _state.asStateFlow()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    /** Starts a background pass if one is not already running. */
    fun requestIndex() {
        synchronized(this) {
            if (indexJob?.isActive == true) return
            indexJob = scope.launch { runCatching { ensureIndexed() } }
        }
    }

    suspend fun ensureIndexed() {
        indexMutex.withLock {
            if (_state.value.indexing) return
            val books = bookRepository.searchBooks("").getOrNull() ?: return
            searchRepository.deleteBooksNotIn(books.map { it.id })
            _state.value = LibraryIndexState(
                indexing = true,
                indexed = 0,
                total = books.size,
                failed = 0
            )
            var indexed = 0
            var failed = 0
            try {
                books.forEach { book ->
                    try {
                        val signature = bookIndexSignature(book)
                        if (searchRepository.getSignature(book.id) != signature) {
                            val chunks = buildChunks(book)
                            if (bookRepository.getBook(book.id).isFailure) {
                                searchRepository.deleteForBook(book.id)
                            } else {
                                searchRepository.replaceBookIndex(book.id, signature, chunks)
                            }
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        failed++
                    }
                    indexed++
                    _state.update { it.copy(indexed = indexed, failed = failed) }
                }
            } finally {
                _state.update { it.copy(indexing = false) }
                _revision.update { it + 1 }
            }
        }
    }

    suspend fun search(query: String, limit: Int = 100): List<LibrarySearchResult> {
        val terms = searchQueryTerms(query)
        if (terms.isEmpty()) return emptyList()
        val primary = terms.maxByOrNull { it.length } ?: return emptyList()
        val entries = searchRepository.searchByTerm(primary, 2000)
        if (entries.isEmpty()) return emptyList()
        val books = bookRepository.searchBooks("").getOrNull().orEmpty().associateBy { it.id }
        return searchLibraryEntries(entries, books, query, limit) { book ->
            book.author.asString(context).trim()
        }
    }

    private suspend fun buildChunks(book: Book): List<BookSearchIndexEntry> {
        val isPdf = book.filePath.endsWith(".pdf", ignoreCase = true)
        return if (isPdf && book.pdfOpenMode != PdfOpenMode.TEXT) {
            val pages = getPdfPageTextsUseCase(book.id).getOrThrow()
            pages.mapNotNull { page ->
                if (page.text.isBlank()) return@mapNotNull null
                BookSearchIndexEntry(
                    bookId = book.id,
                    locationType = SearchLocationType.PDF_PAGE,
                    locationValue = page.pageIndex,
                    text = page.text,
                    normalizedText = normalizeSearchText(page.text),
                    chapterTitle = null
                )
            }
        } else {
            val text: List<ReaderText> = getTextUseCase(book.id)
            val chunks = mutableListOf<BookSearchIndexEntry>()
            var chapterTitle: String? = null
            text.forEachIndexed { index, item ->
                when (item) {
                    is ReaderText.Chapter -> chapterTitle = item.title
                    is ReaderText.Text -> {
                        val raw = item.line.text
                        if (raw.isNotBlank()) {
                            chunks += BookSearchIndexEntry(
                                bookId = book.id,
                                locationType = SearchLocationType.TEXT,
                                locationValue = index,
                                text = raw,
                                normalizedText = normalizeSearchText(raw),
                                chapterTitle = chapterTitle
                            )
                        }
                    }
                    else -> Unit
                }
            }
            chunks
        }
    }
}

/** Changes whenever the indexed representation of a book can change. */
internal fun bookIndexSignature(book: Book): String = buildString {
    append("v1|")
    append(book.pdfOpenMode?.name ?: "AUTO")
    append('|')
    append(book.contentHash ?: "${book.filePath}|${book.sourceUri.orEmpty()}|${book.title}")
}
