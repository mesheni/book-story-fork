/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.study

import androidx.compose.runtime.Immutable

enum class StudyCardKind {
    FLASHCARD,
    DICTIONARY
}

@Immutable
data class StudyCard(
    val id: Int = 0,
    val kind: StudyCardKind = StudyCardKind.FLASHCARD,
    val bookId: Int? = null,
    val noteId: Int? = null,
    val front: String,
    val back: String = "",
    val context: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val reviewCount: Int = 0,
    val knownCount: Int = 0
)
