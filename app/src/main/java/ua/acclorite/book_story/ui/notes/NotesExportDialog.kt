/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.use_case.note.NotesExportTemplate

@Composable
fun NotesExportDialog(
    noteCount: Int,
    template: NotesExportTemplate,
    onTemplateChange: (NotesExportTemplate) -> Unit,
    onShare: () -> Unit,
    onSaveToFile: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notes_export_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.notes_export_count, noteCount),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.notes_export_template),
                    style = MaterialTheme.typography.labelLarge
                )
                NotesExportTemplate.entries.forEach { option ->
                    val selected = option == template
                    Row(
                        modifier = Modifier
                            .selectable(selected = selected, onClick = { onTemplateChange(option) })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = { onTemplateChange(option) })
                        Text(
                            text = stringResource(
                                when (option) {
                                    NotesExportTemplate.STANDARD -> R.string.notes_template_standard
                                    NotesExportTemplate.OBSIDIAN -> R.string.notes_template_obsidian
                                }
                            ),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = stringResource(R.string.notes_export_overwrite_hint),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onShare) {
                Text(stringResource(R.string.notes_export_share))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSaveToFile) {
                    Text(stringResource(R.string.notes_export_save))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
