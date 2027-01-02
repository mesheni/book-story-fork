/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.search

enum class SearchLocationType(val storageName: String) {
    TEXT("TEXT"),
    PDF_PAGE("PDF_PAGE");

    companion object {
        fun fromStorageName(value: String): SearchLocationType? =
            entries.firstOrNull { it.storageName == value }
    }
}

const val SEARCH_META_LOCATION = "META"

/** A single indexed chunk loaded from the library search index. */
data class BookSearchIndexEntry(
    val bookId: Int,
    val locationType: SearchLocationType,
    val locationValue: Int,
    val text: String,
    val normalizedText: String,
    val chapterTitle: String? = null,
    val signature: String = ""
)

/** Background indexing progress shown by the library search screen. */
data class LibraryIndexState(
    val indexing: Boolean = false,
    val indexed: Int = 0,
    val total: Int = 0,
    val failed: Int = 0
)

/** A user-visible library-wide full-text search hit. */
data class LibrarySearchResult(
    val bookId: Int,
    val bookTitle: String,
    val author: String,
    val locationType: SearchLocationType,
    val locationValue: Int,
    val chapterTitle: String? = null,
    val excerpt: String
)
