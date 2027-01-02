/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.search

import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.search.BookSearchIndexEntry
import ua.acclorite.book_story.domain.model.search.LibrarySearchResult
import ua.acclorite.book_story.domain.model.search.normalizeSearchText
import javax.inject.Inject

class SearchLibraryIndexUseCase @Inject constructor() {

    operator fun invoke(
        entries: List<BookSearchIndexEntry>,
        books: Map<Int, Book>,
        query: String,
        limit: Int = 100,
        authorOf: (Book) -> String = { it.author.getAsString().orEmpty().trim() }
    ): List<LibrarySearchResult> = searchLibraryEntries(entries, books, query, limit, authorOf)
}

private fun Char.isMeaningfulTokenEdge(): Boolean =
    isLetterOrDigit() || this in "_+#%&@*"

internal fun searchQueryTerms(query: String): List<String> =
    normalizeSearchText(query).split(' ').map { raw ->
        raw.trim { !it.isMeaningfulTokenEdge() }.ifEmpty { raw }
    }.filter { it.isNotBlank() }

/**
 * Matches every query term against the pre-normalized index chunks and builds
 * user-facing excerpts from the original text. Pure and JVM-testable.
 */
fun searchLibraryEntries(
    entries: List<BookSearchIndexEntry>,
    books: Map<Int, Book>,
    query: String,
    limit: Int = 100,
    authorOf: (Book) -> String = { it.author.getAsString().orEmpty().trim() }
): List<LibrarySearchResult> {
    val terms = searchQueryTerms(query)
    if (terms.isEmpty() || limit <= 0) return emptyList()
    val results = ArrayList<LibrarySearchResult>(minOf(limit, entries.size))
    entries.forEach { entry ->
        if (results.size >= limit) return results
        val book = books[entry.bookId] ?: return@forEach
        // The index lookup guarantees the primary term; verify every other term too.
        if (terms.any { it !in entry.normalizedText }) return@forEach
        results += LibrarySearchResult(
            bookId = entry.bookId,
            bookTitle = book.title,
            author = authorOf(book),
            locationType = entry.locationType,
            locationValue = entry.locationValue,
            chapterTitle = entry.chapterTitle,
            excerpt = buildSearchExcerpt(entry.text, terms)
        )
    }
    return results
}

private fun foldForMatching(value: String): String {
    val chars = CharArray(value.length)
    for (index in value.indices) {
        val char = value[index]
        chars[index] = when (char) {
            'ё', 'Ё' -> 'е'
            else -> Character.toLowerCase(char)
        }
    }
    return String(chars)
}

/**
 * Returns a snippet around the first occurrence of any query term, preserving
 * the original text casing and replacing whitespace with single spaces.
 */
fun buildSearchExcerpt(text: String, terms: List<String>, padding: Int = 48): String {
    val clean = text.trim()
    if (clean.isEmpty()) return ""
    val foldedText = foldForMatching(clean)
    var matchIndex = -1
    var matchLength = 0
    terms.forEach { rawTerm ->
        val term = foldForMatching(rawTerm.trim())
        if (term.isEmpty()) return@forEach
        val index = foldedText.indexOf(term)
        if (index >= 0 && (matchIndex < 0 || index < matchIndex)) {
            matchIndex = index
            matchLength = term.length
        }
    }
    val start = if (matchIndex < 0) 0 else (matchIndex - padding).coerceAtLeast(0)
    val end = if (matchIndex < 0) {
        (start + padding * 2).coerceAtMost(clean.length)
    } else {
        (matchIndex + matchLength + padding).coerceAtMost(clean.length)
    }
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < clean.length) "…" else ""
    val snippet = clean.substring(start, end).replace(Regex("\\s+"), " ").trim()
    return prefix + snippet + suffix
}
