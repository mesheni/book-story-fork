/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.reviewQueueAfter

@Composable
fun StudyReviewDialog(
    cards: List<StudyCard>,
    bookTitles: Map<Int, String>,
    onReview: (StudyCard, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    // Cards answered "Again" are moved to the end of the queue instead of
    // being skipped; the review ends only when every card was marked known.
    var queue by remember(cards) { mutableStateOf(cards) }
    var revealed by remember(cards) { mutableStateOf(false) }
    var knownCards by remember(cards) { mutableStateOf(0) }
    val card = queue.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.study_review)) },
        text = {
            if (card == null) {
                Text(stringResource(R.string.study_review_done))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${knownCards + 1} / ${cards.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = card.front,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (card.context.isNotBlank()) {
                        Text(
                            text = card.context,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (revealed) {
                        Text(
                            text = card.back,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        card.bookId?.let { bookTitles[it] }?.let { title ->
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                card == null -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.study_review_close))
                    }
                }
                !revealed -> {
                    TextButton(onClick = { revealed = true }) {
                        Text(stringResource(R.string.study_review_show_answer))
                    }
                }
                else -> {
                    Row {
                        TextButton(
                            onClick = {
                                onReview(card, false)
                                revealed = false
                                queue = reviewQueueAfter(queue, card, known = false)
                            }
                        ) {
                            Text(stringResource(R.string.study_review_again))
                        }
                        TextButton(
                            onClick = {
                                onReview(card, true)
                                revealed = false
                                knownCards++
                                queue = reviewQueueAfter(queue, card, known = true)
                            }
                        ) {
                            Text(stringResource(R.string.study_review_known))
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (card != null) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
