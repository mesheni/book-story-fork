/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.statistics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.acclorite.book_story.domain.use_case.statistics.GetActivityCalendarUseCase
import java.time.LocalDate
import java.time.YearMonth

/**
 * Loads the activity calendar month and selected day independently so picking
 * a day never cancels an in-flight month request.
 */
internal class StatisticsCalendarController(
    private val state: MutableStateFlow<StatisticsState>,
    private val getActivityCalendar: GetActivityCalendarUseCase,
    private val scope: CoroutineScope,
    private val today: () -> LocalDate = LocalDate::now
) {
    private var monthJob: Job? = null
    private var dayJob: Job? = null

    fun changeMonth(delta: Long) {
        val target = state.value.calendarMonth.plusMonths(delta)
        state.update {
            it.copy(
                calendarMonth = target,
                calendarDays = emptyList(),
                selectedDay = null,
                selectedDayDetails = null
            )
        }
        launchMonthLoad(selectFirstDay = true)
    }

    fun selectDay(date: LocalDate) {
        state.update { current ->
            if (current.selectedDay == date) current
            else current.copy(selectedDay = date, selectedDayDetails = null)
        }
        // Only the selected-day request is replaced; an in-flight month load
        // must still finish so the calendar never keeps a previous month's days.
        launchDayLoad(date)
    }

    fun launchMonthLoad(selectFirstDay: Boolean) {
        monthJob?.cancel()
        monthJob = scope.launch { loadMonth(selectFirstDay) }
    }

    private fun launchDayLoad(date: LocalDate) {
        dayJob?.cancel()
        dayJob = scope.launch {
            val details = runCalendarCall { getActivityCalendar.day(date) }.getOrNull()
            state.update { current ->
                if (current.selectedDay == date) current.copy(selectedDayDetails = details) else current
            }
        }
    }

    /** Cancellation must propagate (never be swallowed into an empty result). */
    private suspend fun <T> runCalendarCall(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private suspend fun loadMonth(selectFirstDay: Boolean) {
        val month = state.value.calendarMonth
        val days = runCalendarCall { getActivityCalendar.month(month) }.getOrDefault(emptyList())
        if (state.value.calendarMonth != month) return
        val previousSelected = state.value.selectedDay
        val today = today()
        val selected = when {
            // A day the user picked while the month was loading wins over defaults.
            previousSelected != null && YearMonth.from(previousSelected) == month -> previousSelected
            !selectFirstDay && YearMonth.from(today) == month -> today
            else -> month.atDay(1)
        }
        state.update { current ->
            if (current.calendarMonth != month) {
                current
            } else {
                current.copy(
                    calendarDays = days,
                    selectedDay = selected,
                    selectedDayDetails = if (current.selectedDay == selected) {
                        current.selectedDayDetails
                    } else {
                        null
                    }
                )
            }
        }
        // A selection made while the month was loading already owns its day job.
        // On an explicit refresh (!selectFirstDay) day details should still reload.
        if (!selectFirstDay || selected != previousSelected) {
            launchDayLoad(selected)
        }
    }
}
