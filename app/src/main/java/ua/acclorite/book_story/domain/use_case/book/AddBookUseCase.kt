/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.book

import androidx.core.net.toUri
import ua.acclorite.book_story.core.CoverImage
import ua.acclorite.book_story.core.log.logE
import ua.acclorite.book_story.core.log.logI
import ua.acclorite.book_story.core.log.logW
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.service.CoverImageHandler
import javax.inject.Inject

private const val TAG = "AddBook"

sealed interface AddBookOutcome {
    data object Added : AddBookOutcome
    data class Duplicate(val existingBookId: Int) : AddBookOutcome
    data class Failed(val reason: String?) : AddBookOutcome
}

data class AddBookSummary(
    val addedCount: Int,
    val duplicateCount: Int,
    val failedCount: Int
) {
    val hasAdded: Boolean get() = addedCount > 0
}

fun summarizeAddOutcomes(outcomes: List<AddBookOutcome>): AddBookSummary = AddBookSummary(
    addedCount = outcomes.count { it is AddBookOutcome.Added },
    duplicateCount = outcomes.count { it is AddBookOutcome.Duplicate },
    failedCount = outcomes.count { it is AddBookOutcome.Failed }
)

class AddBookUseCase @Inject constructor(
    private val bookRepository: BookRepository,
    private val coverImageHandler: CoverImageHandler
) {

    /**
     * Inserts [book] unless a book with the same content fingerprint already
     * exists. Exact duplicates keep the existing row (progress, notes and
     * bookmarks untouched); another edition with the same title is inserted.
     */
    suspend operator fun invoke(book: Book, coverImage: CoverImage?): AddBookOutcome {
        logI(TAG, "Inserting [${book.title}].")

        val contentHash = book.contentHash
        if (contentHash != null) {
            val existing = bookRepository.getBookByContentHash(contentHash).getOrNull()
            if (existing != null) {
                logI(TAG, "Skipped exact duplicate of [${existing.title}] (id=${existing.id}).")
                return AddBookOutcome.Duplicate(existingBookId = existing.id)
            }
        }

        val coverImageUri = coverImage?.let { coverImage ->
            coverImageHandler.saveCover(coverImage).fold(
                onSuccess = {
                    logI(TAG, "Successfully saved cover image of [${book.title}].")
                    it.toUri()
                },
                onFailure = {
                    logW(TAG, "Could not save cover image with error: ${it.message}")
                    null
                }
            )
        }

        return bookRepository.addBook(book = book.copy(coverImage = coverImageUri)).fold(
            onSuccess = {
                logI(TAG, "Successfully inserted [${book.title}].")
                AddBookOutcome.Added
            },
            onFailure = {
                logE(TAG, "Could not insert [${book.title}] with error: ${it.message}")
                AddBookOutcome.Failed(it.message)
            }
        )
    }
}
