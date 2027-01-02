/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.dto

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** User-created flashcard or dictionary entry, optionally linked to a note/book. */
@Entity(
    indices = [Index("bookId"), Index("noteId")]
)
data class StudyCardEntity(
    @PrimaryKey(true) val id: Int = 0,
    val kind: String,
    val bookId: Int? = null,
    val noteId: Int? = null,
    val front: String,
    val back: String,
    val context: String,
    val tagsJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val reviewCount: Int = 0,
    val knownCount: Int = 0
)
