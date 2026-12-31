/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.service

import kotlinx.coroutines.flow.StateFlow

data class SpeechVoice(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val requiresNetwork: Boolean
)

enum class SpeechEngineError {
    NO_ENGINE,
    NO_VOICES,
    SPEAK_FAILED
}

sealed interface SpeechEngineStatus {
    data object Initializing : SpeechEngineStatus
    data object Ready : SpeechEngineStatus
    data class Unavailable(val error: SpeechEngineError) : SpeechEngineStatus
}

interface SpeechEngineListener {
    fun onStart(utteranceId: String) {}
    fun onDone(utteranceId: String) {}
    fun onError(utteranceId: String, errorCode: Int) {}
}

interface SpeechEngine {
    val status: StateFlow<SpeechEngineStatus>
    val voices: StateFlow<List<SpeechVoice>>

    fun setListener(listener: SpeechEngineListener?)

    /** Returns false when the engine is not ready; failures are reported via [SpeechEngineListener.onError]. */
    fun speak(utteranceId: String, text: String, rate: Float, voiceName: String): Boolean

    fun stop()

    fun refreshVoices()

    fun shutdown()
}
