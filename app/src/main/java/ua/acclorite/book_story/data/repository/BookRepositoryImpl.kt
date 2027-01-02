/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.core.CoverImage
import ua.acclorite.book_story.data.local.room.BookDatabase
import ua.acclorite.book_story.data.mapper.book.BookMapper
import ua.acclorite.book_story.data.mapper.file.FileMapper
import ua.acclorite.book_story.data.parser.cover.CoverParser
import ua.acclorite.book_story.data.parser.text.TextParser
import ua.acclorite.book_story.data.service.ExternalPdfSnapshotStore
import ua.acclorite.book_story.domain.model.file.File
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.search.matchesBookSearch
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.service.FileProvider
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
class BookRepositoryImpl @Inject constructor(
    private val database: BookDatabase,
    private val bookMapper: BookMapper,
    private val fileMapper: FileMapper,
    private val coverParser: CoverParser,
    private val textParser: TextParser,
    private val fileProvider: FileProvider,
    private val snapshots: ExternalPdfSnapshotStore,
    private val searchIndexer: Provider<LibrarySearchIndexer>
) : BookRepository {

    override suspend fun searchBooks(query: String): Result<List<Book>> = runCatching {
        withContext(Dispatchers.IO) {
            database.bookDao.getAllBooks()
                .filter { matchesBookSearch(query, it.title, it.author) }
                .map { bookMapper.toBook(it) }
        }
    }

    override suspend fun getBook(bookId: Int): Result<Book> = runCatching {
        withContext(Dispatchers.IO) {
            database.bookDao.findBookById(bookId).let {
                if (it == null) throw NoSuchElementException("Couldn't get book [$bookId].")
                else bookMapper.toBook(it)
            }
        }
    }

    override suspend fun getBooksBySourceUri(sourceUri: String): Result<List<Book>> =
        try {
            Result.success(
                withContext(Dispatchers.IO) {
                    database.bookDao.findBooksBySourceUri(sourceUri).map(bookMapper::toBook)
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }

    override suspend fun getBookByContentHash(contentHash: String): Result<Book> = runCatching {
        withContext(Dispatchers.IO) {
            database.bookDao.findBookByContentHash(contentHash).let {
                if (it == null) throw NoSuchElementException("Couldn't get book by content hash.")
                else bookMapper.toBook(it)
            }
        }
    }

    override suspend fun getText(bookId: Int, onProgress: (Float) -> Unit): Result<List<ReaderText>> {
        return withContext(Dispatchers.IO) {
            getBook(bookId)
                .mapCatching { book ->
                    val file = fileProvider.getFileFromBook(book).getOrThrow()
                    if (book.archiveEntry != null) {
                        textParser.parseArchive(file, book.archiveEntry, onProgress)
                    } else {
                        textParser.parse(file, onProgress)
                    }
                }
        }
    }

    override suspend fun getFileFromBook(bookId: Int): Result<File> {
        return withContext(Dispatchers.IO) {
            getBook(bookId)
                .mapCatching { fileProvider.getFileFromBook(it).getOrThrow() }
                .mapCatching { fileMapper.toFile(it) }
        }
    }

    override suspend fun addBook(book: Book): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) {
            database.bookDao.insertBook(bookMapper.toBookEntity(book))
        }
        // Index the new book in the background; if a pass is running, the
        // indexer queues another pass instead of dropping this request.
        searchIndexer.get().requestIndex()
    }

    override suspend fun updateBook(book: Book): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) {
            database.bookDao.updateBook(bookMapper.toBookEntity(book)).also {
                if (it == 0) throw Exception("Could not update book in database.")
            }
        }
    }

    override suspend fun deleteBook(book: Book): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) {
            database.bookDao.deleteBook(bookMapper.toBookEntity(book)).also {
                if (it == 0) throw Exception("Could not delete book in database.")
                database.pdfPageTextDao.deletePagesForBook(book.id)
                database.noteDao.deleteNotesForBook(book.id)
                database.bookmarkDao.deleteBookmarksForBook(book.id)
                database.studyCardDao.deleteCardsForBook(book.id)
                database.bookSearchIndexDao.deleteForBook(book.id)
            }
            book.sourceUri?.let { sourceUri ->
                snapshots.withLock {
                    if (database.bookDao.countBooksBySourceUri(sourceUri) == 0 &&
                        !snapshots.isImportActive(sourceUri)
                    ) {
                        snapshots.delete(sourceUri)
                    }
                }
            }
        }
    }

    override suspend fun getDefaultCover(book: Book): Result<CoverImage?> = runCatching {
        return withContext(Dispatchers.IO) {
            fileProvider.getFileFromBook(book).mapCatching {
                coverParser.parse(it)
            }
        }
    }
}
