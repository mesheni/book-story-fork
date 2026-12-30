/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import java.util.Locale

enum class LibraryGrouping {
    NONE,
    AUTHOR,
    SERIES
}

data class LibrarySection(
    /** Display title; null for the fallback section (unknown author / no series). */
    val title: String?,
    val books: List<Book>
)

/**
 * Groups already-sorted library books into display sections.
 * Unknown author/series books remain accessible in a final title-less section.
 */
fun librarySections(
    sortedBooks: List<Book>,
    grouping: LibraryGrouping
): List<LibrarySection> {
    if (sortedBooks.isEmpty()) return emptyList()
    return when (grouping) {
        LibraryGrouping.NONE -> listOf(LibrarySection(null, sortedBooks))
        LibraryGrouping.AUTHOR -> groupSections(
            books = sortedBooks,
            selector = { book ->
                book.author.getAsString()?.trim()?.takeIf { it.isNotBlank() }
            },
            sortInSection = { _, books -> books }
        )
        LibraryGrouping.SERIES -> groupSections(
            books = sortedBooks,
            selector = { book -> book.normalizedSeries() },
            sortInSection = { title, books ->
                if (title != null) books.sortedWith(seriesVolumeComparator) else books
            }
        )
    }
}

private fun groupSections(
    books: List<Book>,
    selector: (Book) -> String?,
    sortInSection: (title: String?, books: List<Book>) -> List<Book>
): List<LibrarySection> {
    val groups = linkedMapOf<String, Pair<String, MutableList<Book>>>()
    val unknown = mutableListOf<Book>()
    books.forEach { book ->
        val raw = selector(book)
        if (raw == null) {
            unknown += book
        } else {
            val key = raw.lowercase(Locale.ROOT)
            val group = groups.getOrPut(key) { raw to mutableListOf() }
            group.second += book
        }
    }
    val named = groups.entries
        .sortedBy { it.key }
        .map { (_, value) -> LibrarySection(value.first, sortInSection(value.first, value.second)) }
    return if (unknown.isEmpty()) {
        named
    } else {
        named + LibrarySection(null, sortInSection(null, unknown))
    }
}
