/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.domain.model.reader.PdfPageText
import ua.acclorite.book_story.domain.model.reader.ReaderText

class SpeechTextTest {

    private fun split(text: String, maxLength: Int = 300): List<String> =
        splitIntoSentences(text, maxLength).map { text.substring(it.start, it.end) }

    @Test
    fun splitsSentencesOnTerminatorsAndTrimsWhitespace() {
        assertEquals(
            listOf("Привет мир.", "Как дела?", "Отлично!"),
            split("  Привет мир. Как дела? Отлично!  ")
        )
        assertEquals(
            listOf("Он сказал: «Да!»", "И ушёл."),
            split("Он сказал: «Да!» И ушёл.")
        )
        assertEquals(
            listOf("Ну…", "ладно."),
            split("Ну… ладно.")
        )
        assertEquals(
            listOf("Строка один", "Строка два"),
            split("Строка один\nСтрока два")
        )
    }

    @Test
    fun doesNotSplitDecimalsOrEmptyText() {
        assertEquals(
            listOf("Число 3.14 не делится.", "Готово."),
            split("Число 3.14 не делится. Готово.")
        )
        assertEquals(emptyList<String>(), split("   \n\t  "))
    }

    @Test
    fun splitsLongSentencesAtWhitespaceAndHardCutsLongWords() {
        assertEquals(
            listOf("aaa bbb", "ccc ddd"),
            split("aaa bbb ccc ddd", maxLength = 8)
        )
        assertEquals(
            listOf("abcd", "efgh", "ij"),
            split("abcdefghij", maxLength = 4)
        )
        assertTrue(split("Слово ".repeat(100), maxLength = 20).all { it.length <= 20 })
    }

    @Test
    fun buildsTextSegmentsWithIndicesChaptersAndOffsets() {
        val first = AnnotatedString("Первое. Второе.")
        val third = AnnotatedString("Третье!")
        val fourth = AnnotatedString("Четвёртое.")
        val text = listOf(
            ReaderText.Chapter(title = "Глава 1", nested = false),
            ReaderText.Text(first),
            ReaderText.Separator,
            ReaderText.Text(third),
            ReaderText.Chapter(title = "Глава 2", nested = false),
            ReaderText.Text(fourth),
            ReaderText.Text(AnnotatedString("   "))
        )

        val segments = buildTextSpeechSegments(text)

        assertEquals(4, segments.size)
        assertEquals(
            SpeechSegment("Первое.", 1, 0, 7, 0, "Глава 1"),
            segments[0]
        )
        assertEquals(
            SpeechSegment("Второе.", 1, 8, 15, 0, "Глава 1"),
            segments[1]
        )
        assertEquals(
            SpeechSegment("Третье!", 3, 0, 7, 0, "Глава 1"),
            segments[2]
        )
        assertEquals(
            SpeechSegment("Четвёртое.", 5, 0, 10, 4, "Глава 2"),
            segments[3]
        )
        assertEquals(
            listOf("Первое.", "Второе.", "Третье!", "Четвёртое."),
            segments.map { it.text }
        )
    }

    @Test
    fun buildsTextSegmentsWithoutChaptersAndSkipsEmptyText() {
        val segments = buildTextSpeechSegments(
            listOf(
                ReaderText.Text(AnnotatedString("Без главы.")),
                ReaderText.Text(AnnotatedString(""))
            )
        )
        assertEquals(1, segments.size)
        assertNull(segments.single().chapterIndex)
        assertNull(segments.single().chapterTitle)
        assertNull(segments.single().pageIndex)
    }

    @Test
    fun buildsPdfSegmentsPerPageAndSkipsBlankPages() {
        val segments = buildPdfSpeechSegments(
            listOf(
                PdfPageText(0, "Первое. Второе."),
                PdfPageText(1, "   "),
                PdfPageText(2, "Третье!\nЧетвёртое.")
            )
        )

        assertEquals(4, segments.size)
        assertEquals(SpeechSegment("Первое.", 0, 0, 0, null, null, 0), segments[0])
        assertEquals(SpeechSegment("Второе.", 0, 0, 0, null, null, 0), segments[1])
        assertEquals(SpeechSegment("Третье!", 2, 0, 0, null, null, 2), segments[2])
        assertEquals(SpeechSegment("Четвёртое.", 2, 0, 0, null, null, 2), segments[3])
    }

