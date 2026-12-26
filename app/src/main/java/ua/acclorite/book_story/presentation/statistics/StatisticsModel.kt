/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.statistics

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.domain.service.ReadingSessionTracker
import ua.acclorite.book_story.domain.use_case.statistics.ExportReadingStatisticsUseCase
import ua.acclorite.book_story.domain.use_case.statistics.GetActivityCalendarUseCase
import ua.acclorite.book_story.domain.use_case.statistics.GetStatisticsSummaryUseCase
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

@HiltViewModel
class StatisticsModel @Inject constructor(
    private val getSummary: GetStatisticsSummaryUseCase,
    private val getActivityCalendar: GetActivityCalendarUseCase,
    private val exportStatistics: ExportReadingStatisticsUseCase,
    private val readingSessionTracker: ReadingSessionTracker,
    private val application: Application
) : ViewModel() {
    private val _state = MutableStateFlow(StatisticsState())
    val state = _state.asStateFlow()
    private var calendarJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching { getSummary() }.onSuccess { summary ->
                _state.update { it.copy(summary = summary, isLoading = false) }
            }.onFailure {
                _state.update { it.copy(isLoading = false) }
            }
            launchCalendarLoad(selectFirstDay = false)
        }
    }

    fun previousMonth() = changeMonth(-1)

    fun nextMonth() = changeMonth(1)

    private fun changeMonth(delta: Long) {
        val target = _state.value.calendarMonth.plusMonths(delta)
        _state.update { it.copy(calendarMonth = target) }
        launchCalendarLoad(selectFirstDay = true)
    }

    fun selectDay(date: LocalDate) {
        _state.update { it.copy(selectedDay = date) }
        calendarJob?.cancel()
        calendarJob = viewModelScope.launch {
            val details = runCalendarCall { getActivityCalendar.day(date) }.getOrNull()
            _state.update {
                if (it.selectedDay == date) it.copy(selectedDayDetails = details) else it
            }
        }
    }

    private fun launchCalendarLoad(selectFirstDay: Boolean) {
        calendarJob?.cancel()
        calendarJob = viewModelScope.launch { loadCalendar(selectFirstDay) }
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

    private suspend fun loadCalendar(selectFirstDay: Boolean = false) {
        val month = _state.value.calendarMonth
        val days = runCalendarCall { getActivityCalendar.month(month) }.getOrDefault(emptyList())
        if (_state.value.calendarMonth != month) return
        val currentSelected = _state.value.selectedDay
        val today = LocalDate.now()
        val selected = when {
            !selectFirstDay && currentSelected != null && YearMonth.from(currentSelected) == month -> currentSelected
            !selectFirstDay && YearMonth.from(today) == month -> today
            else -> month.atDay(1)
        }
        val details = runCalendarCall { getActivityCalendar.day(selected) }.getOrNull()
        if (_state.value.calendarMonth != month) return
        _state.update { current ->
            if (current.calendarMonth != month) current
            else current.copy(
                calendarDays = days,
                selectedDay = selected,
                selectedDayDetails = details
            )
        }
    }

    fun requestClear() {
        _state.update { it.copy(showClearDialog = true) }
    }

    fun updateCollectionEnabled(enabled: Boolean) {
        viewModelScope.launch { readingSessionTracker.setEnabled(enabled) }
    }

    fun dismissClear() {
        _state.update { it.copy(showClearDialog = false) }
    }

    fun confirmClear() {
        viewModelScope.launch {
            val result = runCatching { readingSessionTracker.clearStatistics() }
            _state.update { it.copy(showClearDialog = false) }
            if (result.isSuccess) refresh()
        }
    }

    suspend fun exportCsv(): Uri = withContext(Dispatchers.IO) {
        val csv = exportStatistics()
        val directory = File(application.cacheDir, "statistics").apply { mkdirs() }
        directory.listFiles()?.forEach { it.delete() }
        val file = File(directory, "reading-statistics.csv").apply { writeText(csv, Charsets.UTF_8) }
        FileProvider.getUriForFile(
            application,
            "${application.packageName}.fileprovider",
            file
        )
    }

    fun shareCsv(onReady: (Uri) -> Unit, onError: () -> Unit) {
        viewModelScope.launch {
            runCatching { exportCsv() }
                .onSuccess(onReady)
                .onFailure { onError() }
        }
    }
}
