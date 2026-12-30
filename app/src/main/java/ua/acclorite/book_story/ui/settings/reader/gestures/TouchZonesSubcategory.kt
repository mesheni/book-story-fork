/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

@file:Suppress("FunctionName")

package ua.acclorite.book_story.ui.settings.reader.gestures

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.reader.TouchZoneAction
import ua.acclorite.book_story.data.settings.model.Setting
import ua.acclorite.book_story.ui.common.components.common.StyledText
import ua.acclorite.book_story.ui.common.components.settings.ChipsWithTitle
import ua.acclorite.book_story.ui.common.components.settings.SwitchWithTitle
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.common.model.ListItem
import ua.acclorite.book_story.ui.settings.components.SettingsSubcategory
import ua.acclorite.book_story.ui.settings.components.SettingsSubcategoryTitle

fun LazyListScope.TouchZonesSubcategory(
    titleColor: @Composable () -> Color = { MaterialTheme.colorScheme.primary },
    title: @Composable () -> String = { stringResource(id = R.string.touch_zones_option) },
    showTitle: Boolean = true,
    showDivider: Boolean = true
) {
    SettingsSubcategory(
        titleColor = titleColor,
        title = title,
        showTitle = showTitle,
        showDivider = showDivider
    ) {
        item {
            val settings = LocalSettings.current
            SwitchWithTitle(
                selected = settings.readerTouchZonesEnabled.value,
                title = stringResource(id = R.string.touch_zones_enabled_option),
                description = stringResource(id = R.string.touch_zones_enabled_option_desc),
                onClick = {
                    settings.readerTouchZonesEnabled.update(!settings.readerTouchZonesEnabled.lastValue)
                }
            )
        }

        item {
            val settings = LocalSettings.current
            TouchZoneOption(
                title = stringResource(id = R.string.touch_zone_left),
                selectedAction = settings.touchZoneLeft.value,
                setting = settings.touchZoneLeft
            )
        }

        item {
            val settings = LocalSettings.current
            TouchZoneOption(
                title = stringResource(id = R.string.touch_zone_center),
                selectedAction = settings.touchZoneCenter.value,
                setting = settings.touchZoneCenter
            )
        }

        item {
            val settings = LocalSettings.current
            TouchZoneOption(
                title = stringResource(id = R.string.touch_zone_right),
                selectedAction = settings.touchZoneRight.value,
                setting = settings.touchZoneRight
            )
        }

        item {
            val settings = LocalSettings.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                SettingsSubcategoryTitle(
                    title = stringResource(id = R.string.reset_gestures_option),
                    padding = 0.dp
                )
                StyledText(
                    text = stringResource(id = R.string.reset_gestures_option_desc),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                TextButton(onClick = { settings.resetReaderGestures() }) {
                    StyledText(text = stringResource(id = R.string.reset_gestures_action))
                }
            }
        }
    }
}

@Composable
private fun TouchZoneOption(
    title: String,
    selectedAction: TouchZoneAction,
    setting: Setting<TouchZoneAction, String>
) {
    ChipsWithTitle(
        title = title,
        chips = TouchZoneAction.entries.map { item ->
            ListItem(
                item = item,
                title = stringResource(
                    id = when (item) {
                        TouchZoneAction.MENU -> R.string.touch_action_menu
                        TouchZoneAction.PREVIOUS -> R.string.touch_action_previous
                        TouchZoneAction.NEXT -> R.string.touch_action_next
                        TouchZoneAction.NONE -> R.string.touch_action_none
                    }
                ),
                selected = item == selectedAction
            )
        },
        onClick = { item -> setting.update(item) }
    )
}
