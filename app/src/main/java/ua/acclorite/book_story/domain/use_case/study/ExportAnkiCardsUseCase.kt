/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.use_case.study

import ua.acclorite.book_story.domain.model.note.cleanNoteTag
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.StudyCardKind
import javax.inject.Inject

/**
 * Renders study cards as an Anki-importable tab-separated text file.
 * HTML is enabled in the header so line breaks and context formatting survive;
 * every field value is escaped by [htmlEscape].
 */
class ExportAnkiCardsUseCase @Inject constructor() {

    operator fun invoke(cards: List<StudyCard>, bookTitles: Map<Int, String>): String {
        val builder = StringBuilder()
        builder.appendLine("#separator:tab")
        builder.appendLine("#html:true")
        builder.appendLine("#notetype:Basic")
        builder.appendLine("#deck:Book's Story")
        builder.appendLine("#columns:Front\tBack\tTags")

        cards.forEach { card ->
            val context = card.context.trim()
            val bookTitle = card.bookId?.let { bookTitles[it] }.orEmpty().trim()
            val back = buildString {
                append(htmlEscape(card.back))
                if (context.isNotEmpty()) {
                    if (isNotEmpty()) append("<br><br>")
                    append("<i>").append(htmlEscape(context)).append("</i>")
                }
                if (bookTitle.isNotEmpty()) {
                    if (isNotEmpty()) append("<br><br>")
                    append("<small>").append(htmlEscape(bookTitle)).append("</small>")
                }
            }
            builder.append(htmlEscape(card.front))
            builder.append('\t')
            builder.append(back)
            builder.append('\t')
            builder.append(ankiTags(card))
            builder.appendLine()
        }
        return builder.toString()
    }

    internal fun htmlEscape(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\n", "<br>")
            .replace("\t", " ")

    private fun ankiTags(card: StudyCard): String {
        val tags = mutableListOf("book-story", card.kind.name.lowercase())
        card.tags.forEach { raw ->
            val tag = cleanNoteTag(raw).replace(Regex("\\s+"), "_")
            if (tag.isNotEmpty()) tags += tag
        }
        return tags.distinct().joinToString(" ")
    }
}
