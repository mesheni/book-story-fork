/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.service

/** Starts/stops the foreground playback host that owns the notification and media session. */
interface SpeechPlaybackHost {
    /** Returns false when the system refused to start the foreground service. */
    fun start(): Boolean
    fun stop()
}
