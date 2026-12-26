/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.book

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.core.CoverImage
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.file.File
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.service.CoverImageHandler
import java.io.File as JavaFile

class AddBookUseCaseTest {
    private class FakeBookRepository(
        val books: MutableList<Book> = mutableListOf(),
        private val failAdd: Boolean = false
    ) : BookRepository {
        val added = mutableListOf<Book>()
        val updated = mutableListOf<Book>()

        override suspend fun searchBooks(query: String) = Result.success(emptyList<Book>())
        override suspend fun getBook(bookId: Int) = books.firstOrNull { it.id == bookId }
            ?.let { Result.success(it) } ?: Result.failure(NoSuchElementException())
        override suspend fun getBookBySourceUri(sourceUri: String) = books.firstOrNull { it.sourceUri == sourceUri }
            ?.let { Result.success(it) } ?: Result.failure(NoSuchElementException())
        override suspend fun getBookByContentHash(contentHash: String) = books.firstOrNull { it.contentHash == contentHash }
            ?.let { Result.success(it) } ?: Result.failure(NoSuchElementException())
        override suspend fun getText(bookId: Int, onProgress: (Float) -> Unit) = Result.success(emptyList<ReaderText>())
        override suspend fun getFileFromBook(bookId: Int): Result<File> =
            Result.failure(NoSuchElementException())
        override suspend fun addBook(book: Book): Result<Unit> {
            if (failAdd) return Result.failure(IllegalStateException("disk full"))
            added.add(book)
            return Result.success(Unit)
        }
        override suspend fun updateBook(book: Book): Result<Unit> {
            updated.add(book)
            return Result.success(Unit)
        }
        override suspend fun deleteBook(book: Book) = Result.success(Unit)
        override suspend fun getDefaultCover(book: Book): Result<CoverImage?> = Result.success(null)
    }

    private class FakeCoverImageHandler : CoverImageHandler {
        override suspend fun saveCover(coverImage: CoverImage): Result<JavaFile> =
            Result.failure(UnsupportedOperationException())
        override suspend fun deleteCover(coverImage: Uri) = Result.success(Unit)
        override suspend fun compressCover(coverImage: CoverImage) = Result.success(coverImage)
    }

    private fun book(id: Int = 0, title: String, hash: String?, progress: Float = 0f) = Book(
        id = id,
        title = title,
        author = UIText.StringValue("Достоевский"),
        description = null,
        filePath = "/books/$title.epub",
        coverImage = null,
        scrollIndex = 0,
        scrollOffset = 0,
        progress = progress,
        lastOpened = null,
        categories = emptyList(),
        contentHash = hash
    )

    @Test
    fun exactDuplicateUnderAnotherNameDoesNotReplaceExistingBook() = runBlocking {
        val existing = book(id = 5, title = "Преступление и наказание", hash = "same-hash", progress = 0.6f)
        val repository = FakeBookRepository(books = mutableListOf(existing))
        val useCase = AddBookUseCase(repository, FakeCoverImageHandler())

        val outcome = useCase(
            book(title = "Преступление и наказание (копия файла)", hash = "same-hash"),
            null
        )

        assertEquals(AddBookOutcome.Duplicate(existingBookId = 5), outcome)
        assertTrue(repository.added.isEmpty())
        assertTrue(repository.updated.isEmpty())
        assertEquals(0.6f, repository.books.single().progress)
        assertEquals("Преступление и наказание", repository.books.single().title)
    }

    @Test
    fun sameTitleDifferentEditionIsAddedSeparately() = runBlocking {
        val existing = book(id = 7, title = "Преступление и наказание", hash = "original-hash", progress = 0.4f)
        val repository = FakeBookRepository(books = mutableListOf(existing))
        val useCase = AddBookUseCase(repository, FakeCoverImageHandler())

        val outcome = useCase(
            book(title = "Преступление и наказание", hash = "another-edition-hash"),
            null
        )

        assertEquals(AddBookOutcome.Added, outcome)
        assertEquals(1, repository.added.size)
        assertEquals("another-edition-hash", repository.added.single().contentHash)
        assertTrue(repository.updated.isEmpty())
        assertEquals(0.4f, repository.books.single().progress)
    }

    @Test
    fun booksWithoutHashAreAddedWithoutDuplicateCheck() = runBlocking {
        val repository = FakeBookRepository()
        val useCase = AddBookUseCase(repository, FakeCoverImageHandler())

        assertEquals(AddBookOutcome.Added, useCase(book(title = "Legacy", hash = null), null))
        assertEquals(1, repository.added.size)
    }

    @Test
    fun summarizesAddOutcomesForFeedback() {
        val summary = summarizeAddOutcomes(
            listOf(
                AddBookOutcome.Added,
                AddBookOutcome.Duplicate(5),
                AddBookOutcome.Failed("disk full"),
                AddBookOutcome.Added
            )
        )
        assertEquals(2, summary.addedCount)
        assertEquals(1, summary.duplicateCount)
        assertEquals(1, summary.failedCount)
        assertTrue(summary.hasAdded)
        assertFalse(summarizeAddOutcomes(listOf(AddBookOutcome.Duplicate(1))).hasAdded)
    }

    @Test
    fun reportsFailureWhenInsertFails() = runBlocking {
        val repository = FakeBookRepository(failAdd = true)
        val useCase = AddBookUseCase(repository, FakeCoverImageHandler())

        val outcome = useCase(book(title = "Book", hash = "hash"), null)
        assertTrue(outcome is AddBookOutcome.Failed)
    }
}
