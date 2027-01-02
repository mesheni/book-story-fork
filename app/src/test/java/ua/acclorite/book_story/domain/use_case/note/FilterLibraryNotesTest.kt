package ua.acclorite.book_story.domain.use_case.note

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.Color
import ua.acclorite.book_story.domain.model.note.Note

class FilterLibraryNotesTest {
    @Test fun findsTextOrCommentWithoutCaseSensitivity() {
        val notes = listOf(
            Note(id = 1, bookId = 1, selectedText = "First Quote"),
            Note(id = 2, bookId = 2, selectedText = "Other", note = "My QUOTE"),
            Note(id = 3, bookId = 1, selectedText = "Different")
        )
        assertEquals(listOf(1, 2), filterLibraryNotes(notes, " quote ", null).map { it.id })
        assertEquals(listOf(2), filterLibraryNotes(notes, "quote", 2).map { it.id })
    }

    @Test fun emptySearchIncludesAllNotes() {
        val notes = listOf(Note(id = 1, selectedText = "Text"))
        assertEquals(notes, filterLibraryNotes(notes, " ", null))
    }

    @Test fun combinesColorBookAndSearchFilters() {
        val notes = listOf(
            Note(id = 1, bookId = 1, selectedText = "Quote", color = Color.Red),
            Note(id = 2, bookId = 1, selectedText = "Quote", color = Color.Blue),
            Note(id = 3, bookId = 2, selectedText = "Quote", color = Color.Red),
            Note(id = 4, bookId = 1, selectedText = "Other", color = Color.Red)
        )
        assertEquals(listOf(1), filterLibraryNotes(notes, "quote", 1, Color.Red).map { it.id })
    }

    @Test
    fun filtersByTagFavoriteAndAllowedBooks() {
        val notes = listOf(
            Note(id = 1, bookId = 1, selectedText = "Quote", tags = listOf("Важное"), favorite = true),
            Note(id = 2, bookId = 2, selectedText = "Quote", tags = listOf("ёлка")),
            Note(id = 3, bookId = 3, selectedText = "Quote", tags = listOf("другое"), favorite = true)
        )

        assertEquals(listOf(1, 2), filterLibraryNotes(notes, "", null, tag = "важное").map { it.id } + filterLibraryNotes(notes, "", null, tag = "елка").map { it.id })
        assertEquals(listOf(1, 3), filterLibraryNotes(notes, "", null, favoritesOnly = true).map { it.id })
        assertEquals(listOf(2, 3), filterLibraryNotes(notes, "", null, allowedBookIds = setOf(2, 3)).map { it.id })
    }

    @Test
    fun searchMatchesTagsAndNormalizesYo() {
        val notes = listOf(
            Note(id = 1, bookId = 1, selectedText = "Ёлка", note = ""),
            Note(id = 2, bookId = 1, selectedText = "Другое", tags = listOf("ёжик"))
        )

        assertEquals(listOf(1), filterLibraryNotes(notes, "елка", null).map { it.id })
        assertEquals(listOf(2), filterLibraryNotes(notes, "ЕЖИК", null).map { it.id })
    }

    @Test
    fun filtersLargeCollectionWithinInteractiveBudget() {
        val notes = (1..20_000).map { index ->
            Note(
                id = index,
                bookId = index % 50,
                selectedText = if (index % 7 == 0) "Нужная цитата $index" else "Обычный текст $index",
                note = if (index % 11 == 0) "Комментарий" else "",
                tags = if (index % 13 == 0) listOf("важное") else emptyList(),
                favorite = index % 17 == 0
            )
        }
        val started = System.nanoTime()
        val result = filterLibraryNotes(notes, "цитата", null, tag = "важное")
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertTrue("Expected matches", result.isNotEmpty())
        assertTrue("Filtering 20k notes took ${elapsedMs}ms", elapsedMs < 1_500)
    }
}
