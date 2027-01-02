/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.data.local.room.BookDatabase
import ua.acclorite.book_story.data.mapper.study.StudyCardMapper
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.repository.StudyCardRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StudyCardRepositoryImpl @Inject constructor(
    private val database: BookDatabase,
    private val mapper: StudyCardMapper
) : StudyCardRepository {

    override fun getAllCards(): Flow<List<StudyCard>> = database.studyCardDao.getAllCards()
        .map { entities -> entities.map(mapper::toCard) }
        .flowOn(Dispatchers.IO)

    override suspend fun insertCard(card: StudyCard): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            database.studyCardDao.insertCard(mapper.toEntity(card))
        }
    }

    override suspend fun updateCard(card: StudyCard): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) {
            database.studyCardDao.updateCard(mapper.toEntity(card))
        }
    }

    override suspend fun deleteCard(cardId: Int): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) {
            database.studyCardDao.deleteCard(cardId)
        }
    }
}
