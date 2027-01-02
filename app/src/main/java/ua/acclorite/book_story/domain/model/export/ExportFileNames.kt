/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.export

private val ILLEGAL_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

/** Makes a user-supplied title safe for a file name (no path separators/control chars). */
fun sanitizeExportFileName(raw: String, fallback: String = "export", maxLength: Int = 60): String {
    val cleaned = raw.replace(ILLEGAL_FILE_CHARS, "_")
        .replace(Regex("\\.{2,}"), "_")
        .trim()
        .trim('.')
        .replace(Regex("\\s+"), " ")
        .take(maxLength)
        .trim()
    return cleaned.ifBlank { fallback }
}

fun notesExportFileName(bookTitles: List<String>): String {
    val base = when (bookTitles.size) {
        0 -> "notes"
        1 -> "${sanitizeExportFileName(bookTitles.single())}-notes"
        else -> "library-notes"
    }
    return "$base.md"
}

fun ankiExportFileName(bookTitles: List<String>): String {
    val base = when (bookTitles.size) {
        0 -> "anki-cards"
        1 -> "${sanitizeExportFileName(bookTitles.single())}-anki"
        else -> "anki-cards"
    }
    return "$base.txt"
}

fun quoteImageFileName(noteId: Int): String = "quote-$noteId.png"
