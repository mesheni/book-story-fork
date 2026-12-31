/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.acclorite.book_story.domain.model.speech.normalizeTtsSpeed
import ua.acclorite.book_story.domain.service.SpeechEngine
import ua.acclorite.book_story.domain.service.SpeechEngineError
import ua.acclorite.book_story.domain.service.SpeechEngineListener
import ua.acclorite.book_story.domain.service.SpeechEngineStatus
import ua.acclorite.book_story.domain.service.SpeechVoice
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSpeechEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : SpeechEngine {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow<SpeechEngineStatus>(SpeechEngineStatus.Initializing)
    override val status = _status.asStateFlow()

    private val _voices = MutableStateFlow<List<SpeechVoice>>(emptyList())
    override val voices = _voices.asStateFlow()

    private var tts: TextToSpeech? = null
    private var listener: SpeechEngineListener? = null
    private var initialized = false
    private var unavailable = false

    init {
        mainHandler.post { initialize() }
    }

    private fun initialize() {
        if (tts != null) return
        tts = TextToSpeech(context) { result ->
            val engine = tts
            if (result != TextToSpeech.SUCCESS || engine == null) {
                initialized = true
                unavailable = true
                _status.value = SpeechEngineStatus.Unavailable(SpeechEngineError.NO_ENGINE)
                return@TextToSpeech
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    utteranceId?.let { listener?.onStart(it) }
                }

                override fun onDone(utteranceId: String?) {
                    utteranceId?.let { listener?.onDone(it) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    utteranceId?.let { listener?.onError(it, TextToSpeech.ERROR) }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    utteranceId?.let { listener?.onError(it, errorCode) }
                }
            })

            val locale = Locale.getDefault()
            runCatching {
                if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
                    engine.setLanguage(locale)
                }
            }

            initialized = true
            refreshVoicesInternal()
            _status.value = if (_voices.value.isEmpty()) {
                SpeechEngineStatus.Unavailable(SpeechEngineError.NO_VOICES)
            } else {
                SpeechEngineStatus.Ready
            }
        }
    }

    override fun setListener(listener: SpeechEngineListener?) {
        this.listener = listener
    }

    override fun speak(utteranceId: String, text: String, rate: Float, voiceName: String): Boolean {
        if (!initialized || unavailable || _status.value !is SpeechEngineStatus.Ready) return false
        val normalizedRate = normalizeTtsSpeed(rate)
        mainHandler.post {
            val engine = tts ?: return@post
            if (voiceName.isNotBlank()) {
                val voice = runCatching {
                    engine.voices?.firstOrNull { it.name == voiceName }
                }.getOrNull()
                if (voice != null) runCatching { engine.voice = voice }
            } else {
                runCatching { engine.defaultVoice?.let { engine.voice = it } }
            }
            engine.setSpeechRate(normalizedRate)
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                listener?.onError(utteranceId, TextToSpeech.ERROR)
            }
        }
        return true
    }

    override fun stop() {
        mainHandler.post { runCatching { tts?.stop() } }
    }

    override fun refreshVoices() {
        mainHandler.post {
            if (unavailable || _status.value is SpeechEngineStatus.Unavailable) {
                // Retry after the user installs/enables a voice in system settings.
                runCatching { tts?.shutdown() }
                tts = null
                initialized = false
                unavailable = false
                _voices.value = emptyList()
                _status.value = SpeechEngineStatus.Initializing
                initialize()
                return@post
            }
            if (!initialized) return@post
            refreshVoicesInternal()
            if (_status.value is SpeechEngineStatus.Ready && _voices.value.isEmpty()) {
                _status.value = SpeechEngineStatus.Unavailable(SpeechEngineError.NO_VOICES)
            }
        }
    }

    override fun shutdown() {
        mainHandler.post {
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            tts = null
            initialized = false
            unavailable = false
            _voices.value = emptyList()
            _status.value = SpeechEngineStatus.Initializing
        }
    }

    private fun refreshVoicesInternal() {
        val engine = tts ?: return
        val defaultLocale = Locale.getDefault()
        val mapped = runCatching { engine.voices }.getOrNull().orEmpty()
            .mapNotNull { voice -> voice.toSpeechVoice() }
            .sortedWith(
                compareBy<SpeechVoice> { it.requiresNetwork }
                    .thenByDescending { it.localeTag == defaultLocale.toLanguageTag() }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
            )
        _voices.value = mapped
    }

    private fun Voice.toSpeechVoice(): SpeechVoice? {
        val voiceName = name ?: return null
        val locale = locale ?: return null
        val localeLabel = locale.getDisplayName(locale)
            .replaceFirstChar { it.titlecase(locale) }
        return SpeechVoice(
            name = voiceName,
            displayName = "$localeLabel · $voiceName",
            localeTag = locale.toLanguageTag(),
            requiresNetwork = isNetworkConnectionRequired
        )
    }
}
