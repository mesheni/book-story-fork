/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookSeriesTest {
    @Test
    fun parsesSeriesNumbersWithDotOrCommaAndRejectsInvalidValues() {
        assertEquals(1f, parseSeriesNumber("1"))
        assertEquals(2.5f, parseSeriesNumber(" 2,5 "))
        assertEquals(10f, parseSeriesNumber("10.0"))
        assertNull(parseSeriesNumber(null))
        assertNull(parseSeriesNumber(""))
        assertNull(parseSeriesNumber("   "))
        assertNull(parseSeriesNumber("abc"))
        assertNull(parseSeriesNumber("-1"))
        assertNull(parseSeriesNumber("NaN"))
        assertNull(parseSeriesNumber("Infinity"))
    }
}
