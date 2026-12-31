/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

import ua.acclorite.book_story.domain.service.SpeechVoice

enum class SpeechError {
    NO_ENGINE,
    NO_VOICES,
    NO_TEXT,
    NO_PDF_TEXT,
    SPEAK_FAILED,
    AUDIO_FOCUS_DENIED
}

data class SpeechPlaybackState(
    val bookId: Int? = null,
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val chapterTitle: String? = null,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val currentSegment: SpeechSegment? = null,
    val segmentIndex: Int = -1,
    val totalItems: Int = 0,
    val speed: Float = DEFAULT_TTS_SPEED,
    val voiceName: String = "",
    val sleepTimer: SleepTimerState = SleepTimerState.Off,
    val error: SpeechError? = null,
    val voices: List<SpeechVoice> = emptyList(),
    val hasChapters: Boolean = false
) {
    val isActive: Boolean get() = bookId != null && error == null
}
