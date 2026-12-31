/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ua.acclorite.book_story.data.di.ListeningSessionTracker
import ua.acclorite.book_story.data.di.SpeechPlaybackScope
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.speech.SleepTimerState
import ua.acclorite.book_story.domain.model.speech.SpeechError
import ua.acclorite.book_story.domain.model.speech.SpeechPlaybackState
import ua.acclorite.book_story.domain.model.speech.SpeechSegment
import ua.acclorite.book_story.domain.model.speech.nextChapterSegmentIndex
import ua.acclorite.book_story.domain.model.speech.normalizeTtsSpeed
import ua.acclorite.book_story.domain.model.speech.speechProgress
import ua.acclorite.book_story.domain.model.statistics.ReadingActivity
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.service.ReadingSessionTracker
import ua.acclorite.book_story.domain.service.SpeechEngine
import ua.acclorite.book_story.domain.service.SpeechEngineError
import ua.acclorite.book_story.domain.service.SpeechEngineListener
import ua.acclorite.book_story.domain.service.SpeechEngineStatus
import ua.acclorite.book_story.domain.service.SpeechPlaybackHost
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.library.LibraryScreen
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the speech queue, timer and persistence. All player actions (reader UI,
 * notification and media session) go through this singleton.
 */
@Singleton
class SpeechPlaybackController @Inject constructor(
    private val engine: SpeechEngine,
    private val bookRepository: BookRepository,
    @ListeningSessionTracker private val listeningTracker: ReadingSessionTracker,
    @SpeechPlaybackScope private val scope: CoroutineScope,
    private val host: SpeechPlaybackHost
) : SpeechEngineListener {

    internal var persistDebounceMillis: Long = 500L

    private val _state = MutableStateFlow(SpeechPlaybackState())
    val state = _state.asStateFlow()

    private var segments: List<SpeechSegment> = emptyList()
    private var totalItems: Int = 0
    private var currentIndex: Int = -1
    private var currentBook: Book? = null
    private var statisticsEnabled: Boolean = true

    private var activeUtterance: String = ""
    private var utteranceCounter: Long = 0L
    private var pendingStart: Boolean = false
    private var hostActive: Boolean = false

    private var persistenceJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var heartbeatJob: Job? = null

    init {
        engine.setListener(this)
        scope.launch {
            engine.status.collect { status ->
                when (status) {
                    SpeechEngineStatus.Ready -> {
                        if (pendingStart && _state.value.isPlaying) {
                            pendingStart = false
                            speakCurrent()
                        }
                    }

                    is SpeechEngineStatus.Unavailable -> {
                        val current = _state.value
                        if ((current.isPlaying || current.isPreparing) && current.bookId != null) {
                            fail(current.bookId, current.bookTitle, status.error.toSpeechError())
                        }
                    }

                    SpeechEngineStatus.Initializing -> Unit
                }
            }
        }
        scope.launch {
            engine.voices.collect { voices ->
                _state.update { it.copy(voices = voices) }
            }
        }
    }

    fun refreshEngine() {
        engine.refreshVoices()
    }

    fun setPreparing(book: Book, speed: Float, voiceName: String) {
        val current = _state.value
        val previousSegment = segments.getOrNull(currentIndex)
        val previousTotal = totalItems
        flushBookPosition(current.bookId, previousSegment, previousTotal)
        stopInternal()
        _state.value = SpeechPlaybackState(
            bookId = book.id,
            bookTitle = book.title,
            bookAuthor = book.author.getAsString().orEmpty(),
            isPreparing = true,
            speed = normalizeTtsSpeed(speed),
            voiceName = voiceName,
            voices = engine.voices.value
        )
        host.stop()
    }

    fun play(
        book: Book,
        segments: List<SpeechSegment>,
        startSegmentIndex: Int,
        totalItems: Int,
        speed: Float,
        voiceName: String,
        statisticsEnabled: Boolean
    ) {
        if (segments.isEmpty()) {
            fail(book.id, book.title, SpeechError.NO_TEXT)
            return
        }
        val start = startSegmentIndex.coerceIn(0, segments.lastIndex)
        val previous = _state.value
        val previousSegment = this.segments.getOrNull(currentIndex)
        val previousTotal = this.totalItems
        val pendingTimer = if (previous.bookId == null) previous.sleepTimer else SleepTimerState.Off
        flushBookPosition(previous.bookId, previousSegment, previousTotal)
        stopInternal()

        this.segments = segments
        this.totalItems = totalItems.coerceAtLeast(1)
        this.currentIndex = start
        this.currentBook = book
        this.statisticsEnabled = statisticsEnabled
        val first = segments[start]
        _state.value = SpeechPlaybackState(
            bookId = book.id,
            bookTitle = book.title,
            bookAuthor = book.author.getAsString().orEmpty(),
            chapterTitle = first.chapterTitle,
            isPlaying = true,
            isPreparing = false,
            currentSegment = first,
            segmentIndex = start,
            totalItems = this.totalItems,
            speed = normalizeTtsSpeed(speed),
            voiceName = voiceName,
            sleepTimer = pendingTimer,
            error = null,
            voices = engine.voices.value,
            hasChapters = segments.any { it.chapterIndex != null }
        )
        if (!host.start()) {
            fail(book.id, book.title, SpeechError.SPEAK_FAILED)
            return
        }
        hostActive = true
        beginListeningSession(book, startNew = true)
        speakCurrent()
        startHeartbeat()
        resumeSleepTimerIfNeeded()
    }

    fun fail(bookId: Int, bookTitle: String, error: SpeechError) {
        val current = _state.value
        val previousSegment = segments.getOrNull(currentIndex)
        val previousTotal = totalItems
        flushBookPosition(current.bookId, previousSegment, previousTotal)
        stopInternal()
        _state.value = SpeechPlaybackState(
            bookId = bookId,
            bookTitle = bookTitle,
            error = error,
            speed = current.speed,
            voiceName = current.voiceName,
            voices = engine.voices.value
        )
        host.stop()
    }

    fun clearError() {
        val state = _state.value
        if (state.error != null && !state.isPlaying) {
            _state.value = SpeechPlaybackState(
                speed = state.speed,
                voiceName = state.voiceName,
                voices = engine.voices.value
            )
        }
    }

    fun toggle() {
        val state = _state.value
        if (state.bookId == null || state.error != null) return
        if (state.isPlaying || state.isPreparing) pause() else resume()
    }

    fun pause() {
        val state = _state.value
        if (!state.isPlaying && !state.isPreparing) return
        activeUtterance = ""
        pendingStart = false
        engine.stop()
        cancelSleepTimerJob()
        heartbeatJob?.cancel()
        heartbeatJob = null
        _state.update { it.copy(isPlaying = false, isPreparing = false) }
        flushBookPosition(state.bookId, segments.getOrNull(currentIndex), totalItems)
        scope.launch { listeningTracker.setForeground(false) }
    }

    fun resume() {
        val state = _state.value
        if (state.bookId == null || state.isPlaying || state.isPreparing) return
        if (segments.isEmpty() || currentIndex !in segments.indices) return
        if (!hostActive) {
            if (!host.start()) {
                _state.update { it.copy(isPlaying = false, isPreparing = false, error = SpeechError.SPEAK_FAILED) }
                return
            }
            hostActive = true
        }
        _state.update { it.copy(isPlaying = true, error = null) }
        currentBook?.let { beginListeningSession(it, startNew = false) }
        speakCurrent()
        startHeartbeat()
        resumeSleepTimerIfNeeded()
    }

    fun stop() {
        val state = _state.value
        flushBookPosition(state.bookId, segments.getOrNull(currentIndex), totalItems)
        stopInternal()
        _state.value = SpeechPlaybackState(
            speed = state.speed,
            voiceName = state.voiceName,
            voices = engine.voices.value
        )
        host.stop()
    }

    fun nextChapter() = jumpChapter(forward = true)

    fun previousChapter() = jumpChapter(forward = false)

    private fun jumpChapter(forward: Boolean) {
        val state = _state.value
        if (state.bookId == null || state.error != null) return
        val target = nextChapterSegmentIndex(segments, currentIndex, forward) ?: return
        currentIndex = target
        val segment = segments[target]
        if (state.isPlaying || state.isPreparing) {
            engine.stop()
            activeUtterance = ""
            pendingStart = false
            if (!state.isPlaying) {
                _state.update { it.copy(isPlaying = true, isPreparing = false) }
            }
            speakCurrent()
        } else {
            _state.update {
                it.copy(
                    currentSegment = segment,
                    segmentIndex = target,
                    chapterTitle = segment.chapterTitle
                )
            }
            flushBookPosition(state.bookId, segment, totalItems)
        }
    }

    fun setSpeed(speed: Float) {
        val normalized = normalizeTtsSpeed(speed)
        _state.update { it.copy(speed = normalized) }
        restartCurrentSegmentIfActive()
    }

    fun setVoice(voiceName: String) {
        _state.update { it.copy(voiceName = voiceName) }
        restartCurrentSegmentIfActive()
    }

    private fun restartCurrentSegmentIfActive() {
        val state = _state.value
        if (segments.isEmpty()) return
        if (!state.isPlaying && !state.isPreparing) return
        engine.stop()
        activeUtterance = ""
        pendingStart = false
        speakCurrent()
    }

    fun setSleepTimer(timer: SleepTimerState) {
        cancelSleepTimerJob()
        when (timer) {
            SleepTimerState.Off -> {
                _state.update { it.copy(sleepTimer = SleepTimerState.Off) }
            }

            SleepTimerState.EndOfChapter -> {
                _state.update { it.copy(sleepTimer = SleepTimerState.EndOfChapter) }
            }

            is SleepTimerState.Timed -> scheduleSleepTimer(timer.remainingMillis)
        }
    }

    private fun scheduleSleepTimer(remainingMillis: Long) {
        if (remainingMillis <= 0L) {
            _state.update { it.copy(sleepTimer = SleepTimerState.Off) }
            if (_state.value.isPlaying || _state.value.isPreparing) pause()
            return
        }
        _state.update { it.copy(sleepTimer = SleepTimerState.Timed(remainingMillis)) }
        sleepTimerJob = scope.launch {
            var remaining = remainingMillis
            while (remaining > 0L) {
                val step = remaining.coerceAtMost(1_000L)
                delay(step)
                remaining -= step
                if (_state.value.sleepTimer !is SleepTimerState.Timed) return@launch
                _state.update { it.copy(sleepTimer = SleepTimerState.Timed(remaining)) }
            }
            sleepTimerJob = null
            _state.update { it.copy(sleepTimer = SleepTimerState.Off) }
            if (_state.value.isPlaying || _state.value.isPreparing) pause()
        }
    }

    private fun resumeSleepTimerIfNeeded() {
        when (val timer = _state.value.sleepTimer) {
            SleepTimerState.Off, SleepTimerState.EndOfChapter -> Unit
            is SleepTimerState.Timed -> scheduleSleepTimer(timer.remainingMillis)
        }
    }

    override fun onStart(utteranceId: String) {
        scope.launch {
            if (utteranceId != activeUtterance || !_state.value.isPlaying) return@launch
            listeningTracker.activity(currentProgress())
        }
    }

    override fun onDone(utteranceId: String) {
        scope.launch {
            if (utteranceId != activeUtterance || !_state.value.isPlaying) return@launch
            activeUtterance = ""
            val next = currentIndex + 1
            if (next !in segments.indices) {
                stop()
                return@launch
            }
            val current = segments.getOrNull(currentIndex)
            val nextSegment = segments[next]
            if (
                _state.value.sleepTimer is SleepTimerState.EndOfChapter &&
                nextSegment.chapterIndex != current?.chapterIndex
            ) {
                currentIndex = next
                _state.update {
                    it.copy(
                        currentSegment = nextSegment,
                        segmentIndex = next,
                        chapterTitle = nextSegment.chapterTitle,
                        sleepTimer = SleepTimerState.Off
                    )
                }
                pause()
                return@launch
            }
            currentIndex = next
            speakCurrent()
        }
    }

    override fun onError(utteranceId: String, errorCode: Int) {
        scope.launch {
            if (utteranceId != activeUtterance || !_state.value.isPlaying) return@launch
            activeUtterance = ""
            val state = _state.value
            fail(state.bookId ?: return@launch, state.bookTitle, SpeechError.SPEAK_FAILED)
        }
    }

    private fun speakCurrent() {
        val segment = segments.getOrNull(currentIndex)
        if (segment == null) {
            stop()
            return
        }
        utteranceCounter++
        val utteranceId = "tts-$utteranceCounter"
        activeUtterance = utteranceId
        val state = _state.value
        _state.update {
            it.copy(
                currentSegment = segment,
                segmentIndex = currentIndex,
                chapterTitle = segment.chapterTitle,
                isPreparing = false
            )
        }
        scheduleBookPositionPersist(state.bookId, segment, totalItems)
        val accepted = engine.speak(utteranceId, segment.text, state.speed, state.voiceName)
        if (!accepted) {
            when (val status = engine.status.value) {
                is SpeechEngineStatus.Initializing -> {
                    pendingStart = true
                    _state.update { it.copy(isPreparing = true) }
                }

                is SpeechEngineStatus.Unavailable -> fail(
                    state.bookId ?: return,
                    state.bookTitle,
                    status.error.toSpeechError()
                )

                SpeechEngineStatus.Ready -> fail(
                    state.bookId ?: return,
                    state.bookTitle,
                    SpeechError.SPEAK_FAILED
                )
            }
        } else {
            pendingStart = false
        }
    }

    private fun stopInternal() {
        hostActive = false
        activeUtterance = ""
        pendingStart = false
        cancelSleepTimerJob()
        heartbeatJob?.cancel()
        heartbeatJob = null
        persistenceJob?.cancel()
        persistenceJob = null
        engine.stop()
        scope.launch { listeningTracker.stopReader() }
        segments = emptyList()
        totalItems = 0
        currentIndex = -1
        currentBook = null
        statisticsEnabled = true
    }

    private fun beginListeningSession(book: Book, startNew: Boolean) {
        scope.launch {
            if (startNew) {
                listeningTracker.startReader(
                    book = book,
                    format = bookFormat(book),
                    enabled = statisticsEnabled,
                    activity = ReadingActivity.LISTENING
                )
            }
            listeningTracker.setForeground(true)
            listeningTracker.activity(currentProgress())
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(30_000L)
                if (_state.value.isPlaying) {
                    listeningTracker.activity(currentProgress())
                }
            }
        }
    }

    private fun currentProgress(): Float {
        val segment = segments.getOrNull(currentIndex) ?: return 0f
        return speechProgress(segment.itemIndex, totalItems)
    }

    private fun bookFormat(book: Book): String =
        book.filePath.substringAfterLast('.', "unknown").uppercase()

    private fun scheduleBookPositionPersist(
        bookId: Int?,
        segment: SpeechSegment?,
        totalItems: Int
    ) {
        if (bookId == null || segment == null) return
        persistenceJob?.cancel()
        persistenceJob = scope.launch {
            if (persistDebounceMillis > 0L) delay(persistDebounceMillis)
            persistBookPosition(bookId, segment, totalItems)
        }
    }

    private fun flushBookPosition(bookId: Int?, segment: SpeechSegment?, totalItems: Int) {
        if (bookId == null || segment == null) return
        persistenceJob?.cancel()
        persistenceJob = null
        scope.launch { persistBookPosition(bookId, segment, totalItems) }
    }

    private suspend fun persistBookPosition(
        bookId: Int,
        segment: SpeechSegment,
        totalItems: Int
    ) {
        val book = bookRepository.getBook(bookId).getOrNull() ?: return
        val progress = speechProgress(segment.itemIndex, totalItems)
        val updated = if (segment.pageIndex != null) {
            book.copy(pdfPage = segment.pageIndex, pdfProgress = progress)
        } else {
            book.copy(scrollIndex = segment.itemIndex, scrollOffset = 0, progress = progress)
        }
        if (updated != book) {
            bookRepository.updateBook(updated)
            runCatching { LibraryScreen.refreshListChannel.trySend(0) }
            runCatching { HistoryScreen.refreshListChannel.trySend(0) }
        }
    }

    private fun cancelSleepTimerJob() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
    }

    private fun SpeechEngineError.toSpeechError(): SpeechError = when (this) {
        SpeechEngineError.NO_ENGINE -> SpeechError.NO_ENGINE
        SpeechEngineError.NO_VOICES -> SpeechError.NO_VOICES
        SpeechEngineError.SPEAK_FAILED -> SpeechError.SPEAK_FAILED
    }
}
