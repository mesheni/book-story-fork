/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

import java.util.Locale

sealed interface SleepTimerState {
    data object Off : SleepTimerState

    /** Pauses playback after [remainingMillis] of wall time. */
    data class Timed(val remainingMillis: Long) : SleepTimerState

    /** Pauses playback after the current chapter's last sentence. */
    data object EndOfChapter : SleepTimerState
}

val TTS_SLEEP_TIMER_OPTIONS_MINUTES: List<Int> = listOf(5, 10, 15, 30, 45, 60)

/** Formats remaining time as m:ss, rounding up partial seconds. */
fun formatSleepTimerRemaining(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
