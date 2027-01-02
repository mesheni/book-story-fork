package ua.acclorite.book_story.data.repository

import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.core.CoverImage
import ua.acclorite.book_story.domain.model.file.File as BookFile
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.reader.PdfPageText
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.search.BookSearchIndexEntry
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.repository.LibrarySearchRepository
import ua.acclorite.book_story.domain.repository.PdfPageTextRepository
import ua.acclorite.book_story.domain.use_case.book.GetPdfPageTextsUseCase

class LibrarySearchIndexerTest {
    private val book = Book.default.copy(
        id = 1,
        title = "Книга",
        filePath = "/books/book.epub",
        contentHash = "hash-1"
    )

    private fun validText(text: String): Result<List<ReaderText>> = Result.success(
        listOf(
            ReaderText.Chapter(title = "Глава 1", nested = false),
            ReaderText.Text(AnnotatedString(text))
        )
    )

    @Test
    fun signatureChangesWithPdfModeAndContent() {
        assertNotEquals(
            bookIndexSignature(book),
            bookIndexSignature(book.copy(pdfOpenMode = PdfOpenMode.NATIVE_PDF))
        )
        assertNotEquals(
            bookIndexSignature(book),
            bookIndexSignature(book.copy(contentHash = "hash-2"))
        )
        assertNotEquals(
            bookIndexSignature(book),
            bookIndexSignature(book.copy(contentHash = null, filePath = "/books/other.epub"))
        )
    }

    @Test
    fun failedExtractionDoesNotSaveSignatureAndIsRetriedLater() = runBlocking {
        val bookRepository = FakeBookRepository().apply {
            books[book.id] = book
            texts[book.id] = { Result.failure(IllegalStateException("temporary read error")) }
        }
        val searchRepository = FakeLibrarySearchRepository()
        val indexer = LibrarySearchIndexer(
            bookRepository = bookRepository,
            getPdfPageTextsUseCase = GetPdfPageTextsUseCase(FakePdfPageTextRepository()),
            searchRepository = searchRepository
        )

        indexer.ensureIndexed()

        assertNull(searchRepository.signatures[book.id])
        assertTrue(searchRepository.replaceCalls.isEmpty())
        assertEquals(1, indexer.state.value.failed)

        // The access recovers: the next pass indexes the book because no
        // successful signature was stored for the failed attempt.
        bookRepository.texts[book.id] = { validText("Красота спасёт мир") }
        indexer.ensureIndexed()

        assertNotNull(searchRepository.signatures[book.id])
        assertEquals(1, searchRepository.replaceCalls.size)
        assertEquals(0, indexer.state.value.failed)
        assertTrue(searchRepository.index[book.id].orEmpty().any { "спасёт" in it.text })
    }

    @Test
    fun multiWordSearchRequiresAllTermsBeforeApplyingLimit() {
        val query = buildSearchIndexQuery(listOf("история", "рима"), limit = 2000)

        assertEquals(listOf("история", "рима"), query.args)
        assertEquals(2, Regex("instr\\(normalizedText, \\?\\) > 0").findAll(query.sql).count())
        assertTrue(query.sql.trimEnd().endsWith("LIMIT 2000"))
        assertTrue(query.sql.contains("AND"))
    }

    @Test
    fun searchPassesAllQueryTermsToRepository() = runBlocking {
        val searchRepository = FakeLibrarySearchRepository()
        val bookRepository = FakeBookRepository().apply { books[book.id] = book }
        searchRepository.index[book.id] = listOf(
            BookSearchIndexEntry(
                bookId = book.id,
                locationType = ua.acclorite.book_story.domain.model.search.SearchLocationType.TEXT,
                locationValue = 1,
                text = "История Рима",
                normalizedText = "история рима",
                chapterTitle = "Глава 1"
            ),
            BookSearchIndexEntry(
                bookId = book.id,
                locationType = ua.acclorite.book_story.domain.model.search.SearchLocationType.TEXT,
                locationValue = 2,
                text = "История Рима",
                normalizedText = "история рима",
                chapterTitle = "Глава 2"
            )
        )
        val indexer = LibrarySearchIndexer(
            bookRepository = bookRepository,
            getPdfPageTextsUseCase = GetPdfPageTextsUseCase(FakePdfPageTextRepository()),
            searchRepository = searchRepository
        )

        val results = indexer.search("История Рима", limit = 1)

        assertEquals(listOf("история", "рима"), searchRepository.lastTerms)
        assertEquals(1, results.size)
        assertEquals("Книга", results.single().bookTitle)
    }

