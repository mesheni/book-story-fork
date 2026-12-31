/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.statistics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import ua.acclorite.book_story.domain.model.statistics.ReadingActivity
import ua.acclorite.book_story.domain.model.statistics.ReadingSession
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import java.time.LocalDate

class GetStatisticsSummaryUseCaseTest {

    private class FakeStatisticsRepository(
        private val sessions: List<ReadingSession>
    ) : ReadingStatisticsRepository {
        override suspend fun save(session: ReadingSession) = Unit
        override suspend fun getAll(): List<ReadingSession> = sessions
        override suspend fun getBetween(fromDay: Long, toDay: Long): List<ReadingSession> =
            sessions.filter { it.dayEpoch in fromDay..toDay }
        override suspend fun clear() = Unit
    }

    private fun session(
        sessionId: String,
        dayEpoch: Long,
        bookId: Int,
        title: String,
        durationMillis: Long,
        activity: ReadingActivity,
        startProgress: Float,
        endProgress: Float
    ) = ReadingSession(
        sessionId = sessionId,
        dayEpoch = dayEpoch,
        bookId = bookId,
        bookTitle = title,
        startedAt = dayEpoch * 86_400_000L,
        durationMillis = durationMillis,
        format = "EPUB",
        startProgress = startProgress,
        endProgress = endProgress,
        activity = activity
    )

    @Test
    fun splitsReadingAndListeningWhileKeepingTotals() = runBlocking {
        val today = LocalDate.of(2026, 12, 31)
        val todayEpoch = today.toEpochDay()
        val sessions = listOf(
            session("r1", todayEpoch, 1, "Книга", 600_000L, ReadingActivity.READING, 0.1f, 0.2f),
            session("l1", todayEpoch, 1, "Книга", 300_000L, ReadingActivity.LISTENING, 0.2f, 0.3f),
            session("l2", todayEpoch - 1, 2, "Другая", 120_000L, ReadingActivity.LISTENING, 0.1f, 0.4f)
        )

        val summary = GetStatisticsSummaryUseCase(FakeStatisticsRepository(sessions))(today)

        assertEquals(900_000L, summary.todayMillis)
        assertEquals(600_000L, summary.todayReadingMillis)
        assertEquals(300_000L, summary.todayListeningMillis)
        assertEquals(1_020_000L, summary.weekMillis)
        assertEquals(600_000L, summary.weekReadingMillis)
        assertEquals(420_000L, summary.weekListeningMillis)

        val book = summary.books.first { it.bookId == 1 }
        assertEquals(900_000L, book.durationMillis)
        assertEquals(600_000L, book.readingDurationMillis)
        assertEquals(300_000L, book.listeningDurationMillis)
        assertEquals(2, book.sessionCount)

        val other = summary.books.first { it.bookId == 2 }
        assertEquals(120_000L, other.durationMillis)
        assertEquals(0L, other.readingDurationMillis)
        assertEquals(120_000L, other.listeningDurationMillis)
    }
}