    @Test
    fun selectsStartSegmentAtOrAfterTarget() {
        val segments = listOf(
            SpeechSegment("a", 1, 0, 1, null, null),
            SpeechSegment("b", 1, 2, 3, null, null),
            SpeechSegment("c", 3, 0, 1, null, null),
            SpeechSegment("d", 5, 0, 1, null, null)
        )
        assertEquals(0, speechStartIndex(segments, 0))
        assertEquals(0, speechStartIndex(segments, 1))
        assertEquals(2, speechStartIndex(segments, 2))
        assertEquals(2, speechStartIndex(segments, 3))
        assertEquals(3, speechStartIndex(segments, 4))
        assertEquals(3, speechStartIndex(segments, 99))
        assertNull(speechStartIndex(emptyList(), 0))
    }

    @Test
    fun navigatesBetweenChapterStarts() {
        val segments = listOf(
            SpeechSegment("Вступление.", 0, 0, 11, null, null),
            SpeechSegment("Первая.", 2, 0, 8, 1, "Глава 1"),
            SpeechSegment("Ещё.", 3, 0, 5, 1, "Глава 1"),
            SpeechSegment("Вторая.", 5, 0, 7, 4, "Глава 2"),
            SpeechSegment("Конец.", 6, 0, 6, 4, "Глава 2")
        )
        assertEquals(1, nextChapterSegmentIndex(segments, 0, forward = true))
        assertEquals(3, nextChapterSegmentIndex(segments, 1, forward = true))
        assertEquals(3, nextChapterSegmentIndex(segments, 2, forward = true))
        assertNull(nextChapterSegmentIndex(segments, 3, forward = true))
        assertNull(nextChapterSegmentIndex(segments, 4, forward = true))
        assertNull(nextChapterSegmentIndex(segments, 0, forward = false))
        assertEquals(1, nextChapterSegmentIndex(segments, 3, forward = false))
        assertEquals(1, nextChapterSegmentIndex(segments, 4, forward = false))
        assertNull(nextChapterSegmentIndex(segments, 1, forward = false))
        assertNull(nextChapterSegmentIndex(segments, 99, forward = true))

        val noChapters = listOf(
            SpeechSegment("a", 0, 0, 1, null, null),
            SpeechSegment("b", 1, 0, 1, null, null)
        )
        assertNull(nextChapterSegmentIndex(noChapters, 0, forward = true))
        assertNull(nextChapterSegmentIndex(noChapters, 0, forward = false))
        assertNull(nextChapterSegmentIndex(emptyList(), 0, forward = true))
    }

    @Test
    fun calculatesClampedSpeechProgress() {
        assertEquals(0f, speechProgress(0, 10), 0.0001f)
        assertEquals(1f, speechProgress(9, 10), 0.0001f)
        assertEquals(0.625f, speechProgress(5, 9), 0.0001f)
        assertEquals(0f, speechProgress(0, 1), 0.0001f)
        assertEquals(1f, speechProgress(5, 5), 0.0001f)
        assertEquals(0f, speechProgress(-1, 10), 0.0001f)
        assertEquals(1f, speechProgress(20, 10), 0.0001f)
    }

    @Test
    fun formatsSleepTimerRemainingTime() {
        assertEquals("0:00", formatSleepTimerRemaining(0))
        assertEquals("0:01", formatSleepTimerRemaining(900))
        assertEquals("1:00", formatSleepTimerRemaining(60_000))
        assertEquals("1:01", formatSleepTimerRemaining(60_100))
        assertEquals("1:30", formatSleepTimerRemaining(90_000))
        assertEquals("60:00", formatSleepTimerRemaining(3_600_000))
    }
}
