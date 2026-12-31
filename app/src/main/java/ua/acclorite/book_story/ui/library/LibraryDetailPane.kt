/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.displayProgress
import ua.acclorite.book_story.domain.model.library.displayProgressText
import ua.acclorite.book_story.domain.model.library.effectiveSeriesOrder
import ua.acclorite.book_story.domain.model.library.nextSeriesVolume
import ua.acclorite.book_story.domain.model.library.normalizedSeries
import ua.acclorite.book_story.ui.common.components.common.AsyncCoverImage
import ua.acclorite.book_story.ui.common.components.common.StyledText

@Composable
fun LibraryDetailPane(
    book: Book?,
    allBooks: List<Book>,
    navigateToReader: (Int) -> Unit,
    navigateToBookInfo: (Int) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        if (book == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                StyledText(
                    text = stringResource(id = R.string.library_select_book_hint),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                )
            }
            return@Surface
        }

        val nextVolume = remember(book, allBooks) { nextSeriesVolume(book, allBooks) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (book.coverImage != null) {
                AsyncCoverImage(
                    uri = book.coverImage,
                    modifier = Modifier.size(width = 150.dp, height = 215.dp),
                    contentDescription = null
                )
            }
            Spacer(Modifier.height(16.dp))
            StyledText(
                text = book.title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 3
            )
            Spacer(Modifier.height(4.dp))
            StyledText(
                text = book.author.asString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )

            book.normalizedSeries()?.let { series ->
                Spacer(Modifier.height(8.dp))
                val order = book.effectiveSeriesOrder()
                val seriesText = if (order != null) {
                    stringResource(id = R.string.series_with_order, series, order)
                } else {
                    stringResource(id = R.string.series_label, series)
                }
                StyledText(
                    text = seriesText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.secondary
                    )
                )
            }

            if (book.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    book.tags.forEach { tag ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            StyledText(
                                text = tag,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            val progress = book.displayProgress()
            val progressText = book.displayProgressText()
            StyledText(
                text = progressText,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(16.dp))
            Button(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                onClick = { navigateToReader(book.id) }
            ) {
                StyledText(
                    text = if (progress == 0f) stringResource(id = R.string.start_reading)
                    else stringResource(
                        id = R.string.continue_reading_query,
                        progressText
                    )
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                onClick = { navigateToBookInfo(book.id) }
            ) {
                StyledText(text = stringResource(id = R.string.book_details_action))
            }
            if (nextVolume != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    onClick = { navigateToReader(nextVolume.id) }
                ) {
                    StyledText(
                        text = stringResource(id = R.string.next_volume_action, nextVolume.title),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
