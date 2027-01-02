package ua.acclorite.book_story.domain.model.note

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTagsTest {
    @Test
    fun parsesCommaSemicolonAndNewlineSeparatedTags() {
        assertEquals(
            listOf("важное", "цитата", "мысль"),
            parseNoteTags(" важное, #цитата; мысль\nважное ")
        )
    }

    @Test
    fun deduplicatesCaseAndYoInsensitivelyPreservingFirstSpelling() {
        assertEquals(
            listOf("Ёлка", "Еда"),
            parseNoteTags("Ёлка, ёлка, Еда, еда")
        )
    }

    @Test
    fun boundsTagCountAndLength() {
        val tags = parseNoteTags((1..30).joinToString(",") { "tag$it" })
        assertEquals(MAX_NOTE_TAGS, tags.size)
        assertEquals(MAX_NOTE_TAG_LENGTH, cleanNoteTag("x".repeat(80)).length)
    }

    @Test
    fun emptyInputProducesNoTags() {
        assertTrue(parseNoteTags("  , #, ; ").isEmpty())
    }

    @Test
    fun codecRoundTripsAndRejectsMalformedJson() {
        val tags = listOf("важное", "quote \"1\"", "ёлка")
        assertEquals(tags, decodeNoteTags(encodeNoteTags(tags)))
        assertTrue(decodeNoteTags(null).isEmpty())
        assertTrue(decodeNoteTags("not json").isEmpty())
        assertTrue(decodeNoteTags("[]").isEmpty())
    }
}
