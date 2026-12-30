/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import java.util.Locale

/** Parses EPUB/FB2 series numbers such as "2", "2.5" or "2,5". */
fun parseSeriesNumber(raw: String?): Float? {
    val normalized = raw?.trim()?.replace(',', '.') ?: return null
    if (normalized.isEmpty()) return null
    val value = normalized.toFloatOrNull() ?: return null
    return value.takeIf { it.isFinite() && it >= 0f }
}

fun Book.normalizedSeries(): String? = series?.trim()?.takeIf { it.isNotEmpty() }

/** Manual user order wins over the parsed series index. */
fun Book.effectiveSeriesOrder(): Float? =
    manualSeriesOrder?.toFloat() ?: seriesIndex

val seriesVolumeComparator: Comparator<Book> =
    compareBy<Book> { it.effectiveSeriesOrder() ?: Float.MAX_VALUE }
        .thenBy { it.title.trim().lowercase(Locale.ROOT) }

/** Next book in the same series according to parsed/manual volume order. */
fun nextSeriesVolume(current: Book, books: List<Book>): Book? {
    val seriesKey = current.normalizedSeries() ?: return null
    val neighbours = books.filter { candidate ->
        candidate.id != current.id &&
                candidate.normalizedSeries()?.equals(seriesKey, ignoreCase = true) == true
    }
    val sorted = (listOf(current) + neighbours).sortedWith(seriesVolumeComparator)
    val index = sorted.indexOfFirst { it.id == current.id }
    if (index < 0) return null
    return sorted.getOrNull(index + 1)
}
