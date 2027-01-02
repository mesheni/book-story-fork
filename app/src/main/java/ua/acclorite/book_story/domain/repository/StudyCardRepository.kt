/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.repository

import kotlinx.coroutines.flow.Flow
import ua.acclorite.book_story.domain.model.study.StudyCard

interface StudyCardRepository {
    fun getAllCards(): Flow<List<StudyCard>>

    suspend fun insertCard(card: StudyCard): Result<Long>

    suspend fun updateCard(card: StudyCard): Result<Unit>

    suspend fun deleteCard(cardId: Int): Result<Unit>
}
