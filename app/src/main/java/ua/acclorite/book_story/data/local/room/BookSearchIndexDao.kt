/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import ua.acclorite.book_story.data.local.dto.BookSearchIndexEntity

@Dao
interface BookSearchIndexDao {
    @Query("SELECT signature FROM BookSearchIndexEntity WHERE bookId = :bookId LIMIT 1")
    suspend fun getSignature(bookId: Int): String?

    @Query(
        "SELECT * FROM BookSearchIndexEntity " +
            "WHERE locationType IN ('TEXT', 'PDF_PAGE') " +
            "AND instr(normalizedText, :term) > 0 LIMIT :limit"
    )
    suspend fun searchByTerm(term: String, limit: Int): List<BookSearchIndexEntity>

    @Query("DELETE FROM BookSearchIndexEntity WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Int)

    @Query("DELETE FROM BookSearchIndexEntity WHERE bookId NOT IN (:bookIds)")
    suspend fun deleteNotIn(bookIds: List<Int>)

    @Query("DELETE FROM BookSearchIndexEntity")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<BookSearchIndexEntity>)

    @Transaction
    suspend fun replaceBookIndex(bookId: Int, entries: List<BookSearchIndexEntity>) {
        deleteForBook(bookId)
        insertAll(entries)
    }
}
