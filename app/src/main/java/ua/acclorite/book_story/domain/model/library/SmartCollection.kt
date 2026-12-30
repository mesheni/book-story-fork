/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

const val LONG_UNOPENED_DAYS = 30L
private const val DAY_MILLIS = 24L * 60 * 60 * 1000
const val LESS_THAN_HOUR_MAX_MINUTES = 60

enum class LibrarySmartCollection {
    LONG_UNOPENED,
    WITH_NOTES,
    LESS_THAN_HOUR
}

fun filterBySmartCollection(
    books: List<Book>,
    collection: LibrarySmartCollection,
    nowMillis: Long,
    bookIdsWithNotes: Set<Int>
): List<Book> = when (collection) {
    LibrarySmartCollection.LONG_UNOPENED -> {
        val threshold = nowMillis - LONG_UNOPENED_DAYS * DAY_MILLIS
        books.filter { it.lastOpened == null || it.lastOpened < threshold }
    }
    LibrarySmartCollection.WITH_NOTES -> books.filter { it.id in bookIdsWithNotes }
    LibrarySmartCollection.LESS_THAN_HOUR -> books.filter { book ->
        val minutes = book.estimatedMinutesLeft
        minutes != null && minutes in 1..LESS_THAN_HOUR_MAX_MINUTES
    }
}

/** Time-based collection is shown only when at least one estimate exists. */
fun isSmartCollectionAvailable(
    collection: LibrarySmartCollection,
    books: List<Book>
): Boolean = collection != LibrarySmartCollection.LESS_THAN_HOUR ||
        books.any { it.estimatedMinutesLeft != null }
