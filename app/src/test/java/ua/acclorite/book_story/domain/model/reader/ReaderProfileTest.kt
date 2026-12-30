/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderProfileTest {
    @Test
    fun profilesProvideStableTypographyPresets() {
        assertEquals(
            ReaderProfileValues(
                fontSize = 16,
                lineHeight = 4,
                paragraphHeight = 8,
                sidePadding = 6,
                verticalPadding = 0,
                highlightedReading = false
            ),
            ReaderProfile.STANDARD.values()
        )
        assertEquals(
            ReaderProfileValues(14, 3, 5, 4, 0, false),
            ReaderProfile.COMPACT.values()
        )
        assertEquals(
            ReaderProfileValues(20, 7, 10, 8, 2, false),
            ReaderProfile.LARGE.values()
        )
        assertEquals(
            ReaderProfileValues(18, 6, 12, 12, 3, true),
            ReaderProfile.FOCUS.values()
        )
        assertTrue(ReaderProfile.COMPACT.values().fontSize < ReaderProfile.STANDARD.values().fontSize)
        assertTrue(ReaderProfile.LARGE.values().fontSize > ReaderProfile.STANDARD.values().fontSize)
        assertFalse(ReaderProfile.STANDARD.values().highlightedReading)
    }
}
