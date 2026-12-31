/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.book_info

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.displayProgress
import ua.acclorite.book_story.domain.model.library.displayProgressText
import ua.acclorite.book_story.presentation.book_info.BookInfoEvent
import ua.acclorite.book_story.ui.common.components.common.StyledText

@Composable
fun BookInfoLayoutButton(
    book: Book,
    nextVolumeBookId: Int?,
    nextVolumeTitle: String?,
    navigateToReader: (BookInfoEvent.OnNavigateToReader) -> Unit,
    navigateToNextVolume: (BookInfoEvent.OnNavigateToNextVolume) -> Unit
) {
    val progress = book.displayProgress()

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        Button(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            onClick = {
                navigateToReader(BookInfoEvent.OnNavigateToReader)
            }
        ) {
            StyledText(
                text = if (progress == 0f) stringResource(id = R.string.start_reading)
                else stringResource(
                    id = R.string.continue_reading_query,
                    book.displayProgressText()
                )
            )
        }

        if (nextVolumeBookId != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                onClick = { navigateToNextVolume(BookInfoEvent.OnNavigateToNextVolume) }
            ) {
                StyledText(
                    text = stringResource(
                        id = R.string.next_volume_action,
                        nextVolumeTitle.orEmpty()
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
