/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.main

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import ua.acclorite.book_story.R
import ua.acclorite.book_story.presentation.main.ExternalPdfEffect
import ua.acclorite.book_story.presentation.main.PendingExternalBooks
import ua.acclorite.book_story.presentation.reader.ReaderScreen
import ua.acclorite.book_story.ui.navigator.LocalNavigator

@Composable
fun ExternalPdfEffects(
    effects: Flow<ExternalPdfEffect>,
    pendingSelection: PendingExternalBooks? = null,
    onSelectPending: (Int) -> Unit = {},
    onDismissPending: () -> Unit = {}
) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    LaunchedEffect(effects, navigator) {
        effects.collect { effect ->
            when (effect) {
                is ExternalPdfEffect.OpenBook -> {
                    navigator.push(ReaderScreen(effect.bookId))
                }
                ExternalPdfEffect.OpenError -> Toast.makeText(
                    context,
                    R.string.book_external_open_error,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    pendingSelection?.let { pending ->
        AlertDialog(
            onDismissRequest = onDismissPending,
            title = { Text(stringResource(R.string.external_book_choose_book)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    pending.books.forEachIndexed { index, (book, _) ->
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPending(index) }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissPending) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
