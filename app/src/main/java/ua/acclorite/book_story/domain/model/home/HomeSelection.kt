/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.home

import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.displayProgress
import ua.acclorite.book_story.domain.model.note.Note

enum class HomeBlock(val id: String) {
    CONTINUE_READING("continue"),
    RECENT_BOOKS("recent"),
    DAILY_GOAL("goal"),
    QUOTE("quote")
}

val DEFAULT_HOME_BLOCK_ORDER: List<HomeBlock> = HomeBlock.entries.toList()

/** Preserves user order, drops duplicates/unknown ids, appends newly added blocks. */
fun normalizeHomeBlockOrder(raw: List<String>): List<HomeBlock> {
    val byId = HomeBlock.entries.associateBy { it.id }
    val result = raw.mapNotNull { byId[it] }.distinct().toMutableList()
    DEFAULT_HOME_BLOCK_ORDER.forEach { block ->
        if (block !in result) result += block
    }
    return result
}

fun visibleHomeBlocks(order: List<HomeBlock>, hiddenIds: Set<String>): List<HomeBlock> =
    order.filterNot { it.id in hiddenIds }

/** Most recently opened book, falling back to the most-started book. */
fun continueReadingBook(books: List<Book>): Book? {
    val byHistory = books
        .filter { it.lastOpened != null }
        .maxWithOrNull(compareBy<Book> { it.lastOpened }.thenBy { it.id })
    if (byHistory != null) return byHistory
    return books
        .filter { it.displayProgress() > 0f }
        .maxWithOrNull(compareBy<Book> { it.displayProgress() }.thenBy { it.id })
}

/** Deterministic daily highlight from the user's own selected texts. */
fun pickDailyQuote(notes: List<Note>, dayEpoch: Long): Note? {
    val candidates = notes
        .filter { it.selectedText.isNotBlank() }
        .sortedBy { it.id }
    if (candidates.isEmpty()) return null
    val index = Math.floorMod(dayEpoch, candidates.size.toLong()).toInt()
    return candidates[index]
}
