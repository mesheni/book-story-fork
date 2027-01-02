/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.formatNoteTags
import ua.acclorite.book_story.domain.model.note.parseNoteTags
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.StudyCardKind

@Composable
fun StudyCardEditorDialog(
    card: StudyCard?,
    books: List<Book>,
    initialKind: StudyCardKind,
    onSave: (StudyCard) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val key = card?.id ?: -1
    var kind by remember(key) { mutableStateOf(card?.kind ?: initialKind) }
    var front by remember(key) { mutableStateOf(card?.front.orEmpty()) }
    var back by remember(key) { mutableStateOf(card?.back.orEmpty()) }
    var context by remember(key) { mutableStateOf(card?.context.orEmpty()) }
    var tagsText by remember(key) { mutableStateOf(formatNoteTags(card?.tags.orEmpty())) }
    var bookId by remember(key) { mutableStateOf(card?.bookId) }
    var showBookMenu by remember { mutableStateOf(false) }

    val selectedBookTitle = bookId?.let { id -> books.firstOrNull { it.id == id }?.title }
        ?: stringResource(R.string.study_no_book)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (card == null) R.string.study_add_card else R.string.study_edit_card
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyCardKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = {
                                Text(
                                    stringResource(
                                        if (option == StudyCardKind.FLASHCARD) {
                                            R.string.study_kind_flashcard
                                        } else {
                                            R.string.study_kind_dictionary
                                        }
                                    )
                                )
                            }
                        )
                    }
                }

                Box {
                    TextButton(onClick = { showBookMenu = true }) {
                        Text(
                            text = selectedBookTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = showBookMenu,
                        onDismissRequest = { showBookMenu = false },
                        modifier = Modifier.heightIn(max = 280.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.study_no_book)) },
                            onClick = {
                                bookId = null
                                showBookMenu = false
                            }
                        )
                        books.sortedBy { it.title.lowercase() }.forEach { book ->
                            DropdownMenuItem(
                                text = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    bookId = book.id
                                    showBookMenu = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = front,
                    onValueChange = { front = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            stringResource(
                                if (kind == StudyCardKind.FLASHCARD) {
                                    R.string.study_front
                                } else {
                                    R.string.study_word
                                }
                            )
                        )
                    },
                    minLines = 2,
                    maxLines = 5
                )
                OutlinedTextField(
                    value = back,
                    onValueChange = { back = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            stringResource(
                                if (kind == StudyCardKind.FLASHCARD) {
                                    R.string.study_back
                                } else {
                                    R.string.study_definition
                                }
                            )
                        )
                    },
                    minLines = 2,
                    maxLines = 5
                )
                OutlinedTextField(
                    value = context,
                    onValueChange = { context = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.study_context)) },
                    minLines = 2,
                    maxLines = 4
                )
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.notes_tags_label)) },
                    placeholder = { Text(stringResource(R.string.notes_tags_hint)) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = front.isNotBlank(),
                onClick = {
                    onSave(
                        StudyCard(
                            id = card?.id ?: 0,
                            kind = kind,
                            bookId = bookId,
                            noteId = card?.noteId,
                            front = front.trim(),
                            back = back.trim(),
                            context = context.trim(),
                            tags = parseNoteTags(tagsText),
                            createdAt = card?.createdAt ?: 0L,
                            updatedAt = card?.updatedAt ?: 0L,
                            reviewCount = card?.reviewCount ?: 0,
                            knownCount = card?.knownCount ?: 0
                        )
                    )
                }
            ) {
                Text(stringResource(R.string.note_save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            text = stringResource(R.string.delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
