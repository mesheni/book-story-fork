/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.statistics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import ua.acclorite.book_story.domain.use_case.statistics.GetStatisticsSummaryUseCase
import java.time.LocalDate

class DailyReadingGoalTest {
    private class FakeRepository(private val sessions: List<ReadingSession>) : ReadingStatisticsRepository {
        override suspend fun save(session: ReadingSession) = Unit
        override suspend fun getAll(): List<ReadingSession> = sessions
        override suspend fun getBetween(fromDay: Long, toDay: Long): List<ReadingSession> =
            sessions.filter { it.dayEpoch in fromDay..toDay }
        override suspend fun clear() = Unit
    }

    private class FakeGoalSettings(
        var goalMinutes: Int = 0,
        var statisticsCollection: Boolean = false
    ) : DailyReadingGoalSettings {
        val statisticsUpdates = mutableListOf<Boolean>()
        override fun updateGoalMinutes(minutes: Int) {
            goalMinutes = minutes
        }
        override fun setStatisticsEnabled(enabled: Boolean) {
            statisticsUpdates.add(enabled)
            statisticsCollection = enabled
        }
    }

    private fun session(dayEpoch: Long, minutes: Int, sessionId: String) = ReadingSession(
        sessionId = sessionId,
        dayEpoch = dayEpoch,
        bookId = 1,
        bookTitle = "Преступление и наказание",
        startedAt = 0L,
        durationMillis = minutes * 60_000L,
        format = "EPUB",
        startProgress = 0f,
        endProgress = 0.1f
    )

    @Test
    fun twoSessionsOf10And15MinutesShow25Of30() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val day = today.toEpochDay()
        val repository = FakeRepository(
            listOf(session(day, 10, "a"), session(day, 15, "b"))
        )
        val summary = GetStatisticsSummaryUseCase(repository)(today)
        assertEquals(25 * 60_000L, summary.todayMillis)

        val progress = calculateDailyGoalProgress(summary.todayMillis, 30)
        assertEquals(25L, progress.readMinutes)
        assertEquals(30, progress.goalMinutes)
        assertEquals(25f / 30f, progress.fraction, 0.0001f)
        assertTrue(progress.isEnabled)
        assertFalse(progress.isReached)
    }

    @Test
    fun goalProgressHandlesDisabledOverGoalAndNegativeValues() {
        val disabled = calculateDailyGoalProgress(25 * 60_000L, 0)
        assertFalse(disabled.isEnabled)
        assertEquals(0f, disabled.fraction, 0f)
        assertFalse(disabled.isReached)

        val negative = calculateDailyGoalProgress(25 * 60_000L, -10)
        assertFalse(negative.isEnabled)

        val overGoal = calculateDailyGoalProgress(45 * 60_000L, 30)
        assertEquals(45L, overGoal.readMinutes)
        assertEquals(1f, overGoal.fraction, 0f)
        assertTrue(overGoal.isReached)

        val negativeToday = calculateDailyGoalProgress(-1_000L, 30)
        assertEquals(0L, negativeToday.readMinutes)
        assertEquals(0f, negativeToday.fraction, 0f)
    }

    @Test
    fun enablingGoalNeverEnablesStatisticsCollection() {
        val settings = FakeGoalSettings(goalMinutes = 0, statisticsCollection = false)
        val controller = DailyReadingGoalController(settings)

        controller.setGoalEnabled(true)
        assertEquals(30, settings.goalMinutes)
        assertTrue(settings.statisticsUpdates.isEmpty())
        assertFalse(settings.statisticsCollection)

        controller.setGoalMinutes(45)
        assertEquals(45, settings.goalMinutes)
        controller.setGoalMinutes(10_000)
        assertEquals(MAX_DAILY_READING_GOAL_MINUTES, settings.goalMinutes)

        controller.setGoalEnabled(false)
        assertEquals(0, settings.goalMinutes)
        assertTrue(settings.statisticsUpdates.isEmpty())
        assertFalse(settings.statisticsCollection)
    }

    @Test
    fun goalMinutesAreQuantizedToFiveMinuteSteps() {
        val settings = FakeGoalSettings()
        val controller = DailyReadingGoalController(settings)

        controller.setGoalMinutes(42)
        assertEquals(40, settings.goalMinutes)
        controller.setGoalMinutes(43)
        assertEquals(45, settings.goalMinutes)
        controller.setGoalMinutes(5)
        assertEquals(5, settings.goalMinutes)
        controller.setGoalMinutes(2)
        assertEquals(5, settings.goalMinutes)
        controller.setGoalMinutes(1440)
        assertEquals(MAX_DAILY_READING_GOAL_MINUTES, settings.goalMinutes)
        controller.setGoalMinutes(0)
        assertEquals(0, settings.goalMinutes)
    }
}
