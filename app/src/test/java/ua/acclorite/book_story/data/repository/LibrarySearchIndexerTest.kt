package ua.acclorite.book_story.data.repository

import org.junit.Assert.assertNotEquals
import org.junit.Test
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode

class LibrarySearchIndexerTest {
    private val book = Book.default.copy(
        id = 1,
        title = "Книга",
        filePath = "/books/book.epub",
        contentHash = "hash-1"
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
}
