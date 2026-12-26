/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.statistics

import ua.acclorite.book_story.domain.model.statistics.ActivityCalendarDay
import ua.acclorite.book_story.domain.model.statistics.DayReadingDetails
import ua.acclorite.book_story.domain.model.statistics.dailyStatistics
import ua.acclorite.book_story.domain.model.statistics.dayReadingDetails
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

class GetActivityCalendarUseCase @Inject constructor(
    private val statisticsRepository: ReadingStatisticsRepository
) {
    suspend fun month(yearMonth: YearMonth): List<ActivityCalendarDay> {
        val fromDay = yearMonth.atDay(1).toEpochDay()
        val toDay = yearMonth.atEndOfMonth().toEpochDay()
        val records = statisticsRepository.getBetween(fromDay, toDay)
        return (fromDay..toDay).map { epoch ->
            val stats = records.dailyStatistics(epoch)
            ActivityCalendarDay(
                dayEpoch = epoch,
                durationMillis = stats.durationMillis,
                sessionCount = stats.sessionCount
            )
        }
    }

    suspend fun day(date: LocalDate): DayReadingDetails {
        val epoch = date.toEpochDay()
        return statisticsRepository.getBetween(epoch, epoch).dayReadingDetails(epoch)
    }
}
