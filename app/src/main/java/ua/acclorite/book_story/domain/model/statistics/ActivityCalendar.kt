/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.statistics

data class ActivityCalendarDay(
    val dayEpoch: Long,
    val durationMillis: Long,
    val sessionCount: Int
)

data class DayReadingBook(
    val bookId: Int?,
    val title: String,
    val durationMillis: Long,
    val sessionCount: Int
)

data class DayReadingDetails(
    val dayEpoch: Long,
    val totalMillis: Long,
    val sessionCount: Int,
    val books: List<DayReadingBook>
)
