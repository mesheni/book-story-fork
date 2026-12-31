/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.file.File as BookFile
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.speech.SleepTimerState
import ua.acclorite.book_story.domain.model.speech.SpeechError
import ua.acclorite.book_story.domain.model.speech.SpeechSegment
import ua.acclorite.book_story.domain.model.speech.speechProgress
import ua.acclorite.book_story.domain.model.statistics.ReadingActivity
import ua.acclorite.book_story.domain.model.statistics.ReadingSession
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import ua.acclorite.book_story.domain.service.ReadingClock
import ua.acclorite.book_story.domain.service.ReadingSessionTracker
import ua.acclorite.book_story.domain.service.SpeechAudioFocus
import ua.acclorite.book_story.domain.service.SpeechAudioFocusChange
import ua.acclorite.book_story.domain.service.SpeechEngine
import ua.acclorite.book_story.domain.service.SpeechEngineError
import ua.acclorite.book_story.domain.service.SpeechEngineListener
import ua.acclorite.book_story.domain.service.SpeechEngineStatus
import ua.acclorite.book_story.domain.service.SpeechPlaybackHost
import ua.acclorite.book_story.domain.service.SpeechVoice
import java.time.ZoneId

class SpeechPlaybackControllerTest {

    private class FakeEngine : SpeechEngine {
        val statusFlow = MutableStateFlow<SpeechEngineStatus>(SpeechEngineStatus.Ready)
        val voicesFlow = MutableStateFlow(
            listOf(SpeechVoice("v1", "Voice 1", "ru-RU", false))
        )
        override val status: StateFlow<SpeechEngineStatus> = statusFlow
        override val voices: StateFlow<List<SpeechVoice>> = voicesFlow
        var engineListener: SpeechEngineListener? = null
        val spoken = mutableListOf<Spoken>()
        var stopCount = 0

        data class Spoken(val id: String, val text: String, val rate: Float, val voice: String)

        override fun setListener(listener: SpeechEngineListener?) {
            this.engineListener = listener
        }

        override fun speak(utteranceId: String, text: String, rate: Float, voiceName: String): Boolean {
            if (statusFlow.value !is SpeechEngineStatus.Ready) return false
            spoken += Spoken(utteranceId, text, rate, voiceName)
            return true
        }

        override fun stop() {
            stopCount++
        }

        override fun refreshVoices() = Unit
        override fun shutdown() = Unit

        fun startCurrent() {
            engineListener?.onStart(spoken.last().id)
        }

        fun completeCurrent() {
            engineListener?.onDone(spoken.last().id)
        }

        fun failCurrent() {
            engineListener?.onError(spoken.last().id, -1)
        }
    }

    private class FakeHost : SpeechPlaybackHost {
        var starts = 0
        var stops = 0
        var startResult = true
        override fun start(): Boolean {
            starts++
            return startResult
        }

        override fun stop() {
            stops++
        }
    }

    private class FakeAudioFocus : SpeechAudioFocus {
        var requestCount = 0
        var abandonCount = 0
        var grant = true
        var onChange: ((SpeechAudioFocusChange) -> Unit)? = null

        override fun request(onChange: (SpeechAudioFocusChange) -> Unit): Boolean {
            requestCount++
            this.onChange = onChange
            return grant
        }

        override fun abandon() {
            abandonCount++
        }

        fun change(change: SpeechAudioFocusChange) {
            onChange?.invoke(change)
        }
    }

    private class FakeBookRepository(books: List<Book>) : BookRepository {
        val stored = books.associateBy { it.id }.toMutableMap()

        override suspend fun searchBooks(query: String): Result<List<Book>> =
            Result.success(stored.values.toList())

        override suspend fun getBook(bookId: Int): Result<Book> =
            stored[bookId]?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("missing book"))

        override suspend fun getBooksBySourceUri(sourceUri: String): Result<List<Book>> =
            Result.success(emptyList())

        override suspend fun getBookByContentHash(contentHash: String): Result<Book> =
            Result.failure(IllegalStateException("missing book"))

        override suspend fun getText(
            bookId: Int,
            onProgress: (Float) -> Unit
        ): Result<List<ReaderText>> = Result.success(emptyList())

        override suspend fun getFileFromBook(bookId: Int): Result<BookFile> =
            Result.failure(IllegalStateException("missing file"))

        override suspend fun addBook(book: Book): Result<Unit> {
            stored[book.id] = book
            return Result.success(Unit)
        }

        override suspend fun updateBook(book: Book): Result<Unit> {
            stored[book.id] = book
            return Result.success(Unit)
        }

