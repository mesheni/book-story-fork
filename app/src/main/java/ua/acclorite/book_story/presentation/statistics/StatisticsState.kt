/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.statistics

import androidx.compose.runtime.Immutable
import ua.acclorite.book_story.domain.model.statistics.ActivityCalendarDay
import ua.acclorite.book_story.domain.model.statistics.DayReadingDetails
import ua.acclorite.book_story.domain.model.statistics.StatisticsSummary
import java.time.LocalDate
import java.time.YearMonth

@Immutable
data class StatisticsState(
    val summary: StatisticsSummary? = null,
    val isLoading: Boolean = true,
    val showClearDialog: Boolean = false,
    val calendarMonth: YearMonth = YearMonth.now(),
    val calendarDays: List<ActivityCalendarDay> = emptyList(),
    val selectedDay: LocalDate? = null,
    val selectedDayDetails: DayReadingDetails? = null
)
