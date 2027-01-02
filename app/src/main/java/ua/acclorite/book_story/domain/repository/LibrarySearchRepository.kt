/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.repository

import ua.acclorite.book_story.domain.model.search.BookSearchIndexEntry

interface LibrarySearchRepository {
    suspend fun getSignature(bookId: Int): String?

    suspend fun replaceBookIndex(bookId: Int, signature: String, entries: List<BookSearchIndexEntry>)

    suspend fun deleteForBook(bookId: Int)

    suspend fun deleteBooksNotIn(bookIds: List<Int>)

    suspend fun clear()

    suspend fun searchByTerm(term: String, limit: Int = 2000): List<BookSearchIndexEntry>
}
