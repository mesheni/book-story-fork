/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.statistics

const val DEFAULT_DAILY_READING_GOAL_MINUTES = 30
const val MAX_DAILY_READING_GOAL_MINUTES = 24 * 60

data class DailyGoalProgress(
    val goalMinutes: Int,
    val readMinutes: Long,
    val fraction: Float
) {
    val isEnabled: Boolean get() = goalMinutes > 0
    val isReached: Boolean get() = isEnabled && readMinutes >= goalMinutes
}

fun calculateDailyGoalProgress(todayMillis: Long, goalMinutes: Int): DailyGoalProgress {
    val safeGoal = goalMinutes.coerceIn(0, MAX_DAILY_READING_GOAL_MINUTES)
    val safeToday = todayMillis.coerceAtLeast(0L)
    val readMinutes = safeToday / 60_000L
    if (safeGoal == 0) return DailyGoalProgress(0, readMinutes, 0f)
    val fraction = (safeToday.toDouble() / (safeGoal * 60_000.0)).coerceIn(0.0, 1.0).toFloat()
    return DailyGoalProgress(safeGoal, readMinutes, fraction)
}

/**
 * Minimal settings surface used by the goal controller. The statistics
 * collection flag is exposed so callers/tests can verify that changing the
 * daily goal never turns statistics collection on.
 */
interface DailyReadingGoalSettings {
    fun updateGoalMinutes(minutes: Int)
    fun setStatisticsEnabled(enabled: Boolean)
}

fun quantizeDailyGoalMinutes(minutes: Int): Int {
    val clamped = minutes.coerceIn(0, MAX_DAILY_READING_GOAL_MINUTES)
    if (clamped == 0) return 0
    val step = 5
    return ((clamped + step / 2) / step * step).coerceIn(step, MAX_DAILY_READING_GOAL_MINUTES)
}

class DailyReadingGoalController(
    private val settings: DailyReadingGoalSettings
) {
    fun setGoalMinutes(minutes: Int) {
        settings.updateGoalMinutes(quantizeDailyGoalMinutes(minutes))
    }

    fun setGoalEnabled(enabled: Boolean) {
        settings.updateGoalMinutes(
            if (enabled) DEFAULT_DAILY_READING_GOAL_MINUTES else 0
        )
    }
}
