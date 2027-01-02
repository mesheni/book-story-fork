/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.dto

import androidx.room.Entity
import androidx.room.Index

/**
 * Derived full-text search chunk. One row per text list item (`TEXT`),
 * PDF page (`PDF_PAGE`), or a per-book `META` sentinel row storing the
 * source signature so unchanged books are not re-indexed.
 */
@Entity(
    primaryKeys = ["bookId", "locationType", "locationValue"],
    indices = [Index("bookId")]
)
data class BookSearchIndexEntity(
    val bookId: Int,
    val locationType: String,
    val locationValue: Int,
    val text: String,
    val normalizedText: String,
    val chapterTitle: String? = null,
    val signature: String
)
