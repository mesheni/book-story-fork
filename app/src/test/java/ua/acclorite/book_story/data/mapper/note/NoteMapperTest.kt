package ua.acclorite.book_story.data.mapper.note

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.data.local.dto.NoteEntity
import ua.acclorite.book_story.domain.model.note.Note

class NoteMapperTest {
    private val mapper = NoteMapperImpl()

    @Test
    fun roundTripsTagsAndFavorite() {
        val note = Note(
            id = 3,
            bookId = 1,
            selectedText = "Цитата",
            note = "Комментарий",
            tags = listOf("важное", "цитата"),
            favorite = true,
            createdAt = 1234L
        )

        val back = mapper.toNote(mapper.toNoteEntity(note))

        assertEquals(note.id, back.id)
        assertEquals(note.bookId, back.bookId)
        assertEquals(note.selectedText, back.selectedText)
        assertEquals(note.note, back.note)
        assertEquals(listOf("важное", "цитата"), back.tags)
        assertTrue(back.favorite)
    }

    @Test
    fun mapsOldEntityWithoutNewColumnsToEmptyDefaults() {
        val entity = NoteEntity(
            id = 4,
            bookId = 1,
            selectedText = "Старая",
            note = "",
            color = 1,
            createdAt = 10L,
            tagsJson = null,
            favorite = null
        )

        val note = mapper.toNote(entity)

        assertTrue(note.tags.isEmpty())
        assertFalse(note.favorite)
    }
}
