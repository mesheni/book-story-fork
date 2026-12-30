/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.navigator

import kotlinx.coroutines.channels.Channel

/** App-level requests to open a book in the reader (widget, last-book start). */
object AppNavigation {
    val openBookChannel: Channel<Int> = Channel(Channel.BUFFERED)

    fun openBook(bookId: Int) {
        openBookChannel.trySend(bookId)
    }
}
