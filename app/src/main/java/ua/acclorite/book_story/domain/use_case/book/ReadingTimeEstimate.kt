package ua.acclorite.book_story.domain.use_case.book

import ua.acclorite.book_story.domain.model.reader.ReaderText
import kotlin.math.ceil

data class ReadingTimeEstimate(val minutes: Int, val isChapter: Boolean)

private val WORD_PATTERN = Regex("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*")

fun estimateReadingTime(text: List<ReaderText>, index: Int, wordsPerMinute: Int): ReadingTimeEstimate? {
    if (text.isEmpty() || index !in text.indices || wordsPerMinute <= 0) return null
    val hasChapter = (index downTo 0).any { text[it] is ReaderText.Chapter }
    val end = if (hasChapter) (index + 1 until text.size).firstOrNull { text[it] is ReaderText.Chapter } ?: text.size else text.size
    val words = (index until end).sumOf { i ->
        val item = text[i]
        if (item is ReaderText.Text) WORD_PATTERN.findAll(item.line.text).count() else 0
    }
    if (words == 0) return null
    return ReadingTimeEstimate(ceil(words.toDouble() / wordsPerMinute).toInt(), hasChapter)
}

/** Estimated minutes to read the whole remaining book from [index]. */
fun estimateRemainingMinutes(
    text: List<ReaderText>,
    index: Int,
    wordsPerMinute: Int
): Int? = estimateRemainingMinutes(countWordsInText(text), index, wordsPerMinute)

/** Per-item word counts so callers can recompute the remaining estimate cheaply. */
fun countWordsInText(text: List<ReaderText>): IntArray =
    IntArray(text.size) { i ->
        val item = text[i]
        if (item is ReaderText.Text) WORD_PATTERN.findAll(item.line.text).count() else 0
    }

fun estimateRemainingMinutes(
    wordCounts: IntArray,
    index: Int,
    wordsPerMinute: Int
): Int? {
    if (wordCounts.isEmpty() || wordsPerMinute <= 0) return null
    val start = index.coerceIn(0, wordCounts.lastIndex)
    var words = 0
    for (i in start..wordCounts.lastIndex) words += wordCounts[i]
    if (words == 0) return null
    return ceil(words.toDouble() / wordsPerMinute).toInt()
}
