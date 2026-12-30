/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.reader

enum class ReaderProfile {
    STANDARD,
    COMPACT,
    LARGE,
    FOCUS
}

data class ReaderProfileValues(
    val fontSize: Int,
    val lineHeight: Int,
    val paragraphHeight: Int,
    val sidePadding: Int,
    val verticalPadding: Int,
    val highlightedReading: Boolean
)

fun ReaderProfile.values(): ReaderProfileValues = when (this) {
    ReaderProfile.STANDARD -> ReaderProfileValues(
        fontSize = 16,
        lineHeight = 4,
        paragraphHeight = 8,
        sidePadding = 6,
        verticalPadding = 0,
        highlightedReading = false
    )
    ReaderProfile.COMPACT -> ReaderProfileValues(
        fontSize = 14,
        lineHeight = 3,
        paragraphHeight = 5,
        sidePadding = 4,
        verticalPadding = 0,
        highlightedReading = false
    )
    ReaderProfile.LARGE -> ReaderProfileValues(
        fontSize = 20,
        lineHeight = 7,
        paragraphHeight = 10,
        sidePadding = 8,
        verticalPadding = 2,
        highlightedReading = false
    )
    ReaderProfile.FOCUS -> ReaderProfileValues(
        fontSize = 18,
        lineHeight = 6,
        paragraphHeight = 12,
        sidePadding = 12,
        verticalPadding = 3,
        highlightedReading = true
    )
}
