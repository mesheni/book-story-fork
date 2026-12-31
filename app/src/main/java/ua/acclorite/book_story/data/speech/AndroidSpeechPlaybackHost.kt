/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.speech

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import ua.acclorite.book_story.domain.service.SpeechPlaybackHost
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSpeechPlaybackHost @Inject constructor(
    @ApplicationContext private val context: Context
) : SpeechPlaybackHost {

    override fun start(): Boolean {
        val intent = Intent(context, SpeechPlaybackService::class.java)
            .setAction(SpeechPlaybackService.ACTION_START)
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)
    }

    override fun stop() {
        runCatching {
            context.stopService(Intent(context, SpeechPlaybackService::class.java))
        }
    }
}
