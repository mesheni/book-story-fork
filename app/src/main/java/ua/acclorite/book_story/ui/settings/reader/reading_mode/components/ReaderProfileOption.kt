/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.reader.reading_mode.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.reader.ReaderProfile
import ua.acclorite.book_story.domain.model.reader.values
import ua.acclorite.book_story.ui.common.components.settings.ChipsWithTitle
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.common.model.ListItem

@Composable
fun ReaderProfileOption() {
    val settings = LocalSettings.current

    ChipsWithTitle(
        title = stringResource(id = R.string.reader_profile_option),
        chips = ReaderProfile.entries.map { item ->
            ListItem(
                item = item,
                title = stringResource(
                    id = when (item) {
                        ReaderProfile.STANDARD -> R.string.reader_profile_standard
                        ReaderProfile.COMPACT -> R.string.reader_profile_compact
                        ReaderProfile.LARGE -> R.string.reader_profile_large
                        ReaderProfile.FOCUS -> R.string.reader_profile_focus
                    }
                ),
                selected = item == settings.readerProfile.value
            )
        },
        onClick = { item ->
            val values = item.values()
            settings.readerProfile.update(item)
            settings.fontSize.update(values.fontSize)
            settings.lineHeight.update(values.lineHeight)
            settings.paragraphHeight.update(values.paragraphHeight)
            settings.sidePadding.update(values.sidePadding)
            settings.verticalPadding.update(values.verticalPadding)
            settings.highlightedReading.update(values.highlightedReading)
        }
    )
}
