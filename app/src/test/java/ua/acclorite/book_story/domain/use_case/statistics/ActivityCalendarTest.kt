/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.statistics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.domain.model.statistics.calculateDailyGoalProgress
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import ua.acclorite.book_story.domain.model.statistics.ReadingSession
import java.time.LocalDate
import java.time.YearMonth

class ActivityCalendarTest {
    private class FakeRepository(private val sessions: List<ReadingSession>) : ReadingStatisticsRepository {
        override suspend fun save(session: ReadingSession) = Unit
        override suspend fun getAll(): List<ReadingSession> = sessions
        override suspend fun getBetween(fromDay: Long, toDay: Long): List<ReadingSession> =
            sessions.filter { it.dayEpoch in fromDay..toDay }
        override suspend fun clear() = Unit
    }

    private fun session(
        day: LocalDate,
        minutes: Int,
        sessionId: String,
        bookId: Int? = 1,
        title: String = "Преступление и наказание"
    ) = ReadingSession(
        sessionId = sessionId,
        dayEpoch = day.toEpochDay(),
        bookId = bookId,
        bookTitle = title,
        startedAt = 0L,
        durationMillis = minutes * 60_000L,
        format = "EPUB",
        startProgress = 0f,
        endProgress = 0.1f
    )

    @Test
    fun summaryCalendarAndDailyDetailsAgreeAndMatchGoalProgress() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repository = FakeRepository(
            listOf(
                session(today, 10, "s1"),
                session(today, 15, "s2")
            )
        )
        val summary = GetStatisticsSummaryUseCase(repository)(today)
        val calendar = GetActivityCalendarUseCase(repository)
        val month = calendar.month(YearMonth.from(today))
        val day = calendar.day(today)

        assertEquals(25 * 60_000L, summary.todayMillis)
        val calendarDay = month.first { it.dayEpoch == today.toEpochDay() }
        assertEquals(summary.todayMillis, calendarDay.durationMillis)
        assertEquals(summary.todaySessions, calendarDay.sessionCount)
        assertEquals(25 * 60_000L, day.totalMillis)
        assertEquals(2, day.sessionCount)
        assertEquals(calculateDailyGoalProgress(summary.todayMillis, 30).readMinutes, 25L)
        assertEquals(summary.days.last().durationMillis, calendarDay.durationMillis)
    }

    @Test
    fun dayDetailsGroupsSessionsByBookWithDurations() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repository = FakeRepository(
            listOf(
                session(today, 10, "s1", bookId = 1, title = "Преступление и наказание"),
                session(today, 5, "s2", bookId = 1, title = "Преступление и наказание"),
                session(today, 10, "s3", bookId = 2, title = "Идиот"),
                session(today, 7, "s4", bookId = null, title = "Удалённая книга")
            )
        )
        val day = GetActivityCalendarUseCase(repository).day(today)

        assertEquals(32 * 60_000L, day.totalMillis)
        assertEquals(4, day.sessionCount)
        assertEquals(3, day.books.size)
        val crime = day.books.first { it.title == "Преступление и наказание" }
        assertEquals(15 * 60_000L, crime.durationMillis)
        assertEquals(2, crime.sessionCount)
        assertEquals(1, crime.bookId)
        // Sorted by duration descending; deleted book keeps its stored title.
        assertEquals("Преступление и наказание", day.books[0].title)
        assertEquals("Идиот", day.books[1].title)
        assertEquals(null, day.books[2].bookId)
        assertEquals("Удалённая книга", day.books[2].title)
        assertEquals(day.totalMillis, day.books.sumOf { it.durationMillis })
    }

    @Test
    fun monthZeroFillsEveryDayAndExcludesOtherMonths() = runBlocking {
        val december = YearMonth.of(2026, 12)
        val repository = FakeRepository(
            listOf(
                session(LocalDate.of(2026, 11, 30), 20, "nov"),
                session(LocalDate.of(2026, 12, 1), 10, "first"),
                session(LocalDate.of(2026, 12, 31), 5, "last"),
                session(LocalDate.of(2027, 1, 1), 30, "next")
            )
        )
        val days = GetActivityCalendarUseCase(repository).month(december)

        assertEquals(31, days.size)
        assertEquals(LocalDate.of(2026, 12, 1).toEpochDay(), days.first().dayEpoch)
        assertEquals(LocalDate.of(2026, 12, 31).toEpochDay(), days.last().dayEpoch)
        assertEquals(10 * 60_000L, days.first().durationMillis)
        assertEquals(5 * 60_000L, days.last().durationMillis)
        assertEquals(0L, days[1].durationMillis)
        assertEquals(0, days[1].sessionCount)
        assertTrue(days.all { it.dayEpoch in LocalDate.of(2026, 12, 1).toEpochDay()..LocalDate.of(2026, 12, 31).toEpochDay() })

        val emptyMonth = GetActivityCalendarUseCase(FakeRepository(emptyList())).month(YearMonth.of(2024, 2))
        assertEquals(29, emptyMonth.size) // leap February
        assertTrue(emptyMonth.all { it.durationMillis == 0L && it.sessionCount == 0 })
    }
}
