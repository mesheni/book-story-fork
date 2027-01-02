/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.note.formatNoteTags
import ua.acclorite.book_story.domain.model.note.parseNoteTags

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteCard(
    note: Note,
    book: Book?,
    colorNames: Map<Int, String>,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelection: () -> Unit,
    onOpen: () -> Unit,
    onSave: (Note) -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCreateFlashcard: () -> Unit,
    onCreateDictionary: () -> Unit,
    onShareQuoteImage: () -> Unit,
    onTagClick: (String) -> Unit
) {
    var editing by remember(note.id) { mutableStateOf(false) }
    var comment by remember(note.id) { mutableStateOf(note.note) }
    var tagsText by remember(note.id) { mutableStateOf(formatNoteTags(note.tags)) }
    var color by remember(note.id) { mutableStateOf(note.color) }
    var favorite by remember(note.id) { mutableStateOf(note.favorite) }

    fun startEditing() {
        comment = note.note
        tagsText = formatNoteTags(note.tags)
        color = note.color
        favorite = note.favorite
        editing = true
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!editing && !selectionMode) Modifier.clickable(onClick = onOpen) else Modifier
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onToggleSelection() })
            }

            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .width(4.dp)
                    .size(width = 4.dp, height = 44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val pageLabel = note.pageIndex?.let {
                    stringResource(R.string.note_pdf_page, it + 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = listOfNotNull(book?.title?.takeIf { it.isNotBlank() }, pageLabel)
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!editing && !selectionMode) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (note.favorite) Icons.Default.Star else Icons.Outlined.Star,
                                contentDescription = stringResource(R.string.notes_favorite),
                                tint = if (note.favorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(onClick = { startEditing() }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.edit),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = note.selectedText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (editing) 6 else 4,
                    overflow = TextOverflow.Ellipsis
                )

                if (editing) {
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.note_comment_hint)) },
                        minLines = 2,
                        maxLines = 5
                    )
                    OutlinedTextField(
                        value = tagsText,
                        onValueChange = { tagsText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.notes_tags_label)) },
                        placeholder = { Text(stringResource(R.string.notes_tags_hint)) },
                        singleLine = true
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Note.COLORS.forEach { paletteColor ->
                            FilterChip(
                                selected = paletteColor == color,
                                onClick = { color = paletteColor },
                                label = {
                                    Text(
                                        text = noteColorLabel(paletteColor, colorNames),
                                        maxLines = 1
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(paletteColor)
                                    )
                                }
                            )
                        }
                    }

                    FilterChip(
                        selected = favorite,
                        onClick = { favorite = !favorite },
                        label = { Text(stringResource(R.string.notes_favorite)) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (favorite) Icons.Default.Star else Icons.Outlined.Star,
                                contentDescription = null
                            )
                        }
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TextButton(onClick = {
                            onSave(
                                note.copy(
                                    note = comment.trim(),
                                    tags = parseNoteTags(tagsText),
                                    color = color,
                                    favorite = favorite
                                )
                            )
                            editing = false
                        }) {
                            Text(stringResource(R.string.note_save))
                        }
                        TextButton(onClick = { editing = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                        TextButton(onClick = {
                            editing = false
                            onDelete()
                        }) {
                            Text(
                                text = stringResource(R.string.delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        TextButton(onClick = onCreateFlashcard) {
                            Text(stringResource(R.string.notes_create_flashcard))
                        }
                        TextButton(onClick = onCreateDictionary) {
                            Text(stringResource(R.string.notes_create_dictionary))
                        }
                        TextButton(onClick = onShareQuoteImage) {
                            Text(stringResource(R.string.notes_share_quote_image))
                        }
                    }
                } else {
                    if (note.note.isNotBlank()) {
                        Text(
                            text = note.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (note.tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            note.tags.forEach { tag ->
                                AssistChip(
                                    onClick = { onTagClick(tag) },
                                    label = { Text("#$tag") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
