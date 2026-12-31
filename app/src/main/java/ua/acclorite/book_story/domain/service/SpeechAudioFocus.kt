/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.service

enum class SpeechAudioFocusChange {
    LOSS,
    LOSS_TRANSIENT,
    CAN_DUCK,
    GAIN
}

/** Owns media audio focus for speech playback. */
interface SpeechAudioFocus {
    /** Requests audio focus; returns false when the system rejected the request. */
    fun request(onChange: (SpeechAudioFocusChange) -> Unit): Boolean
    fun abandon()
}
