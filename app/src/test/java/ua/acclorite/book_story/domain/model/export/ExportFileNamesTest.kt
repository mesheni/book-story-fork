package ua.acclorite.book_story.domain.model.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportFileNamesTest {
    @Test
    fun sanitizesUnsafePathCharacters() {
        val name = notesExportFileName(listOf("../../etc/passwd:*.md"))
        assertFalse(name.contains("/"))
        assertFalse(name.contains(".."))
        assertTrue(name.endsWith("-notes.md"))
    }

    @Test
    fun buildsStableNamesForSingleMultipleAndEmptyTitles() {
        assertEquals("notes.md", notesExportFileName(emptyList()))
        assertEquals("library-notes.md", notesExportFileName(listOf("A", "B")))
        assertEquals("anki-cards.txt", ankiExportFileName(listOf("A", "B")))
        assertEquals("quote-42.png", quoteImageFileName(42))
    }
}
