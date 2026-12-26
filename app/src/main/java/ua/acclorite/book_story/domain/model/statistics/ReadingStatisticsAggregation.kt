/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.statistics

/**
 * Shared day aggregation used by the statistics summary and the activity
 * calendar, so both views always report the same totals for a given day.
 */
fun List<ReadingSession>.dailyStatistics(dayEpoch: Long): DailyReadingStatistics {
    val records = filter { it.dayEpoch == dayEpoch && it.durationMillis > 0L }
    return DailyReadingStatistics(
        dayEpoch = dayEpoch,
        durationMillis = records.sumOf { it.durationMillis },
        sessionCount = records.map { it.sessionId }.distinct().size
    )
}

fun List<ReadingSession>.dayReadingDetails(dayEpoch: Long): DayReadingDetails {
    val records = filter { it.dayEpoch == dayEpoch && it.durationMillis > 0L }
    val books = records
        .groupBy { it.bookId to it.bookTitle }
        .map { (key, rows) ->
            DayReadingBook(
                bookId = key.first,
                title = key.second,
                durationMillis = rows.sumOf { it.durationMillis },
                sessionCount = rows.map { it.sessionId }.distinct().size
            )
        }
        .sortedWith(compareByDescending<DayReadingBook> { it.durationMillis }.thenBy { it.title })
    return DayReadingDetails(
        dayEpoch = dayEpoch,
        totalMillis = records.sumOf { it.durationMillis },
        sessionCount = records.map { it.sessionId }.distinct().size,
        books = books
    )
}
