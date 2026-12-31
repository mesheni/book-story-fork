/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.reader

/** Character range of the sentence currently being spoken inside one text item. */
data class SpeechHighlight(
    val itemIndex: Int,
    val start: Int,
    val end: Int
)

/** Vertical bounds of the highlighted range, relative to its paragraph composable. */
internal data class SpeechBounds(
    val itemIndex: Int,
    val start: Int,
    val end: Int,
    val top: Float,
    val bottom: Float
)