    @Test
    fun repeatedIndexRequestDuringActivePassRunsAnotherPassForNewBooks() = runBlocking {
        val secondBook = Book.default.copy(
            id = 2,
            title = "Вторая",
            filePath = "/books/second.epub",
            contentHash = "hash-2"
        )
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val bookRepository = FakeBookRepository().apply {
            books[book.id] = book
            texts[book.id] = { validText("Первая книга") }
            texts[secondBook.id] = { validText("Вторая книга") }
            getTextHook = { id ->
                if (id == book.id && !firstStarted.isCompleted) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                }
            }
        }
        val searchRepository = FakeLibrarySearchRepository()
        val indexer = LibrarySearchIndexer(
            bookRepository = bookRepository,
            getPdfPageTextsUseCase = GetPdfPageTextsUseCase(FakePdfPageTextRepository()),
            searchRepository = searchRepository
        )

        indexer.requestIndex()
        withTimeout(5_000) { firstStarted.await() }

        // A book is imported while the first pass is still running; the
        // request must not be dropped.
        bookRepository.books[secondBook.id] = secondBook
        indexer.requestIndex()
        releaseFirst.complete(Unit)

        withTimeout(5_000) {
            while (indexer.revision.value < 2L) delay(10)
        }

        assertNotNull(searchRepository.signatures[book.id])
        assertNotNull(searchRepository.signatures[secondBook.id])
        assertEquals(0, indexer.state.value.failed)
        assertFalse(indexer.state.value.indexing)
    }

    private class FakePdfPageTextRepository : PdfPageTextRepository {
        override suspend fun getPageTexts(
            bookId: Int,
            onProgress: (Float) -> Unit
        ): Result<List<PdfPageText>> = Result.success(emptyList())
    }

    private class FakeBookRepository : BookRepository {
        val books = linkedMapOf<Int, Book>()
        val texts = mutableMapOf<Int, () -> Result<List<ReaderText>>>()
        var getTextHook: (suspend (Int) -> Unit)? = null

        override suspend fun searchBooks(query: String): Result<List<Book>> =
            Result.success(books.values.toList())

        override suspend fun getBook(bookId: Int): Result<Book> =
            books[bookId]?.let { Result.success(it) }
                ?: Result.failure(NoSuchElementException("Book $bookId"))

        override suspend fun getText(
            bookId: Int,
            onProgress: (Float) -> Unit
        ): Result<List<ReaderText>> {
            getTextHook?.invoke(bookId)
            return texts[bookId]?.invoke() ?: Result.success(emptyList())
        }

        override suspend fun getBooksBySourceUri(sourceUri: String): Result<List<Book>> =
            Result.failure(UnsupportedOperationException())

        override suspend fun getBookByContentHash(contentHash: String): Result<Book> =
            Result.failure(UnsupportedOperationException())

        override suspend fun getFileFromBook(bookId: Int): Result<BookFile> =
            Result.failure(UnsupportedOperationException())

        override suspend fun addBook(book: Book): Result<Unit> =
            Result.failure(UnsupportedOperationException())

        override suspend fun updateBook(book: Book): Result<Unit> =
            Result.failure(UnsupportedOperationException())

        override suspend fun deleteBook(book: Book): Result<Unit> =
            Result.failure(UnsupportedOperationException())

        override suspend fun getDefaultCover(book: Book): Result<CoverImage?> =
            Result.failure(UnsupportedOperationException())
    }

    private class FakeLibrarySearchRepository : LibrarySearchRepository {
        val signatures = mutableMapOf<Int, String>()
        val index = mutableMapOf<Int, List<BookSearchIndexEntry>>()
        val replaceCalls = mutableListOf<Int>()
        var lastTerms: List<String>? = null
        var deleteNotInCalls = 0

        override suspend fun getSignature(bookId: Int): String? = signatures[bookId]

        override suspend fun replaceBookIndex(
            bookId: Int,
            signature: String,
            entries: List<BookSearchIndexEntry>
        ) {
            replaceCalls += bookId
            signatures[bookId] = signature
            index[bookId] = entries
        }

        override suspend fun deleteForBook(bookId: Int) {
            signatures.remove(bookId)
            index.remove(bookId)
        }

        override suspend fun deleteBooksNotIn() {
            deleteNotInCalls++
        }

        override suspend fun clear() {
            signatures.clear()
            index.clear()
        }

        override suspend fun searchByTerms(
            terms: List<String>,
            limit: Int
        ): List<BookSearchIndexEntry> {
            lastTerms = terms
            return index.values.flatten()
                .filter { entry -> terms.all { it in entry.normalizedText } }
                .take(limit)
        }
    }
}
