/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.note

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

const val MAX_NOTE_COLOR_NAME_LENGTH = 40

/** Stable palette key for a note color (ARGB int). */
fun noteColorKey(color: Color): Int = color.toArgb()

fun sanitizeNoteColorName(name: String): String =
    name.trim().replace(Regex("\\s+"), " ").take(MAX_NOTE_COLOR_NAME_LENGTH)

fun encodeNoteColorNames(names: Map<Int, String>): String {
    val clean = names.entries
        .mapNotNull { (key, value) ->
            val name = sanitizeNoteColorName(value)
            if (name.isEmpty()) null else key.toString() to JsonPrimitive(name)
        }
        .toMap()
    return JsonObject(clean).toString()
}

fun decodeNoteColorNames(raw: String?): Map<Int, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
        Json.parseToJsonElement(raw).let { it as JsonObject }
            .mapNotNull { (key, value) ->
                val colorKey = key.toIntOrNull() ?: return@mapNotNull null
                val name = sanitizeNoteColorName((value as? JsonPrimitive)?.content.orEmpty())
                if (name.isEmpty()) null else colorKey to name
            }
            .toMap()
    }.getOrDefault(emptyMap())
}
