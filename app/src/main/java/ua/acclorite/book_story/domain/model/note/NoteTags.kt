/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.note

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import ua.acclorite.book_story.domain.model.search.normalizeSearchText

const val MAX_NOTE_TAGS = 20
const val MAX_NOTE_TAG_LENGTH = 40

/** Trims a tag, strips a leading `#` and bounds its length. */
fun cleanNoteTag(raw: String): String {
    val trimmed = raw.trim().trimStart('#').trim()
    return trimmed.take(MAX_NOTE_TAG_LENGTH)
}

/** Case/ё-insensitive key used to deduplicate and compare tags. */
fun normalizeNoteTag(tag: String): String = normalizeSearchText(cleanNoteTag(tag))

/**
 * Parses a comma/semicolon/newline separated tag input into a deduplicated,
 * bounded list preserving the user's original casing.
 */
fun parseNoteTags(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val seen = mutableSetOf<String>()
    val result = mutableListOf<String>()
    raw.split(',', ';', '\n', '\r').forEach { part ->
        val tag = cleanNoteTag(part)
        if (tag.isEmpty()) return@forEach
        val key = normalizeNoteTag(tag)
        if (key.isNotEmpty() && seen.add(key)) {
            result += tag
            if (result.size >= MAX_NOTE_TAGS) return result
        }
    }
    return result
}

fun formatNoteTags(tags: List<String>): String = tags.joinToString(", ")

fun encodeNoteTags(tags: List<String>): String {
    if (tags.isEmpty()) return "[]"
    return JsonArray(tags.map(::JsonPrimitive)).toString()
}

fun decodeNoteTags(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        Json.parseToJsonElement(json).jsonArray
            .mapNotNull { it.jsonPrimitive.contentOrNullSafe() }
            .map(::cleanNoteTag)
            .filter { it.isNotEmpty() }
    }.getOrDefault(emptyList())
}

private fun JsonPrimitive.contentOrNullSafe(): String? =
    if (this is JsonPrimitive && this.isString) content else null
