/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

/** Parses EPUB/FB2 series numbers such as "2", "2.5" or "2,5". */
fun parseSeriesNumber(raw: String?): Float? {
    val normalized = raw?.trim()?.replace(',', '.') ?: return null
    if (normalized.isEmpty()) return null
    val value = normalized.toFloatOrNull() ?: return null
    return value.takeIf { it.isFinite() && it >= 0f }
}
