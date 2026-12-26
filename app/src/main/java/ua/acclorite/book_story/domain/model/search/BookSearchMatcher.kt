/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.search

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes a value for searching without touching the stored data:
 * NFC (so decomposed `ё` becomes a single character), lowercase, `ё` -> `е`,
 * trimmed and with inner whitespace runs collapsed to one space.
 */
fun normalizeSearchText(value: String): String {
    val lowered = Normalizer.normalize(value, Normalizer.Form.NFC)
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
    val result = StringBuilder(lowered.length)
    var pendingSpace = false
    lowered.forEach { char ->
        if (char.isWhitespace() || char == '\u00A0' || char == '\u200B' || char == '\uFEFF') {
            if (result.isNotEmpty()) pendingSpace = true
        } else {
            if (pendingSpace) {
                result.append(' ')
                pendingSpace = false
            }
            result.append(char)
        }
    }
    return result.toString()
}

/**
 * Matches a search [query] against a book's [title] and [author] the same way:
 * both sides are normalized with [normalizeSearchText], query tokens are
 * whitespace-separated, and every token must occur in title or author in any
 * order. Blank query matches everything. A missing/blank author is ignored.
 */
fun matchesBookSearch(query: String, title: String, author: String?): Boolean {
    val normalizedQuery = normalizeSearchText(query)
    if (normalizedQuery.isEmpty()) return true

    val normalizedTitle = normalizeSearchText(title)
    val normalizedAuthor = author?.let(::normalizeSearchText).orEmpty()
    val haystack = when {
        normalizedTitle.isEmpty() -> normalizedAuthor
        normalizedAuthor.isEmpty() -> normalizedTitle
        else -> "$normalizedTitle $normalizedAuthor"
    }
    if (haystack.isEmpty()) return false
    return normalizedQuery.split(' ').all { rawToken ->
        // Ignore surrounding punctuation in user queries ("достоевский,"),
        // but keep pure-symbol tokens ("%", "_") literal.
        val token = rawToken.trim { !it.isLetterOrDigit() }.ifEmpty { rawToken }
        haystack.contains(token)
    }
}
