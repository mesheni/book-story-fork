/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartCollectionTest {
    private val now = 1_700_000_000_000L
    private val dayMillis = 24L * 60 * 60 * 1000

    private fun book(
        id: Int,
        lastOpened: Long? = null,
        estimatedMinutesLeft: Int? = null
    ) = Book.default.copy(
        id = id,
        lastOpened = lastOpened,
        estimatedMinutesLeft = estimatedMinutesLeft
    )

    @Test
    fun longUnopenedIncludesNeverOpenedAndOlderThanThirtyDays() {
        val books = listOf(
            book(1, lastOpened = null),
            book(2, lastOpened = now - 31 * dayMillis),
            book(3, lastOpened = now - 29 * dayMillis),
            book(4, lastOpened = now - 30 * dayMillis - 1)
        )
        assertEquals(
            listOf(1, 2, 4),
            filterBySmartCollection(
                books,
                LibrarySmartCollection.LONG_UNOPENED,
                nowMillis = now,
                bookIdsWithNotes = emptySet()
            ).map { it.id }
        )
    }

    @Test
    fun withNotesUsesNoteBookIdSet() {
        val books = listOf(book(1), book(2), book(3))
        assertEquals(
            listOf(1, 3),
            filterBySmartCollection(
                books,
                LibrarySmartCollection.WITH_NOTES,
                nowMillis = now,
                bookIdsWithNotes = setOf(1, 3, 99)
            ).map { it.id }
        )
    }

    @Test
    fun lessThanHourNeedsEstimateAndExcludesCompletedOrLongBooks() {
        val books = listOf(
            book(1, estimatedMinutesLeft = null),
            book(2, estimatedMinutesLeft = 0),
            book(3, estimatedMinutesLeft = 15),
            book(4, estimatedMinutesLeft = 60),
            book(5, estimatedMinutesLeft = 61)
        )
        assertEquals(
            listOf(3, 4),
            filterBySmartCollection(
                books,
                LibrarySmartCollection.LESS_THAN_HOUR,
                nowMillis = now,
                bookIdsWithNotes = emptySet()
            ).map { it.id }
        )
    }

    @Test
    fun lessThanHourCollectionIsAvailableOnlyWhenSomeEstimateExists() {
        assertFalse(
            isSmartCollectionAvailable(
                LibrarySmartCollection.LESS_THAN_HOUR,
                listOf(book(1), book(2, estimatedMinutesLeft = null))
            )
        )
        assertTrue(
            isSmartCollectionAvailable(
                LibrarySmartCollection.LESS_THAN_HOUR,
                listOf(book(1), book(2, estimatedMinutesLeft = 0))
            )
        )
        assertTrue(isSmartCollectionAvailable(LibrarySmartCollection.LONG_UNOPENED, listOf(book(1))))
        assertTrue(isSmartCollectionAvailable(LibrarySmartCollection.WITH_NOTES, emptyList()))
    }
}
