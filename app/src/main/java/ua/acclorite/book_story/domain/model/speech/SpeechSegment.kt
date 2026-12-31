/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

/**
 * One sentence (or a chunk of a long sentence) to speak.
 *
 * For text books [itemIndex] is the index in the reader's `List<ReaderText>`
 * and [start]/[end] are character offsets inside that `ReaderText.Text` line
 * for highlighting. For native PDF pages [pageIndex] is set and [itemIndex]
 * equals the page index; there is no character-level highlight.
 */
data class SpeechSegment(
    val text: String,
    val itemIndex: Int,
    val start: Int,
    val end: Int,
    val chapterIndex: Int?,
    val chapterTitle: String?,
    val pageIndex: Int? = null
)

data class TextRange(
    val start: Int,
    val end: Int
)
