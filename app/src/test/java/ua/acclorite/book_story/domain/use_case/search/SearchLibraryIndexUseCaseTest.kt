package ua.acclorite.book_story.domain.use_case.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.search.BookSearchIndexEntry
import ua.acclorite.book_story.domain.model.search.SearchLocationType
import ua.acclorite.book_story.domain.model.search.normalizeSearchText

class SearchLibraryIndexUseCaseTest {
    private val book1 = Book.default.copy(id = 1, title = "Идиот", author = UIText.StringValue("Достоевский"))
    private val book2 = Book.default.copy(id = 2, title = "Война и мир", author = UIText.StringValue("Толстой"))
    private val books = mapOf(1 to book1, 2 to book2)

    private fun entry(
        bookId: Int,
        locationValue: Int,
        text: String,
        type: SearchLocationType = SearchLocationType.TEXT,
        chapterTitle: String? = null
    ) = BookSearchIndexEntry(
        bookId = bookId,
        locationType = type,
        locationValue = locationValue,
        text = text,
        normalizedText = normalizeSearchText(text),
        chapterTitle = chapterTitle
    )

    @Test
    fun findsMatchesAcrossBooksCaseAndYoInsensitively() {
        val entries = listOf(
            entry(1, 10, "Красота спасёт мир", chapterTitle = "Глава 1"),
            entry(2, 0, "Обычный текст", type = SearchLocationType.PDF_PAGE),
            entry(2, 4, "Елка и ёжик")
        )
        val results = SearchLibraryIndexUseCase()(entries, books, "ЕЛКА")

        assertEquals(1, results.size)
        assertEquals(2, results.single().bookId)
        assertEquals(4, results.single().locationValue)
        assertEquals("Толстой", results.single().author)
    }

    @Test
    fun requiresAllQueryTermsInSameChunkAndHonorsLimit() {
        val entries = listOf(
            entry(1, 1, "Преступление и наказание"),
            entry(1, 2, "наказание без первого слова"),
            entry(2, 3, "Преступление и наказание"),
            entry(2, 4, "Преступление и наказание")
        )
        val query = "преступление наказание"

        val all = SearchLibraryIndexUseCase()(entries, books, query)
        assertEquals(3, all.size)

        val limited = SearchLibraryIndexUseCase()(entries, books, query, limit = 2)
        assertEquals(2, limited.size)
    }

    @Test
    fun excerptContainsOriginalCasingAroundMatch() {
        val text = "Длинный текст до этого места, который не помещается в сниппет. " +
            "Красота Спасёт Мир — фраза из романа. И продолжение текста после неё, " +
            "которое тоже не должно попасть в короткий сниппет."
        val excerpt = buildSearchExcerpt(text, listOf("спасет"))
        assertTrue(excerpt.contains("Спасёт"))
        assertTrue(excerpt.length < text.length)
    }

    @Test
    fun emptyQueryReturnsNothing() {
        val entries = listOf(entry(1, 0, "Текст"))
        assertTrue(SearchLibraryIndexUseCase()(entries, books, "   ").isEmpty())
    }

    @Test
    fun ignoresSurroundingQueryPunctuation() {
        val entries = listOf(entry(1, 0, "Красота спасёт мир"))
        val results = SearchLibraryIndexUseCase()(entries, books, "«Красота», спасёт!")
        assertEquals(1, results.size)
        assertEquals(1, results.single().bookId)
    }
}
