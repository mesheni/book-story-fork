/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ua.acclorite.book_story.core.ui.UIText

class LibraryGroupingTest {
    private fun book(
        id: Int,
        title: String,
        author: String = "",
        series: String? = null,
        seriesIndex: Float? = null,
        manualSeriesOrder: Int? = null
    ) = Book.default.copy(
        id = id,
        title = title,
        author = UIText.StringValue(author),
        series = series,
        seriesIndex = seriesIndex,
        manualSeriesOrder = manualSeriesOrder
    )

    @Test
    fun noneGroupingKeepsSortedOrderInSingleSection() {
        val books = listOf(book(1, "B"), book(2, "A"))
        val sections = librarySections(books, LibraryGrouping.NONE)
        assertEquals(listOf<LibrarySection>(LibrarySection(null, books)), sections)
    }

    @Test
    fun authorGroupingPutsUnknownAuthorsLastAndKeepsGroupOrder() {
        val z = book(1, "Z", author = "Толстой")
        val a1 = book(2, "A1", author = "Достоевский")
        val blank = book(3, "Blank", author = "  ")
        val a2 = book(4, "A2", author = "достоевский")

        val sections = librarySections(listOf(z, a1, blank, a2), LibraryGrouping.AUTHOR)

        assertEquals(listOf("Достоевский", "Толстой", null), sections.map { it.title })
        assertEquals(listOf(2, 4), sections[0].books.map { it.id })
        assertEquals(listOf(1), sections[1].books.map { it.id })
        assertEquals(listOf(3), sections[2].books.map { it.id })
    }

    @Test
    fun seriesGroupingUsesManualOrderThenParsedIndexThenTitle() {
        val first = book(1, "Volume One", series = "Saga", seriesIndex = 1f)
        val second = book(2, "Volume Two", series = "Saga", seriesIndex = 2f)
        val manualFirst = book(3, "Special", series = "Saga", seriesIndex = 99f, manualSeriesOrder = 0)
        val noIndex = book(4, "Extra", series = "Saga")
        val other = book(5, "Other", series = "Another", seriesIndex = 1f)
        val noSeries = book(6, "Standalone")
        val noSeries2 = book(7, "Standalone 2", series = " ")

        val sections = librarySections(
            listOf(second, noSeries2, noIndex, other, manualFirst, noSeries, first),
            LibraryGrouping.SERIES
        )

        assertEquals(listOf("Another", "Saga", null), sections.map { it.title })
        assertEquals(listOf(5), sections[0].books.map { it.id })
        assertEquals(listOf(3, 1, 2, 4), sections[1].books.map { it.id })
        assertEquals(listOf(7, 6), sections[2].books.map { it.id })
    }

    @Test
    fun nextSeriesVolumeFollowsEffectiveOrderAndIgnoresOtherSeries() {
        val current = book(1, "Two", series = "Saga", seriesIndex = 2f)
        val previous = book(2, "One", series = "Saga", seriesIndex = 1f)
        val next = book(3, "Three", series = "Saga", seriesIndex = 3f)
        val otherSeries = book(4, "Other", series = "Other", seriesIndex = 1f)
        val standalone = book(5, "Standalone")

        assertEquals(next, nextSeriesVolume(current, listOf(previous, current, next, otherSeries, standalone)))
        assertNull(nextSeriesVolume(next, listOf(previous, current, next)))
        assertNull(nextSeriesVolume(standalone, listOf(previous, current, next, standalone)))

        val reorderedLast = book(6, "Two", series = "Saga", manualSeriesOrder = 4)
        assertNull(nextSeriesVolume(reorderedLast, listOf(previous, current, next, reorderedLast)))
        val reorderedFirst = book(7, "Two", series = "Saga", manualSeriesOrder = 0)
        assertEquals(
            previous,
            nextSeriesVolume(reorderedFirst, listOf(previous, current, next, reorderedFirst))
        )
    }
}
