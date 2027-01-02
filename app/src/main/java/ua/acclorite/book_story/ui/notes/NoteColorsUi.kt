/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.notes

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.note.noteColorKey

@StringRes
fun defaultNoteColorLabelRes(color: Color): Int = when (color) {
    Note.COLORS[0] -> R.string.note_color_yellow
    Note.COLORS[1] -> R.string.note_color_green
    Note.COLORS[2] -> R.string.note_color_blue
    Note.COLORS[3] -> R.string.note_color_pink
    Note.COLORS[4] -> R.string.note_color_purple
    else -> R.string.note_color_default
}

@Composable
fun noteColorLabel(color: Color, customNames: Map<Int, String>): String {
    val custom = customNames[noteColorKey(color)]?.takeIf { it.isNotBlank() }
    return custom ?: stringResource(defaultNoteColorLabelRes(color))
}

@Composable
fun noteColorLabel(color: Color): String = noteColorLabel(color, emptyMap())
