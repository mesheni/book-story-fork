package ua.acclorite.book_story.domain.use_case.note

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.note.NoteSegment
import ua.acclorite.book_story.domain.model.reader.ReaderText
import androidx.compose.ui.text.AnnotatedString

class ExportNotesUseCaseTest {
    private val book = Book.default.copy(id = 1, title = "Идиот")
    private val text = listOf(
        ReaderText.Chapter(title = "Глава 1", nested = false),
        ReaderText.Text(AnnotatedString("Текст"))
    )
    private val note = Note(
        id = 7,
        bookId = 1,
        selectedText = "Красота спасёт мир",
        note = "Главная мысль",
        segments = listOf(NoteSegment(1, 0, 5)),
        createdAt = 1_700_000_000_000,
        tags = listOf("важное", "цитата"),
        favorite = true
    )

    @Test
    fun standardExportIncludesQuoteCommentLocationAndTags() {
        val output = ExportNotesUseCase()(book, "Достоевский", listOf(note), text) { "Стр. $it" }

        assertTrue(output.contains("# Идиот"))
        assertTrue(output.contains("_Достоевский_"))
        assertTrue(output.contains("> Красота спасёт мир"))
        assertTrue(output.contains("*Глава 1*"))
        assertTrue(output.contains("Главная мысль"))
        assertTrue(output.contains("Tags: #важное #цитата"))
    }

    @Test
    fun obsidianExportHasFrontmatterFragmentLinksAndBlockAnchors() {
        val output = ExportNotesUseCase()(
            entries = listOf(NotesExportEntry(book, "Достоевский", listOf(note), text)),
            options = NotesExportOptions(template = NotesExportTemplate.OBSIDIAN)
        )

        assertTrue(output.startsWith("---\n"))
        assertTrue(output.contains("title: \"Идиот\""))
        assertTrue(output.contains("author: \"Достоевский\""))
        assertTrue(output.contains("tags: [book-notes]"))
        assertTrue(output.contains("[[Идиот#Глава 1|Глава 1]]"))
        assertTrue(output.contains("#важное #цитата"))
        assertTrue(output.contains("^note-7"))
    }

    @Test
    fun multiBookExportGroupsNotesByBook() {
        val secondBook = Book.default.copy(id = 2, title = "Преступление и наказание")
        val secondNote = Note(
            id = 8,
            bookId = 2,
            selectedText = "Тварь ли я дрожащая",
            createdAt = 1_700_000_100_000
        )
        val output = ExportNotesUseCase()(
            entries = listOf(
                NotesExportEntry(book, "Достоевский", listOf(note), text),
                NotesExportEntry(secondBook, "Достоевский", listOf(secondNote), emptyList())
            ),
            options = NotesExportOptions(template = NotesExportTemplate.OBSIDIAN)
        )

        assertTrue(output.indexOf("# Идиот") < output.indexOf("# Преступление и наказание"))
        assertTrue(output.contains("Красота спасёт мир"))
        assertTrue(output.contains("Тварь ли я дрожащая"))
        // Only one frontmatter block for the multi-book document.
        assertTrue(output.count { it == '-' } >= 3)
        assertFalse(output.removePrefix("---\n").substringBefore("---\n").isEmpty())
    }

    @Test
    fun emptyNotesExportReturnsEmptyDocument() {
        assertTrue(ExportNotesUseCase()(book, "Автор", emptyList(), text) { "Стр. $it" }.isEmpty())
    }
}
