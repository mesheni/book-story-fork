/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.mapper.study

import ua.acclorite.book_story.data.local.dto.StudyCardEntity
import ua.acclorite.book_story.domain.model.note.decodeNoteTags
import ua.acclorite.book_story.domain.model.note.encodeNoteTags
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.StudyCardKind
import javax.inject.Inject

interface StudyCardMapper {
    fun toEntity(card: StudyCard): StudyCardEntity
    fun toCard(entity: StudyCardEntity): StudyCard
}

class StudyCardMapperImpl @Inject constructor() : StudyCardMapper {
    override fun toEntity(card: StudyCard): StudyCardEntity = StudyCardEntity(
        id = card.id,
        kind = card.kind.name,
        bookId = card.bookId,
        noteId = card.noteId,
        front = card.front,
        back = card.back,
        context = card.context,
        tagsJson = if (card.tags.isEmpty()) null else encodeNoteTags(card.tags),
        createdAt = card.createdAt,
        updatedAt = card.updatedAt,
        reviewCount = card.reviewCount,
        knownCount = card.knownCount
    )

    override fun toCard(entity: StudyCardEntity): StudyCard = StudyCard(
        id = entity.id,
        kind = runCatching { StudyCardKind.valueOf(entity.kind) }.getOrDefault(StudyCardKind.FLASHCARD),
        bookId = entity.bookId,
        noteId = entity.noteId,
        front = entity.front,
        back = entity.back,
        context = entity.context,
        tags = decodeNoteTags(entity.tagsJson),
        createdAt = entity.createdAt,
        updatedAt = entity.updatedAt,
        reviewCount = entity.reviewCount,
        knownCount = entity.knownCount
    )
}
