/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.book_info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.parseSeriesNumber
import ua.acclorite.book_story.presentation.book_info.BookInfoEvent

@Composable
fun BookInfoSeriesDialog(
    book: Book,
    actionSeriesDialog: (BookInfoEvent.OnActionSeriesDialog) -> Unit,
    dismissDialog: (BookInfoEvent.OnDismissDialog) -> Unit
) {
    var series by remember(book.id, book.series) { mutableStateOf(book.series.orEmpty()) }
    var seriesIndex by remember(book.id, book.seriesIndex) {
        mutableStateOf(book.seriesIndex?.let(::formatSeriesNumber).orEmpty())
    }
    var manualOrder by remember(book.id, book.manualSeriesOrder) {
        mutableStateOf(book.manualSeriesOrder?.toString().orEmpty())
    }

    AlertDialog(
        onDismissRequest = { dismissDialog(BookInfoEvent.OnDismissDialog) },
        title = { Text(stringResource(id = R.string.series_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = series,
                    onValueChange = { series = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(id = R.string.series_name_option)) }
                )
                OutlinedTextField(
                    value = seriesIndex,
                    onValueChange = { seriesIndex = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text(stringResource(id = R.string.series_index_option)) }
                )
                OutlinedTextField(
                    value = manualOrder,
                    onValueChange = { manualOrder = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(id = R.string.series_manual_order_option)) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                actionSeriesDialog(
                    BookInfoEvent.OnActionSeriesDialog(
                        series = series.trim().takeIf { it.isNotEmpty() },
                        seriesIndex = parseSeriesNumber(seriesIndex),
                        manualSeriesOrder = manualOrder.trim().toIntOrNull()
                    )
                )
            }) {
                Text(stringResource(id = R.string.note_save))
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissDialog(BookInfoEvent.OnDismissDialog) }) {
                Text(stringResource(id = R.string.cancel))
            }
        }
    )
}

private fun formatSeriesNumber(value: Float): String =
    if (value % 1f == 0f) value.toInt().toString() else value.toString()
