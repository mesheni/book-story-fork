/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.room

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ua.acclorite.book_story.data.local.dto.BookEntity

@Dao
interface BookDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(
        book: BookEntity
    )

    @Query("SELECT * FROM bookentity")
    suspend fun getAllBooks(): List<BookEntity>

    @Query("SELECT filePath FROM bookentity")
    suspend fun getBookFilePaths(): List<String>

    @Query("SELECT * FROM bookentity WHERE id=:id")
    suspend fun findBookById(id: Int): BookEntity?

    @Query("SELECT * FROM bookentity WHERE sourceUri = :sourceUri LIMIT 1")
    suspend fun findBookBySourceUri(sourceUri: String): BookEntity?

    @Query("SELECT * FROM bookentity WHERE contentHash = :contentHash LIMIT 1")
    suspend fun findBookByContentHash(contentHash: String): BookEntity?

    @Query("SELECT COUNT(*) FROM bookentity WHERE sourceUri = :sourceUri")
    suspend fun countBooksBySourceUri(sourceUri: String): Int

    @Delete
    suspend fun deleteBook(book: BookEntity): Int

    @Update
    suspend fun updateBook(book: BookEntity): Int
}
