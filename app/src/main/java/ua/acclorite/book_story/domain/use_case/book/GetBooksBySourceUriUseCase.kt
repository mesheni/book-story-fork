/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.book

import kotlinx.coroutines.CancellationException
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.repository.BookRepository
import javax.inject.Inject

class GetBooksBySourceUriUseCase @Inject constructor(
    private val bookRepository: BookRepository
) {
    /**
     * Returns a [Result] instead of collapsing failures into an empty list:
     * snapshot deletion decisions must keep files when the lookup failed.
     */
    suspend operator fun invoke(sourceUri: String): Result<List<Book>> =
        try {
            bookRepository.getBooksBySourceUri(sourceUri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
}
