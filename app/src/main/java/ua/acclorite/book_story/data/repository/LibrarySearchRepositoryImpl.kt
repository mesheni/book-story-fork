/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.data.local.dto.BookSearchIndexEntity
import ua.acclorite.book_story.data.local.room.BookDatabase
import ua.acclorite.book_story.domain.model.search.BookSearchIndexEntry
import ua.acclorite.book_story.domain.model.search.SEARCH_META_LOCATION
import ua.acclorite.book_story.domain.model.search.SearchLocationType
import ua.acclorite.book_story.domain.repository.LibrarySearchRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibrarySearchRepositoryImpl @Inject constructor(
    private val database: BookDatabase
) : LibrarySearchRepository {

    override suspend fun getSignature(bookId: Int): String? = withContext(Dispatchers.IO) {
        database.bookSearchIndexDao.getSignature(bookId)
    }

    override suspend fun replaceBookIndex(
        bookId: Int,
        signature: String,
        entries: List<BookSearchIndexEntry>
    ) = withContext(Dispatchers.IO) {
        val rows = buildList {
            add(
                BookSearchIndexEntity(
                    bookId = bookId,
                    locationType = SEARCH_META_LOCATION,
                    locationValue = -1,
                    text = "",
                    normalizedText = "",
                    chapterTitle = null,
                    signature = signature
                )
            )
            entries.forEach { entry ->
                add(
                    BookSearchIndexEntity(
                        bookId = entry.bookId,
                        locationType = entry.locationType.storageName,
                        locationValue = entry.locationValue,
                        text = entry.text,
                        normalizedText = entry.normalizedText,
                        chapterTitle = entry.chapterTitle,
                        signature = signature
                    )
                )
            }
        }
        database.bookSearchIndexDao.replaceBookIndex(bookId, rows)
    }

    override suspend fun deleteForBook(bookId: Int) = withContext(Dispatchers.IO) {
        database.bookSearchIndexDao.deleteForBook(bookId)
    }

    override suspend fun deleteBooksNotIn(bookIds: List<Int>) = withContext(Dispatchers.IO) {
        if (bookIds.isEmpty()) {
            database.bookSearchIndexDao.deleteAll()
        } else {
            database.bookSearchIndexDao.deleteNotIn(bookIds)
        }
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        database.bookSearchIndexDao.deleteAll()
    }

    override suspend fun searchByTerm(term: String, limit: Int): List<BookSearchIndexEntry> =
        withContext(Dispatchers.IO) {
            database.bookSearchIndexDao.searchByTerm(term, limit).mapNotNull { entity ->
                val locationType = SearchLocationType.fromStorageName(entity.locationType)
                    ?: return@mapNotNull null
                BookSearchIndexEntry(
                    bookId = entity.bookId,
                    locationType = locationType,
                    locationValue = entity.locationValue,
                    text = entity.text,
                    normalizedText = entity.normalizedText,
                    chapterTitle = entity.chapterTitle,
                    signature = entity.signature
                )
            }
        }
}
