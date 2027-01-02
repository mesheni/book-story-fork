/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.note

import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.note.cleanNoteTag
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.reader.ReaderText.Chapter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

enum class NotesExportTemplate {
    STANDARD,
    OBSIDIAN
}

/** One book's notes and the context needed to render them. */
data class NotesExportEntry(
    val book: Book,
    val author: String,
    val notes: List<Note>,
    val text: List<ReaderText> = emptyList(),
    val pdfPageLabel: (Int) -> String = { (it + 1).toString() }
)

data class NotesExportOptions(
    val template: NotesExportTemplate = NotesExportTemplate.STANDARD,
    val includeFragmentLinks: Boolean = true,
    val includeTags: Boolean = true
)

/**
 * Renders notes (quotes + comments) as Markdown.
 * Single-book callers use the standard template; the notes screen can export
 * several books at once and pick the Obsidian template with frontmatter,
 * block anchors and fragment links.
 */
class ExportNotesUseCase @Inject constructor() {

    operator fun invoke(
        book: Book,
        author: String,
        notes: List<Note>,
        text: List<ReaderText>,
        pdfPageLabel: (Int) -> String
    ): String = invoke(
        entries = listOf(NotesExportEntry(book, author, notes, text, pdfPageLabel)),
        options = NotesExportOptions()
    )

    operator fun invoke(
        entries: List<NotesExportEntry>,
        options: NotesExportOptions = NotesExportOptions()
    ): String {
        val nonEmpty = entries.filter { it.notes.isNotEmpty() }
        if (nonEmpty.isEmpty()) return ""
        return when (options.template) {
            NotesExportTemplate.STANDARD -> renderStandard(nonEmpty, options)
            NotesExportTemplate.OBSIDIAN -> renderObsidian(nonEmpty, options)
        }
    }

    private fun renderStandard(entries: List<NotesExportEntry>, options: NotesExportOptions): String {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault())
        return buildString {
            entries.forEachIndexed { entryIndex, entry ->
                if (entryIndex > 0) appendLine()
                appendLine("# ${entry.book.title}")
                if (entry.author.isNotBlank()) {
                    appendLine()
                    appendLine("_${entry.author}_")
                }
                appendLine()

                entry.notes.forEach { note ->
                    appendLine("---")
                    appendLine()
                    appendLine("> ${note.selectedText.replace("\n", "\n> ")}")
                    appendLine()

                    noteLocation(note, entry)?.let { location ->
                        appendLine("*$location*")
                        appendLine()
                    }

                    if (note.note.isNotBlank()) {
                        appendLine(note.note)
                        appendLine()
                    }

                    if (options.includeTags && note.tags.isNotEmpty()) {
                        appendLine("Tags: ${markdownTags(note.tags)}")
                        appendLine()
                    }

                    appendLine(
                        "<sub>${formatter.format(Instant.ofEpochMilli(note.createdAt))}</sub>"
                    )
                    appendLine()
                }
            }
        }
    }

    private fun renderObsidian(entries: List<NotesExportEntry>, options: NotesExportOptions): String {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault())
        return buildString {
            appendLine("---")
            if (entries.size == 1) {
                appendLine("title: \"${yamlEscape(entries.single().book.title)}\"")
                appendLine("author: \"${yamlEscape(entries.single().author)}\"")
            }
            appendLine("tags: [book-notes]")
            appendLine("---")
            appendLine()

            var quoteNumber = 0
            entries.forEachIndexed { entryIndex, entry ->
                if (entryIndex > 0) appendLine()
                appendLine("# ${entry.book.title}")
                if (entry.author.isNotBlank()) {
                    appendLine()
                    appendLine("_${entry.author}_")
                }
                appendLine()

                val linkBook = wikilinkSafe(entry.book.title)
                entry.notes.forEach { note ->
                    quoteNumber++
                    appendLine("## Quote $quoteNumber")
                    appendLine()
                    appendLine("> ${note.selectedText.replace("\n", "\n> ")}")
                    appendLine()

                    val location = noteLocation(note, entry)
                    if (options.includeFragmentLinks) {
                        val link = if (location != null) {
                            "[[$linkBook#${wikilinkSafe(location)}|$location]]"
                        } else {
                            "[[$linkBook]]"
                        }
                        appendLine("- **Location:** $link")
                    } else if (location != null) {
                        appendLine("- **Location:** $location")
                    }

                    if (options.includeTags && note.tags.isNotEmpty()) {
                        appendLine("- **Tags:** ${obsidianTags(note.tags)}")
                    }
                    if (options.includeFragmentLinks) {
                        appendLine("- **Anchor:** ^note-${note.id}")
                    }
                    appendLine()

                    if (note.note.isNotBlank()) {
                        appendLine(note.note)
                        appendLine()
                    }

                    appendLine("<sub>${formatter.format(Instant.ofEpochMilli(note.createdAt))}</sub>")
                    appendLine()
                    if (options.includeFragmentLinks) {
                        appendLine("^note-${note.id}")
                    }
                    appendLine()
                }
            }
        }
    }

    private fun noteLocation(note: Note, entry: NotesExportEntry): String? {
        note.pageIndex?.let { return entry.pdfPageLabel(it) }

        val anchor = note.segments.firstOrNull()?.listItemIndex ?: return null
        val text = entry.text
        if (text.isEmpty()) return null
        for (i in anchor.coerceIn(text.indices) downTo 0) {
            val title = (text[i] as? Chapter)?.title
            if (title != null) return title
        }
        return null
    }

    private fun markdownTags(tags: List<String>): String =
        tags.map { "#" + tagToken(it) }.joinToString(" ")

    private fun obsidianTags(tags: List<String>): String =
        tags.map { "#" + tagToken(it) }.joinToString(" ")

    private fun tagToken(tag: String): String =
        cleanNoteTag(tag).replace(Regex("\\s+"), "_")

    private fun yamlEscape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")

    private fun wikilinkSafe(value: String): String =
        value.replace(Regex("[\\[\\]|#^\\n\\r]"), " ").replace(Regex("\\s+"), " ").trim()
}
