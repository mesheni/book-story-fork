package ua.acclorite.book_story.domain.model.note

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteColorNamesTest {
    @Test
    fun codecRoundTripsCustomNamesByColorKey() {
        val colors = Note.COLORS
        val names = mapOf(
            noteColorKey(colors[0]) to "Важное",
            noteColorKey(colors[2]) to "  Цитаты   для эссе  "
        )

        val decoded = decodeNoteColorNames(encodeNoteColorNames(names))

        assertEquals("Важное", decoded[noteColorKey(colors[0])])
        assertEquals("Цитаты для эссе", decoded[noteColorKey(colors[2])])
    }

    @Test
    fun skipsBlankNamesAndKeepsSignedArgbKeys() {
        val yellow = Note.DEFAULT_COLOR
        val encoded = encodeNoteColorNames(
            mapOf(noteColorKey(yellow) to "   ", noteColorKey(Color.Red) to "Red")
        )
        val decoded = decodeNoteColorNames(encoded)

        assertTrue(decoded.containsKey(Color.Red.toArgb()))
        assertEquals(1, decoded.size)
        assertTrue(!decoded.containsKey(noteColorKey(yellow)))
    }

    @Test
    fun malformedInputProducesEmptyMap() {
        assertTrue(decodeNoteColorNames(null).isEmpty())
        assertTrue(decodeNoteColorNames("oops").isEmpty())
    }

    @Test
    fun sanitizesLongAndMultilineNames() {
        assertEquals(MAX_NOTE_COLOR_NAME_LENGTH, sanitizeNoteColorName("a\nb ".repeat(80)).length)
        assertEquals("a b", sanitizeNoteColorName("  a\n  b "))
    }
}
