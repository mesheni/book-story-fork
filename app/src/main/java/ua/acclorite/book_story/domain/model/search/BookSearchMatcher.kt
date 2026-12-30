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

private val TRIMMABLE_PUNCTUATION_CATEGORIES = setOf(
    CharCategory.DASH_PUNCTUATION,
    CharCategory.START_PUNCTUATION,
    CharCategory.END_PUNCTUATION,
    CharCategory.CONNECTOR_PUNCTUATION,
    CharCategory.OTHER_PUNCTUATION,
    CharCategory.INITIAL_QUOTE_PUNCTUATION,
    CharCategory.FINAL_QUOTE_PUNCTUATION
)

// Characters that are technically punctuation/symbols but change the meaning of
// a term when stripped from its edge: C++, C#, 100%, A&B, @user, file_name...
private val MEANINGFUL_EDGE_SYMBOLS = setOf('+', '#', '%', '&', '@', '_', '*')

private fun Char.isEdgePunctuation(): Boolean =
    category in TRIMMABLE_PUNCTUATION_CATEGORIES && this !in MEANINGFUL_EDGE_SYMBOLS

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
        // Ignore surrounding punctuation in user queries ("достоевский,") while
        // keeping meaningful trailing symbols ("C++", "C#", "100%") intact.
        // Pure-symbol tokens ("—") fall back to their literal form.
        val token = rawToken.trim { char -> char.isEdgePunctuation() }.ifEmpty { rawToken }
        haystack.contains(token)
    }
}