        override suspend fun deleteBook(book: Book): Result<Unit> {
            stored.remove(book.id)
            return Result.success(Unit)
        }

        override suspend fun getDefaultCover(book: Book): Result<android.graphics.Bitmap?> =
            Result.success(null)
    }

    private class FakeClock(var nowElapsed: Long = 0L, var nowWall: Long = 0L) : ReadingClock {
        override fun elapsedRealtime(): Long = nowElapsed
        override fun currentTimeMillis(): Long = nowWall
        override fun zoneId(): ZoneId = ZoneId.of("UTC")
        fun advance(millis: Long) {
            nowElapsed += millis
            nowWall += millis
        }
    }

    private class FakeStatisticsRepository : ReadingStatisticsRepository {
        val saved = linkedMapOf<Pair<String, Long>, ReadingSession>()
        override suspend fun save(session: ReadingSession) {
            saved[session.sessionId to session.dayEpoch] = session
        }

        override suspend fun getAll(): List<ReadingSession> = saved.values.toList()
        override suspend fun getBetween(fromDay: Long, toDay: Long): List<ReadingSession> =
            saved.values.filter { it.dayEpoch in fromDay..toDay }

        override suspend fun clear() {
            saved.clear()
        }
    }

    private class TestEnvironment(
        val engine: FakeEngine = FakeEngine(),
        val host: FakeHost = FakeHost(),
        val audioFocus: FakeAudioFocus = FakeAudioFocus(),
        val repository: FakeBookRepository = FakeBookRepository(listOf(book())),
        val statistics: FakeStatisticsRepository = FakeStatisticsRepository(),
        val clock: FakeClock = FakeClock(),
        val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    ) {
        val tracker = ReadingSessionTracker(statistics, clock, scope)
        val controller = SpeechPlaybackController(
            engine = engine,
            bookRepository = repository,
            listeningTracker = tracker,
            scope = scope,
            host = host,
            audioFocus = audioFocus
        ).also {
            it.persistDebounceMillis = 0L
            it.hostStopDelayMillis = 0L
        }
    }

    private fun segment(
        text: String,
        itemIndex: Int,
        chapterIndex: Int?,
        chapterTitle: String? = chapterIndex?.let { "Глава $it" },
        pageIndex: Int? = null
    ) = SpeechSegment(text, itemIndex, 0, text.length, chapterIndex, chapterTitle, pageIndex)

    private fun segments() = listOf(
        segment("Первое.", 1, 0, "Глава 1"),
        segment("Второе.", 2, 0, "Глава 1"),
        segment("Третье.", 4, 3, "Глава 2")
    )

    @Test
    fun playStartsAtSelectedSegmentAndAdvancesOnDone() {
        val env = TestEnvironment()
        val book = book()
        val segments = segments()

        env.controller.play(book, segments, startSegmentIndex = 1, totalItems = 5, speed = 1.25f, voiceName = "v1", statisticsEnabled = true)

        assertEquals(1, env.host.starts)
        assertEquals(1, env.engine.spoken.size)
        assertEquals("Второе.", env.engine.spoken[0].text)
        assertEquals(1.25f, env.engine.spoken[0].rate, 0.0001f)
        val playing = env.controller.state.value
        assertTrue(playing.isPlaying)
        assertEquals(1, playing.bookId)
        assertEquals("Второе.", playing.currentSegment?.text)
        assertEquals("Глава 1", playing.chapterTitle)
        assertTrue(playing.hasChapters)

        env.engine.completeCurrent()
        assertEquals(2, env.engine.spoken.size)
        assertEquals("Третье.", env.engine.spoken[1].text)
        assertEquals("Глава 2", env.controller.state.value.chapterTitle)

        env.engine.completeCurrent()
        assertFalse(env.controller.state.value.isPlaying)
        assertNull(env.controller.state.value.currentSegment)
        assertEquals(1, env.host.stops)
    }

    @Test
    fun pauseKeepsPositionAndStaleCallbacksAreIgnored() {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        env.engine.startCurrent()
        val staleId = env.engine.spoken.last().id

        env.controller.pause()

        assertFalse(env.controller.state.value.isPlaying)
        assertEquals("Первое.", env.controller.state.value.currentSegment?.text)
        assertEquals(0, env.host.stops)
        assertTrue(env.engine.stopCount >= 1)

        env.engine.engineListener?.onDone(staleId)
        env.engine.engineListener?.onStart(staleId)
        assertEquals(1, env.engine.spoken.size)
        assertFalse(env.controller.state.value.isPlaying)

        env.controller.resume()
        assertTrue(env.controller.state.value.isPlaying)
        assertEquals(2, env.engine.spoken.size)
        assertEquals("Первое.", env.engine.spoken.last().text)
        env.engine.completeCurrent()
        assertEquals("Второе.", env.controller.state.value.currentSegment?.text)
    }

    @Test
    fun chapterNavigationJumpsBetweenChapterStarts() {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        env.controller.nextChapter()
        assertEquals("Третье.", env.controller.state.value.currentSegment?.text)
        assertEquals("Третье.", env.engine.spoken.last().text)

        env.controller.nextChapter()
        assertEquals("Третье.", env.controller.state.value.currentSegment?.text)

        env.controller.previousChapter()
        assertEquals("Первое.", env.controller.state.value.currentSegment?.text)
        assertEquals("Первое.", env.engine.spoken.last().text)

        env.controller.previousChapter()
        assertEquals("Первое.", env.controller.state.value.currentSegment?.text)

        env.controller.pause()
        env.controller.nextChapter()
        assertEquals("Третье.", env.controller.state.value.currentSegment?.text)
        val spokenBeforeResume = env.engine.spoken.size
        env.controller.resume()
        assertEquals(spokenBeforeResume + 1, env.engine.spoken.size)
        assertEquals("Третье.", env.engine.spoken.last().text)
    }

    @Test
    fun endOfChapterSleepTimerPausesAtChapterBoundary() {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        env.controller.setSleepTimer(SleepTimerState.EndOfChapter)

        env.engine.completeCurrent()
        assertEquals("Второе.", env.engine.spoken.last().text)
        assertEquals(2, env.engine.spoken.size)

        env.engine.completeCurrent()
        assertFalse(env.controller.state.value.isPlaying)
        assertEquals(2, env.engine.spoken.size)
        assertEquals(SleepTimerState.Off, env.controller.state.value.sleepTimer)
        assertEquals("Третье.", env.controller.state.value.currentSegment?.text)

        env.controller.resume()
        assertEquals(3, env.engine.spoken.size)
        assertEquals("Третье.", env.engine.spoken.last().text)
    }

    @Test
    fun timedSleepTimerPausesPlayback() = runBlocking {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        env.controller.setSleepTimer(SleepTimerState.Timed(40L))
        assertTrue(env.controller.state.value.sleepTimer is SleepTimerState.Timed)

        withTimeout(1_000L) {
            while (env.controller.state.value.isPlaying) delay(10L)
        }
        assertFalse(env.controller.state.value.isPlaying)
        assertEquals(SleepTimerState.Off, env.controller.state.value.sleepTimer)
        assertEquals(1, env.engine.spoken.size)
    }

    @Test
    fun unavailableEngineReportsErrorAndStopsHost() {
        val engine = FakeEngine().apply {
            statusFlow.value = SpeechEngineStatus.Unavailable(SpeechEngineError.NO_ENGINE)
        }
        val env = TestEnvironment(engine = engine)

        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        assertEquals(SpeechError.NO_ENGINE, env.controller.state.value.error)
        assertFalse(env.controller.state.value.isPlaying)
        assertEquals(0, env.host.starts)
        assertTrue(env.host.stops >= 1)
        assertTrue(env.engine.spoken.isEmpty())
    }

    @Test
    fun waitsForInitializingEngineThenStartsSpeaking() {
        val engine = FakeEngine().apply {
            statusFlow.value = SpeechEngineStatus.Initializing
        }
        val env = TestEnvironment(engine = engine)

        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        assertTrue(env.controller.state.value.isPlaying)
        assertTrue(env.controller.state.value.isPreparing)
        assertTrue(env.engine.spoken.isEmpty())

        engine.statusFlow.value = SpeechEngineStatus.Ready

        assertEquals(1, env.engine.spoken.size)
        assertEquals("Первое.", env.engine.spoken.single().text)
        assertFalse(env.controller.state.value.isPreparing)
    }

    @Test
    fun recordsListeningSessionSeparately() {
        val env = TestEnvironment()
        val book = book()
        env.controller.play(book, segments(), 0, 5, 1f, "", statisticsEnabled = true)
        env.clock.advance(60_000L)
        env.engine.startCurrent()
        env.controller.pause()

        val session = env.statistics.saved.values.single()
        assertEquals(ReadingActivity.LISTENING, session.activity)
        assertEquals(book.id, session.bookId)
        assertEquals("EPUB", session.format)
        assertEquals(60_000L, session.durationMillis)
    }

    @Test
    fun speedChangeRestartsCurrentSegment() {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        env.controller.setSpeed(1.5f)

        assertEquals(1.5f, env.controller.state.value.speed, 0.0001f)
        assertEquals(2, env.engine.spoken.size)
        assertEquals("Первое.", env.engine.spoken.last().text)
        assertEquals(1.5f, env.engine.spoken.last().rate, 0.0001f)
    }

    @Test
    fun persistsTextAndPdfBookPositionsAsSegmentsAdvance() {
        val textBook = book()
        val repository = FakeBookRepository(listOf(textBook))
        val env = TestEnvironment(repository = repository)
        val segments = segments()

        env.controller.play(textBook, segments, 0, 5, 1f, "", statisticsEnabled = true)
        assertEquals(1, repository.stored.getValue(1).scrollIndex)
        assertEquals(speechProgress(1, 5), repository.stored.getValue(1).progress, 0.0001f)

        env.engine.completeCurrent()
        assertEquals(2, repository.stored.getValue(1).scrollIndex)
        assertEquals(speechProgress(2, 5), repository.stored.getValue(1).progress, 0.0001f)

        val pdf = Book.default.copy(
            id = 2,
            title = "PDF",
            author = UIText.StringValue("Автор"),
            filePath = "/books/book.pdf",
            pdfOpenMode = PdfOpenMode.NATIVE_PDF,
            pdfPage = 0,
            pdfProgress = 0f,
            scrollIndex = 0,
            scrollOffset = 0,
            progress = 0f,
            lastOpened = null,
            categories = emptyList()
        )
        val pdfRepository = FakeBookRepository(listOf(pdf))
        val pdfEnv = TestEnvironment(repository = pdfRepository)
        val pdfSegments = listOf(
            segment("Страница один.", 0, null, pageIndex = 0),
            segment("Страница два.", 1, null, pageIndex = 1),
            segment("Страница три.", 2, null, pageIndex = 2)
        )
        pdfEnv.controller.play(pdf, pdfSegments, 1, totalItems = 4, speed = 1f, voiceName = "", statisticsEnabled = true)
        assertEquals(1, pdfRepository.stored.getValue(2).pdfPage)
        assertEquals(speechProgress(1, 4), pdfRepository.stored.getValue(2).pdfProgress, 0.0001f)
        assertEquals(0f, pdfRepository.stored.getValue(2).progress, 0.0001f)
    }

    @Test
    fun hostStartFailureReportsErrorInsteadOfCrashing() {
        val host = FakeHost().apply { startResult = false }
        val env = TestEnvironment(host = host)

        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        assertEquals(SpeechError.SPEAK_FAILED, env.controller.state.value.error)
        assertFalse(env.controller.state.value.isPlaying)
        assertTrue(env.engine.spoken.isEmpty())
    }

    @Test
    fun sleepTimerSurvivesPauseAndResume() = runBlocking {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        env.controller.setSleepTimer(SleepTimerState.Timed(200L))
        env.controller.pause()

        assertTrue(env.controller.state.value.sleepTimer is SleepTimerState.Timed)

        env.controller.resume()
        withTimeout(1_500L) {
            while (env.controller.state.value.isPlaying) delay(10L)
        }
        assertFalse(env.controller.state.value.isPlaying)
        assertEquals(SleepTimerState.Off, env.controller.state.value.sleepTimer)
    }

    @Test
    fun sleepTimerChosenBeforePlayIsKept() = runBlocking {
        val env = TestEnvironment()
        env.controller.setSleepTimer(SleepTimerState.Timed(120L))

        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        assertTrue(env.controller.state.value.sleepTimer is SleepTimerState.Timed)

        withTimeout(1_000L) {
            while (env.controller.state.value.isPlaying) delay(10L)
        }
        assertFalse(env.controller.state.value.isPlaying)
        assertEquals(SleepTimerState.Off, env.controller.state.value.sleepTimer)
    }

    @Test
    fun pdfPagesPersistPdfFieldsEvenInTemporaryNativeMode() {
        val pdf = Book.default.copy(
            id = 3,
            title = "PDF",
            author = UIText.StringValue("Автор"),
            filePath = "/books/book.pdf",
            pdfOpenMode = PdfOpenMode.TEXT,
            pdfPage = 0,
            pdfProgress = 0f,
            scrollIndex = 0,
            scrollOffset = 0,
            progress = 0f,
            lastOpened = null,
            categories = emptyList()
        )
        val repository = FakeBookRepository(listOf(pdf))
        val env = TestEnvironment(repository = repository)

        env.controller.play(
            book = pdf,
            segments = listOf(segment("Страница.", 2, null, pageIndex = 2)),
            startSegmentIndex = 0,
            totalItems = 4,
            speed = 1f,
            voiceName = "",
            statisticsEnabled = true
        )

        assertEquals(2, repository.stored.getValue(3).pdfPage)
        assertEquals(speechProgress(2, 4), repository.stored.getValue(3).pdfProgress, 0.0001f)
        assertEquals(0, repository.stored.getValue(3).scrollIndex)
        assertEquals(0f, repository.stored.getValue(3).progress, 0.0001f)
    }

    @Test
    fun audioFocusDeniedDoesNotStartSpeech() {
        val focus = FakeAudioFocus().apply { grant = false }
        val env = TestEnvironment(audioFocus = focus)

        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        assertEquals(SpeechError.AUDIO_FOCUS_DENIED, env.controller.state.value.error)
        assertFalse(env.controller.state.value.isPlaying)
        assertTrue(env.engine.spoken.isEmpty())
    }

    @Test
    fun transientFocusLossPausesAndGainResumes() {
        val focus = FakeAudioFocus()
        val env = TestEnvironment(audioFocus = focus)
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        assertEquals(1, env.engine.spoken.size)

        focus.change(SpeechAudioFocusChange.LOSS_TRANSIENT)

        assertFalse(env.controller.state.value.isPlaying)
        assertEquals(0, focus.abandonCount)

        focus.change(SpeechAudioFocusChange.GAIN)

        assertTrue(env.controller.state.value.isPlaying)
        assertEquals(2, env.engine.spoken.size)
        env.controller.stop()
    }

    @Test
    fun stopAndAwaitStopsPlaybackAndFlushesPosition() = runBlocking {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 1, 5, 1f, "", statisticsEnabled = true)

        env.controller.stopAndAwait()

        assertFalse(env.controller.state.value.isPlaying)
        assertNull(env.controller.state.value.bookId)
        assertEquals(2, env.repository.stored.getValue(1).scrollIndex)
        assertTrue(env.audioFocus.abandonCount >= 1)
        assertTrue(env.host.stops >= 1)
    }

    @Test
    fun changingSleepTimerCancelsPreviousDeadline() = runBlocking {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)
        env.controller.pause()
        env.controller.setSleepTimer(SleepTimerState.Timed(80L))
        env.controller.resume()
        env.controller.setSleepTimer(SleepTimerState.Timed(5_000L))

        delay(250L)

        assertTrue(env.controller.state.value.isPlaying)
        env.controller.stop()
    }

    @Test
    fun pdfPreparationKeepsSleepTimerSetBeforePlay() {
        val env = TestEnvironment()
        val pdf = pdfBook()
        env.controller.setSleepTimer(SleepTimerState.Timed(60_000L))
        env.controller.setPreparing(pdf, 1f, "")

        assertTrue(env.controller.state.value.sleepTimer is SleepTimerState.Timed)

        env.controller.play(
            pdf,
            listOf(segment("Страница.", 0, null, pageIndex = 0)),
            0,
            4,
            1f,
            "",
            statisticsEnabled = true
        )

        assertTrue(env.controller.state.value.sleepTimer is SleepTimerState.Timed)
        env.controller.stop()
    }

    @Test
    fun pdfPreparationKeepsSleepTimerSetDuringPreparation() {
        val env = TestEnvironment()
        val pdf = pdfBook()
        env.controller.setPreparing(pdf, 1f, "")
        env.controller.setSleepTimer(SleepTimerState.Timed(60_000L))

        env.controller.play(
            pdf,
            listOf(segment("Страница.", 0, null, pageIndex = 0)),
            0,
            4,
            1f,
            "",
            statisticsEnabled = true
        )

        assertTrue(env.controller.state.value.sleepTimer is SleepTimerState.Timed)
        env.controller.stop()
    }

    @Test
    fun speakFailureStopsPlaybackWithError() {
        val env = TestEnvironment()
        env.controller.play(book(), segments(), 0, 5, 1f, "", statisticsEnabled = true)

        env.engine.failCurrent()

        assertEquals(SpeechError.SPEAK_FAILED, env.controller.state.value.error)
        assertFalse(env.controller.state.value.isPlaying)
    }

    private companion object {
        fun book() = Book.default.copy(
            id = 1,
            title = "Книга",
            author = UIText.StringValue("Автор"),
            filePath = "/books/book.epub",
            lastOpened = null
        )

        fun pdfBook() = Book.default.copy(
            id = 4,
            title = "PDF",
            author = UIText.StringValue("Автор"),
            filePath = "/books/book.pdf",
            pdfOpenMode = PdfOpenMode.NATIVE_PDF,
            lastOpened = null
        )
    }
}
