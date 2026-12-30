/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ua.acclorite.book_story.R
import ua.acclorite.book_story.ui.common.helpers.LocalActivity
import ua.acclorite.book_story.ui.common.helpers.showToast

@Composable
fun HomeBackHandler(doublePressExit: Boolean) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var shouldExit = rememberSaveable { false }

    BackHandler {
        if (shouldExit || !doublePressExit) {
            activity.finish()
            return@BackHandler
        }
        activity.getString(R.string.press_again_toast)
            .showToast(context = activity, longToast = false)
        shouldExit = true
        scope.launch {
            delay(1500)
            shouldExit = false
        }
    }
}
