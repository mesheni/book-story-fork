/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.study

/**
 * Advances the review queue after answering [card]:
 * - known answer removes the card from the queue;
 * - "Again" moves it to the end so it is shown again later (or repeated if
 *   it is the only remaining card).
 */
fun reviewQueueAfter(queue: List<StudyCard>, card: StudyCard, known: Boolean): List<StudyCard> =
    when {
        known -> if (queue.firstOrNull() == card) queue.drop(1) else queue - card
        queue.size > 1 && queue.firstOrNull() == card -> queue.drop(1) + card
        else -> queue
    }
