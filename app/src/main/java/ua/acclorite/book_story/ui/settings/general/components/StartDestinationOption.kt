/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.general.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.presentation.main.StartDestination
import ua.acclorite.book_story.ui.common.components.settings.SegmentedButtonWithTitle
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.common.model.ListItem

@Composable
fun StartDestinationOption() {
    val settings = LocalSettings.current

    SegmentedButtonWithTitle(
        title = stringResource(id = R.string.start_destination_option),
        buttons = StartDestination.entries.map { item ->
            ListItem(
                item = item,
                title = stringResource(
                    id = when (item) {
                        StartDestination.HOME -> R.string.start_destination_home
                        StartDestination.LIBRARY -> R.string.start_destination_library
                        StartDestination.LAST_BOOK -> R.string.start_destination_last_book
                    }
                ),
                selected = item == settings.startDestination.value
            )
        },
        onClick = { item -> settings.startDestination.update(item) }
    )
}
