/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.main

import org.junit.Assert.assertEquals
import org.junit.Test

class StartDestinationTest {
    @Test
    fun guideWinsOverConfiguredDestination() {
        assertEquals(
            StartTarget.Guide,
            resolveStartTarget(true, StartDestination.HOME, lastBookId = 5)
        )
    }

    @Test
    fun resolvesHomeLibraryAndLastBookWithFallback() {
        assertEquals(StartTarget.Home, resolveStartTarget(false, StartDestination.HOME, null))
        assertEquals(StartTarget.Library, resolveStartTarget(false, StartDestination.LIBRARY, 5))
        assertEquals(
            StartTarget.Book(5),
            resolveStartTarget(false, StartDestination.LAST_BOOK, lastBookId = 5)
        )
        assertEquals(
            StartTarget.Library,
            resolveStartTarget(false, StartDestination.LAST_BOOK, lastBookId = null)
        )
    }
}
