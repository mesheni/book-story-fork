/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.general.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.statistics.DailyReadingGoalController
import ua.acclorite.book_story.ui.common.components.settings.SliderWithTitle
import ua.acclorite.book_story.ui.common.components.settings.SwitchWithTitle
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.theme.ExpandingTransition

@Composable
fun DailyReadingGoalOption() {
    val settings = LocalSettings.current
    val controller = remember(settings) { DailyReadingGoalController(settings) }
    val goalMinutes = settings.dailyReadingGoalMinutes.value

    SwitchWithTitle(
        selected = goalMinutes > 0,
        title = stringResource(R.string.daily_reading_goal),
        description = stringResource(R.string.daily_reading_goal_desc),
        onClick = { controller.setGoalEnabled(goalMinutes == 0) }
    )
    ExpandingTransition(visible = goalMinutes > 0) {
        SliderWithTitle(
            value = goalMinutes to stringResource(R.string.daily_reading_goal_unit),
            fromValue = 5,
            toValue = 240,
            title = stringResource(R.string.daily_reading_goal_minutes),
            onValueChange = { minutes -> controller.setGoalMinutes(minutes) }
        )
    }
}
