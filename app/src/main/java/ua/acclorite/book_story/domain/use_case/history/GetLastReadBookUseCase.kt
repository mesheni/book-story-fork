/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.history

import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.repository.HistoryRepository
import javax.inject.Inject

class GetLastReadBookUseCase @Inject constructor(
    private val historyRepository: HistoryRepository
) {
    suspend operator fun invoke(): Book? =
        historyRepository.getHistory().getOrNull()
            ?.maxWithOrNull(compareBy({ it.time }, { it.id }))
            ?.book
}
