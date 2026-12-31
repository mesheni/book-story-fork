/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import ua.acclorite.book_story.core.helpers.calculateProgress
import kotlin.math.roundToInt

/** Native PDF pages store position in [Book.pdfProgress]; other modes use [Book.progress]. */
fun Book.displayProgress(): Float = when (pdfOpenMode) {
    PdfOpenMode.NATIVE_PDF -> pdfProgress
    else -> progress
}.coerceIn(0f, 1f)

fun Book.displayProgressPercent(): Int = (displayProgress() * 100f).roundToInt().coerceIn(0, 100)

/** Human-readable progress (for example, "42.5%") for the mode this book is read in. */
fun Book.displayProgressText(digits: Int = 1): String =
    "${displayProgress().calculateProgress(digits)}%"
