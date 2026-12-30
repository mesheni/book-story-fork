/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.main

enum class StartDestination {
    HOME,
    LIBRARY,
    LAST_BOOK
}

sealed interface StartTarget {
    data object Guide : StartTarget
    data object Home : StartTarget
    data object Library : StartTarget
    data class Book(val bookId: Int) : StartTarget
}

fun resolveStartTarget(
    showGuide: Boolean,
    destination: StartDestination,
    lastBookId: Int?
): StartTarget = when {
    showGuide -> StartTarget.Guide
    destination == StartDestination.HOME -> StartTarget.Home
    destination == StartDestination.LAST_BOOK && lastBookId != null -> StartTarget.Book(lastBookId)
    else -> StartTarget.Library
}
