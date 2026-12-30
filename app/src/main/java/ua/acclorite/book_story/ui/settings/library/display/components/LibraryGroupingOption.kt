/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.library.display.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.LibraryGrouping
import ua.acclorite.book_story.ui.common.components.settings.SegmentedButtonWithTitle
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.common.model.ListItem

@Composable
fun LibraryGroupingOption() {
    val settings = LocalSettings.current

    SegmentedButtonWithTitle(
        title = stringResource(id = R.string.group_library_option),
        buttons = LibraryGrouping.entries.map { item ->
            ListItem(
                item = item,
                title = stringResource(
                    id = when (item) {
                        LibraryGrouping.NONE -> R.string.group_none
                        LibraryGrouping.AUTHOR -> R.string.group_author
                        LibraryGrouping.SERIES -> R.string.group_series
                    }
                ),
                selected = item == settings.libraryGrouping.value
            )
        },
        onClick = { item -> settings.libraryGrouping.update(item) }
    )
}
