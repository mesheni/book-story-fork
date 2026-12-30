/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.home

import androidx.annotation.StringRes
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.home.HomeBlock

@StringRes
fun HomeBlock.titleRes(): Int = when (this) {
    HomeBlock.CONTINUE_READING -> R.string.home_block_continue
    HomeBlock.RECENT_BOOKS -> R.string.home_block_recent
    HomeBlock.DAILY_GOAL -> R.string.home_block_goal
    HomeBlock.QUOTE -> R.string.home_block_quote
}

@StringRes
fun HomeBlock.descriptionRes(): Int = when (this) {
    HomeBlock.CONTINUE_READING -> R.string.home_block_continue_desc
    HomeBlock.RECENT_BOOKS -> R.string.home_block_recent_desc
    HomeBlock.DAILY_GOAL -> R.string.home_block_goal_desc
    HomeBlock.QUOTE -> R.string.home_block_quote_desc
}
