/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import ua.acclorite.book_story.domain.service.SpeechAudioFocus
import ua.acclorite.book_story.domain.service.SpeechAudioFocusChange
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSpeechAudioFocus @Inject constructor(
    @ApplicationContext context: Context
) : SpeechAudioFocus {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var request: AudioFocusRequest? = null
    private var onFocusChange: ((SpeechAudioFocusChange) -> Unit)? = null

    override fun request(onChange: (SpeechAudioFocusChange) -> Unit): Boolean {
        val manager = audioManager ?: return false
        onFocusChange = onChange
        if (request == null) {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(true)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { change ->
                    val mapped = when (change) {
                        AudioManager.AUDIOFOCUS_LOSS -> SpeechAudioFocusChange.LOSS
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> SpeechAudioFocusChange.LOSS_TRANSIENT
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> SpeechAudioFocusChange.CAN_DUCK
                        AudioManager.AUDIOFOCUS_GAIN -> SpeechAudioFocusChange.GAIN
                        else -> return@setOnAudioFocusChangeListener
                    }
                    mainHandler.post { onFocusChange?.invoke(mapped) }
                }
                .build()
        }
        val result = runCatching { manager.requestAudioFocus(request!!) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    override fun abandon() {
        val current = request ?: return
        runCatching { audioManager?.abandonAudioFocusRequest(current) }
    }
}
