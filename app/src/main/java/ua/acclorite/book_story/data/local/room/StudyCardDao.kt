/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ua.acclorite.book_story.data.local.dto.StudyCardEntity

@Dao
interface StudyCardDao {
    @Query("SELECT * FROM StudyCardEntity ORDER BY updatedAt DESC, id DESC")
    fun getAllCards(): Flow<List<StudyCardEntity>>

    @Insert
    suspend fun insertCard(card: StudyCardEntity): Long

    @Update
    suspend fun updateCard(card: StudyCardEntity)

    @Query("DELETE FROM StudyCardEntity WHERE id = :id")
    suspend fun deleteCard(id: Int)

    @Query("DELETE FROM StudyCardEntity WHERE bookId = :bookId")
    suspend fun deleteCardsForBook(bookId: Int)
}
