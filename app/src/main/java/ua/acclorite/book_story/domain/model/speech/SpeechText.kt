/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

import ua.acclorite.book_story.domain.model.reader.PdfPageText
import ua.acclorite.book_story.domain.model.reader.ReaderText

const val DEFAULT_SPEECH_MAX_LENGTH = 300

private const val SENTENCE_TERMINATORS = ".!?…。！？"
private const val CLOSING_CHARACTERS = "\"'»”’)]}」"

/**
 * Splits [text] into sentence ranges (exact offsets into the original string,
 * trimmed of surrounding whitespace). Sentences longer than [maxLength] are
 * further split at whitespace, or hard-cut when a single token is too long.
 */
fun splitIntoSentences(text: String, maxLength: Int = DEFAULT_SPEECH_MAX_LENGTH): List<TextRange> {
    require(maxLength > 0) { "maxLength must be positive" }
    val result = mutableListOf<TextRange>()
    val length = text.length
    var index = 0

    while (index < length) {
        while (index < length && text[index].isWhitespace()) index++
        if (index >= length) break

        val start = index
        var boundary = -1
        var position = index
        while (position < length) {
            val char = text[position]
            if (char == '\n' || char == '\r') {
                boundary = position
                break
            }
            if (isTerminator(char) && !isDecimalPoint(text, position)) {
                var end = position + 1
                while (end < length && (isTerminator(text[end]) || isClosingCharacter(text[end]))) end++
                if (end >= length || text[end].isWhitespace()) {
                    boundary = end
                    position = end
                    break
                }
            }
            position++
        }
        if (boundary < 0) boundary = length

        var end = boundary
        while (end > start && text[end - 1].isWhitespace()) end--
        if (end > start) {
            appendChunks(text, start, end, maxLength, result)
        }
        index = if (boundary > index) boundary else index + 1
    }
    return result
}

private fun isTerminator(char: Char): Boolean = char in SENTENCE_TERMINATORS

private fun isClosingCharacter(char: Char): Boolean = char in CLOSING_CHARACTERS

private fun isDecimalPoint(text: String, position: Int): Boolean =
    text[position] == '.' &&
            position > 0 &&
            position + 1 < text.length &&
            text[position - 1].isDigit() &&
            text[position + 1].isDigit()

private fun appendChunks(
    text: String,
    start: Int,
    end: Int,
    maxLength: Int,
    result: MutableList<TextRange>
) {
    var chunkStart = start
    while (chunkStart < end) {
        while (chunkStart < end && text[chunkStart].isWhitespace()) chunkStart++
        if (chunkStart >= end) break

        if (end - chunkStart <= maxLength) {
            var trimmedEnd = end
            while (trimmedEnd > chunkStart && text[trimmedEnd - 1].isWhitespace()) trimmedEnd--
            if (trimmedEnd > chunkStart) result += TextRange(chunkStart, trimmedEnd)
            break
        }

        val limit = chunkStart + maxLength
        var split = limit
        for (position in limit downTo chunkStart + 1) {
            if (text[position].isWhitespace()) {
                split = position
                break
            }
        }
        var trimmedEnd = split
        while (trimmedEnd > chunkStart && text[trimmedEnd - 1].isWhitespace()) trimmedEnd--
        if (trimmedEnd > chunkStart) result += TextRange(chunkStart, trimmedEnd)
        chunkStart = split
    }
}

/**
 * Builds the speech queue for the text reader. Chapters are used for titles
 * and navigation; images and separators are skipped.
 */
fun buildTextSpeechSegments(
    text: List<ReaderText>,
    maxLength: Int = DEFAULT_SPEECH_MAX_LENGTH
): List<SpeechSegment> {
    val segments = mutableListOf<SpeechSegment>()
    var chapterIndex: Int? = null
    var chapterTitle: String? = null

    text.forEachIndexed { index, entry ->
        when (entry) {
            is ReaderText.Chapter -> {
                chapterIndex = index
                chapterTitle = entry.title
            }

            is ReaderText.Text -> {
                val line = entry.line.text
                splitIntoSentences(line, maxLength).forEach { range ->
                    val spoken = line.substring(range.start, range.end).trim()
                    if (spoken.isNotEmpty()) {
                        segments += SpeechSegment(
                            text = spoken,
                            itemIndex = index,
                            start = range.start,
                            end = range.end,
                            chapterIndex = chapterIndex,
                            chapterTitle = chapterTitle
                        )
                    }
                }
            }

            ReaderText.Separator, is ReaderText.Image -> Unit
        }
    }
    return segments
}

/**
 * Builds the speech queue for a native PDF from per-page text. Line breaks
 * are collapsed so line wraps do not split sentences.
 */
fun buildPdfSpeechSegments(
    pages: List<PdfPageText>,
    maxLength: Int = DEFAULT_SPEECH_MAX_LENGTH
): List<SpeechSegment> {
    val segments = mutableListOf<SpeechSegment>()
    pages.forEach { page ->
        val normalized = page.text.replace(WHITESPACE, " ").trim()
        splitIntoSentences(normalized, maxLength).forEach { range ->
            val spoken = normalized.substring(range.start, range.end).trim()
            if (spoken.isNotEmpty()) {
                segments += SpeechSegment(
                    text = spoken,
                    itemIndex = page.pageIndex,
                    start = 0,
                    end = 0,
                    chapterIndex = null,
                    chapterTitle = null,
                    pageIndex = page.pageIndex
                )
            }
        }
    }
    return segments
}

private val WHITESPACE = Regex("\\s+")

/** First segment at or after [itemIndex], falling back to the last segment. */
fun speechStartIndex(segments: List<SpeechSegment>, itemIndex: Int): Int? {
    if (segments.isEmpty()) return null
    val index = segments.indexOfFirst { it.itemIndex >= itemIndex }
    return if (index >= 0) index else segments.lastIndex
}

/** Start index of the next/previous chapter relative to [currentIndex]. */
fun nextChapterSegmentIndex(
    segments: List<SpeechSegment>,
    currentIndex: Int,
    forward: Boolean
): Int? {
    val current = segments.getOrNull(currentIndex) ?: return null
    val chapterStarts = mutableListOf<Pair<Int, Int>>()
    segments.forEachIndexed { index, segment ->
        val chapter = segment.chapterIndex ?: return@forEachIndexed
        if (chapterStarts.none { it.first == chapter }) chapterStarts += chapter to index
    }
    if (chapterStarts.isEmpty()) return null

    val currentChapter = current.chapterIndex
    return if (forward) {
        if (currentChapter == null) chapterStarts.first().second
        else chapterStarts.firstOrNull { it.first > currentChapter }?.second
    } else {
        if (currentChapter == null) null
        else chapterStarts.lastOrNull { it.first < currentChapter }?.second
    }
}

fun speechProgress(itemIndex: Int, itemCount: Int): Float {
    if (itemCount <= 1) return 0f
    return (itemIndex.toFloat() / (itemCount - 1).toFloat()).coerceIn(0f, 1f)
}
