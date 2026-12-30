/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.statistics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.domain.model.statistics.ReadingSession
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import ua.acclorite.book_story.domain.use_case.statistics.GetActivityCalendarUseCase
import java.time.LocalDate
import java.time.YearMonth

class StatisticsCalendarControllerTest {
    private inner class GatedRepository(
        private val gateMonth: YearMonth? = null
    ) : ReadingStatisticsRepository {
        val monthStarted = CompletableDeferred<Unit>()
        val releaseMonth = CompletableDeferred<Unit>()
        var monthRequests = 0
        var dayRequests = 0
        var monthCancelled = false

        override suspend fun save(session: ReadingSession) = Unit
        override suspend fun getAll(): List<ReadingSession> = emptyList()
        override suspend fun getBetween(fromDay: Long, toDay: Long): List<ReadingSession> {
            if (fromDay != toDay) {
                monthRequests++
                val month = YearMonth.from(LocalDate.ofEpochDay(fromDay))
                if (gateMonth == null || month == gateMonth) {
                    monthStarted.complete(Unit)
                    try {
                        releaseMonth.await()
                    } catch (e: CancellationException) {
                        monthCancelled = true
                        throw e
                    }
                }
                return listOf(session(LocalDate.ofEpochDay(fromDay + 5), 10, "month-$fromDay"))
            }
            dayRequests++
            return listOf(session(LocalDate.ofEpochDay(fromDay), 15, "day-$fromDay"))
        }

        override suspend fun clear() = Unit
    }

    private fun session(day: LocalDate, minutes: Int, id: String) = ReadingSession(
        sessionId = id,
        dayEpoch = day.toEpochDay(),
        bookId = 1,
        bookTitle = "Книга",
        startedAt = 0L,
        durationMillis = minutes * 60_000L,
        format = "EPUB",
        startProgress = 0f,
        endProgress = 0.1f
    )

    @Test
    fun selectingDayWhileMonthLoadsKeepsMonthDaysAndDayDetails() = runBlocking {
        val repository = GatedRepository(gateMonth = YearMonth.of(2026, 12))
        val state = MutableStateFlow(StatisticsState(calendarMonth = YearMonth.of(2026, 12)))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val controller = StatisticsCalendarController(
            state = state,
            getActivityCalendar = GetActivityCalendarUseCase(repository),
            scope = scope,
            today = { LocalDate.of(2026, 12, 15) }
        )

        controller.launchMonthLoad(selectFirstDay = true)
        assertTrue(repository.monthStarted.isCompleted)
        controller.selectDay(LocalDate.of(2026, 12, 20))

        assertEquals(LocalDate.of(2026, 12, 20), state.value.selectedDay)
        assertEquals(15 * 60_000L, state.value.selectedDayDetails?.totalMillis)
        assertTrue(state.value.calendarDays.isEmpty())
        assertEquals(1, repository.dayRequests)

        repository.releaseMonth.complete(Unit)
        withTimeout(1_000L) {
            while (state.value.calendarDays.isEmpty()) yield()
        }

        assertFalse(repository.monthCancelled)
        assertEquals(1, repository.monthRequests)
        assertEquals(31, state.value.calendarDays.size)
        assertEquals(LocalDate.of(2026, 12, 20), state.value.selectedDay)
        assertEquals(15 * 60_000L, state.value.selectedDayDetails?.totalMillis)
        // Month completion must not cancel/restart the already selected day load.
        assertEquals(1, repository.dayRequests)
        scope.cancel()
    }

    @Test
    fun changingMonthCancelsOldMonthAndIgnoresItsResult() = runBlocking {
        val repository = GatedRepository(gateMonth = YearMonth.of(2026, 12))
        val state = MutableStateFlow(StatisticsState(calendarMonth = YearMonth.of(2026, 12)))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val controller = StatisticsCalendarController(
            state = state,
            getActivityCalendar = GetActivityCalendarUseCase(repository),
            scope = scope,
            today = { LocalDate.of(2026, 12, 15) }
        )

        controller.launchMonthLoad(selectFirstDay = true)
        assertTrue(repository.monthStarted.isCompleted)
        controller.changeMonth(1)

        withTimeout(1_000L) {
            while (state.value.calendarDays.size != 31 || !repository.monthCancelled) yield()
        }

        assertEquals(YearMonth.of(2027, 1), state.value.calendarMonth)
        assertEquals(LocalDate.of(2027, 1, 1).toEpochDay(), state.value.calendarDays.first().dayEpoch)
        assertEquals(LocalDate.of(2027, 1, 1), state.value.selectedDay)
        assertTrue(repository.monthCancelled)
        scope.cancel()
    }
}
