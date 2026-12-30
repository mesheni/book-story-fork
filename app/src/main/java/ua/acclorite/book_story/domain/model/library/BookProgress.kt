/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import kotlin.math.roundToInt

/** Native PDF pages store position in [Book.pdfProgress]; other modes use [Book.progress]. */
fun Book.displayProgress(): Float = when (pdfOpenMode) {
    PdfOpenMode.NATIVE_PDF -> pdfProgress
    else -> progress
}.coerceIn(0f, 1f)

fun Book.displayProgressPercent(): Int = (displayProgress() * 100f).roundToInt().coerceIn(0, 100)
