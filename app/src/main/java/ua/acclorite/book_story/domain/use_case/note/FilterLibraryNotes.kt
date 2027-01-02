package ua.acclorite.book_story.domain.use_case.note

import androidx.compose.ui.graphics.Color
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.note.normalizeNoteTag
import ua.acclorite.book_story.domain.model.search.normalizeSearchText

/**
 * Filters the library notes in a single pass. All string comparisons use the
 * shared search normalization (lowercase, NFC, ё -> е, collapsed whitespace);
 * the stored note data itself is never modified.
 */
fun filterLibraryNotes(
    notes: List<Note>,
    query: String,
    bookId: Int?,
    color: Color? = null,
    tag: String? = null,
    favoritesOnly: Boolean = false,
    allowedBookIds: Set<Int>? = null
): List<Note> {
    val term = normalizeSearchText(query)
    val normalizedTag = tag?.let(::normalizeNoteTag)?.takeIf { it.isNotEmpty() }
    return notes.filter { note ->
        if (bookId != null && note.bookId != bookId) return@filter false
        if (color != null && note.color != color) return@filter false
        if (favoritesOnly && !note.favorite) return@filter false
        if (normalizedTag != null && note.tags.none { normalizeNoteTag(it) == normalizedTag }) {
            return@filter false
        }
        if (allowedBookIds != null && note.bookId !in allowedBookIds) return@filter false
        if (term.isEmpty()) return@filter true
        normalizeSearchText(note.selectedText).contains(term) ||
            normalizeSearchText(note.note).contains(term) ||
            note.tags.any { normalizeSearchText(it).contains(term) }
    }
}
