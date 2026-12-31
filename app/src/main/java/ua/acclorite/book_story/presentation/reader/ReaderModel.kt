/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */
package ua.acclorite.book_story.presentation.reader

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.R
import ua.acclorite.book_story.core.helpers.coerceAndPreventNaN
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.reader.ReaderText.Chapter
import ua.acclorite.book_story.domain.model.bookmark.Bookmark
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.speech.SpeechError
import ua.acclorite.book_story.domain.model.speech.SpeechPlaybackState
import ua.acclorite.book_story.domain.model.speech.buildPdfSpeechSegments
import ua.acclorite.book_story.domain.model.speech.buildTextSpeechSegments
import ua.acclorite.book_story.domain.model.speech.speechProgress
import ua.acclorite.book_story.domain.model.speech.speechStartIndex
import ua.acclorite.book_story.data.speech.SpeechPlaybackController
import ua.acclorite.book_story.domain.use_case.book.GetBookUseCase
import ua.acclorite.book_story.domain.use_case.book.GetPdfPageTextsUseCase
import ua.acclorite.book_story.domain.use_case.book.GetChapterProgressUseCase
import ua.acclorite.book_story.domain.use_case.book.GetFileFromBookUseCase
import ua.acclorite.book_story.domain.use_case.book.GetPdfWordBoxesUseCase
import ua.acclorite.book_story.domain.use_case.book.ClosePdfWordBoxesUseCase
import ua.acclorite.book_story.domain.use_case.book.GetTextUseCase
import ua.acclorite.book_story.domain.use_case.book.SearchPdfPagesUseCase
import ua.acclorite.book_story.domain.use_case.book.SearchTextUseCase
import ua.acclorite.book_story.domain.use_case.book.UpdateBookUseCase
import ua.acclorite.book_story.domain.use_case.book.ReadingPaceTracker
import ua.acclorite.book_story.domain.use_case.book.countWordsInText
import ua.acclorite.book_story.domain.use_case.book.estimateRemainingMinutes
import ua.acclorite.book_story.domain.use_case.bookmark.AddBookmarkUseCase
import ua.acclorite.book_story.domain.use_case.bookmark.DeleteBookmarkUseCase
import ua.acclorite.book_story.domain.use_case.bookmark.GetBookmarksUseCase
import ua.acclorite.book_story.domain.use_case.history.GetHistoryForBookUseCase
import ua.acclorite.book_story.domain.use_case.note.DeleteNoteUseCase
import ua.acclorite.book_story.domain.use_case.note.ExportNotesUseCase
import ua.acclorite.book_story.domain.use_case.note.GetNotesUseCase
import ua.acclorite.book_story.domain.use_case.note.InsertNoteUseCase
import ua.acclorite.book_story.domain.use_case.note.UpdateNoteUseCase
import ua.acclorite.book_story.domain.service.ReadingSessionTracker
import ua.acclorite.book_story.data.settings.SettingsManager
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.reader.PdfWord
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.library.LibraryScreen
import ua.acclorite.book_story.presentation.reader.model.Checkpoint
import ua.acclorite.book_story.presentation.reader.model.NoteAnchorMatcher
import ua.acclorite.book_story.presentation.reader.model.resolvePdfBookmark
import ua.acclorite.book_story.presentation.reader.model.pdfBookmarkPosition
import ua.acclorite.book_story.presentation.reader.model.ReaderGeneration
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicInteger
import java.util.UUID

@HiltViewModel
class ReaderModel @Inject constructor(
    private val updateBookUseCase: UpdateBookUseCase,
    private val getTextUseCase: GetTextUseCase,
    private val getBookUseCase: GetBookUseCase,
    private val getFileFromBookUseCase: GetFileFromBookUseCase,
    private val getHistoryForBookUseCase: GetHistoryForBookUseCase,
    private val getChapterProgressUseCase: GetChapterProgressUseCase,
    private val readingSessionTracker: ReadingSessionTracker,
    private val settingsManager: SettingsManager,
    private val searchPdfPagesUseCase: SearchPdfPagesUseCase,
    private val searchTextUseCase: SearchTextUseCase,
    private val getNotesUseCase: GetNotesUseCase,
    private val insertNoteUseCase: InsertNoteUseCase,
    private val updateNoteUseCase: UpdateNoteUseCase,
    private val deleteNoteUseCase: DeleteNoteUseCase,
    private val exportNotesUseCase: ExportNotesUseCase,
    private val getPdfWordBoxesUseCase: GetPdfWordBoxesUseCase,
    private val closePdfWordBoxesUseCase: ClosePdfWordBoxesUseCase,
    private val getBookmarksUseCase: GetBookmarksUseCase,
    private val addBookmarkUseCase: AddBookmarkUseCase,
    private val deleteBookmarkUseCase: DeleteBookmarkUseCase,
    private val speechController: SpeechPlaybackController,
    private val getPdfPageTextsUseCase: GetPdfPageTextsUseCase,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val mutex = Mutex()
    private val bookSaveMutex = Mutex()
    private val readerLifecycleMutex = Mutex()
    private val readerGeneration = ReaderGeneration()
    private val paceTracker = ReadingPaceTracker()
    private var paceIndex: Int? = null
    private var textWordCounts: IntArray = IntArray(0)
    private val paceWordPattern = Regex("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*")

    private fun resetPaceTracking() { paceTracker.reset(); paceIndex = null }

    fun recordReadingScroll(index: Int) {
        if (!settingsManager.showReadingTime.lastValue || !settingsManager.autoReadingPace.lastValue || _state.value.isLoading || _state.value.showMenu) {
            resetPaceTracking()
            return
        }
        val text = _state.value.text
        if (index !in text.indices) return
        val previous = paceIndex
        if (previous == index) return
        paceIndex = index
        val count = if (previous != null && index > previous && index - previous <= 5) {
            (previous until index).sumOf { position ->
                (text.getOrNull(position) as? ReaderText.Text)?.let { paceWordPattern.findAll(it.line.text).count() } ?: 0
            }
        } else 0
        paceTracker.observe(index, count, android.os.SystemClock.elapsedRealtime())?.let { sample ->
            val old = settingsManager.learnedReadingPace.lastValue
            settingsManager.learnedReadingPace.update(if (old in 50..600) (old * 3 + sample) / 4 else sample)
        }
    }

    private val _state = MutableStateFlow(ReaderState())
    val state = _state.asStateFlow()

    val speechState = speechController.state

    private val _effects = MutableSharedFlow<ReaderEffect>()
    val effects = _effects.asSharedFlow()

    private var readerForeground = false
    private var speechActive = false
    private var readingTrackerActive = false

    init {
        viewModelScope.launch {
            speechController.state.collect { speech -> syncWithSpeech(speech) }
        }
    }

    private var scrollJob: Job? = null
    private var pdfSearchJob: Job? = null
    private var pdfPageSaveJob: Job? = null
    private var notesJob: Job? = null
    private var bookmarksJob: Job? = null
    private var textSearchJob: Job? = null
    private var textLoadJob: Job? = null
    private var ttsPrepareJob: Job? = null
    private val ttsPrepareGeneration = AtomicInteger(0)
    private val textLoadGeneration = AtomicInteger(0)
    private var pdfWordSessionId = UUID.randomUUID().toString()
    private val pdfSearchGeneration = AtomicInteger(0)
    private val textSearchGeneration = AtomicInteger(0)
    private val eventStack = mutableListOf<Job>()

    fun onEvent(event: ReaderEvent) {
        if (event is ReaderEvent.OnScrollToChapter || event is ReaderEvent.OnScroll ||
            event is ReaderEvent.OnRestoreCheckpoint || event is ReaderEvent.OnSelectNote ||
            event is ReaderEvent.OnSelectBookmark || event is ReaderEvent.OnSelectTextSearchResult ||
            event is ReaderEvent.OnSelectPdfMode || event is ReaderEvent.OnLoadText) resetPaceTracking()
        if (event is ReaderEvent.OnLoadText) textLoadJob?.cancel()
        viewModelScope.launch {
            when (event) {
                is ReaderEvent.OnLoadText -> {
                    withContext(Dispatchers.Default) {
                        val generation = textLoadGeneration.incrementAndGet()
                        val bookId = _state.value.book.id
                        val text = getTextUseCase(_state.value.book.id) { progress ->
                            viewModelScope.launch {
                                if (generation == textLoadGeneration.get() && _state.value.book.id == bookId) {
                                    _state.update { it.copy(textExtractionProgress = progress) }
                                }
                            }
                        }
                        ensureActive()
                        if (generation != textLoadGeneration.get() || _state.value.book.id != bookId) return@withContext
                        textWordCounts = countWordsInText(text)

                        if (text.isEmpty()) {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    textExtractionProgress = null,
                                    errorMessage = UIText.StringResource(
                                        resId = if (_state.value.book.filePath.endsWith(".pdf", true))
                                            R.string.pdf_text_unavailable else R.string.error_could_not_get_text
                                    )
                                )
                            }
                            _effects.emit(ReaderEffect.OnSystemBarsVisibility(show = true))
                            return@withContext
                        }

                        _effects.emit(ReaderEffect.OnSystemBarsVisibility(show = null))

                        val lastOpened = getHistoryForBookUseCase(_state.value.book.id)?.time
                        readingSessionTracker.startReader(
                            book = _state.value.book,
                            format = _state.value.book.filePath.substringAfterLast('.', "unknown")
                                .uppercase(),
                            enabled = settingsManager.readingStatisticsEnabled.lastValue
                        )
                        readingTrackerActive = false
                        _state.update {
                            it.copy(
                                showMenu = false,
                                textExtractionProgress = null,
                                book = it.book.copy(
                                    lastOpened = lastOpened
                                ),
                                text = text
                            )
                        }
                        refreshReadingTrackerForeground()
                        if (readingTrackerActive) {
                            readingSessionTracker.activity(_state.value.book.progress)
                        }
                        ensureActive()

                        saveCurrentBook()

                        LibraryScreen.refreshListChannel.trySend(0)
                        HistoryScreen.refreshListChannel.trySend(0)

                        onEvent(ReaderEvent.OnRestoreScroll)
                    }
                }

                is ReaderEvent.OnSelectPdfMode -> {
                    withContext(Dispatchers.Default) {
                        textLoadGeneration.incrementAndGet()
                        textLoadJob?.cancelAndJoin()
                        pdfPageSaveJob?.cancelAndJoin()
                        pdfSearchGeneration.incrementAndGet()
                        pdfSearchJob?.cancelAndJoin()
                        // A pending text-search dialog must not survive
                        // the mode switch (its results are index-based).
                        textSearchGeneration.incrementAndGet()
                        textSearchJob?.cancel()

                        val current = _state.value
                        withContext(Dispatchers.Main.immediate) {
                            cancelTtsPreparation()
                            if (speechController.state.value.bookId == current.book.id) {
                                speechController.stop()
                            }
                        }
                        val book = if (current.book.pdfOpenMode == PdfOpenMode.TEXT &&
                            current.text.isNotEmpty() && !current.isLoading
                        ) {
                            current.book.copy(
                                pdfOpenMode = event.mode,
                                scrollIndex = current.listState.firstVisibleItemIndex,
                                scrollOffset = current.listState.firstVisibleItemScrollOffset
                            )
                        } else current.book.copy(pdfOpenMode = event.mode)
                        if (event.persist) {
                            savedPdfOpenModeOverride = null
                        } else if (savedPdfOpenModeOverride == null) {
                            savedPdfOpenModeOverride = Optional(current.book.pdfOpenMode)
                        }
                        _state.update {
                            it.copy(
                                book = book,
                                showPdfModeDialog = false,
                                showMenu = event.mode == PdfOpenMode.NATIVE_PDF,
                                isLoading = event.mode == PdfOpenMode.TEXT,
                                textExtractionProgress = null,
                                errorMessage = null,
                                text = if (event.mode == PdfOpenMode.TEXT) it.text else emptyList(),
                                showTextSearch = false,
                                textSearchResults = emptyList(),
                                isTextSearching = false,
                                showPdfSearch = false,
                                isPdfSearching = false,
                                pdfViewerError = null
                            )
                        }
                        saveCurrentBook()

                        if (event.mode == PdfOpenMode.TEXT) {
                            onEvent(ReaderEvent.OnLoadText)
                        } else {
                            _effects.emit(ReaderEffect.OnSystemBarsVisibility(show = null))
                            LibraryScreen.refreshListChannel.trySend(0)
                            HistoryScreen.refreshListChannel.trySend(0)
                        }
                    }
                }

                is ReaderEvent.OnShowPdfModeDialog -> {
                    if (_state.value.book.filePath.endsWith(".pdf", true)) {
                        _state.update { it.copy(showPdfModeDialog = true) }
                    }
                }

                is ReaderEvent.OnDismissPdfModeDialog -> {
                    _state.update { it.copy(showPdfModeDialog = false) }
                }

                is ReaderEvent.OnPdfPageChanged -> {
                    if (_state.value.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF) return@launch

                    readingSessionTracker.startReader(
                        book = _state.value.book,
                        format = "PDF",
                        enabled = settingsManager.readingStatisticsEnabled.lastValue
                    )

                    val progress = if (event.pageCount <= 1) 0f
                    else event.page.toFloat() / (event.pageCount - 1).toFloat()
                    _state.update {
                        if (it.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF) it else it.copy(
                            book = it.book.copy(pdfPage = event.page, pdfProgress = progress),
                            pdfPageCount = event.pageCount
                        )
                    }
                    if (_state.value.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF) return@launch
                    readingSessionTracker.activity(progress)

                    pdfPageSaveJob?.cancel()
                    pdfPageSaveJob = viewModelScope.launch {
                        delay(300)
                        saveCurrentBook()
                        LibraryScreen.refreshListChannel.trySend(300)
                        HistoryScreen.refreshListChannel.trySend(300)
                    }
                }

                is ReaderEvent.OnPdfViewerInitialized -> {
                    _state.update {
                        it.copy(
                            pdfPageCount = event.pageCount,
                            isPdfViewerLoading = false,
                            pdfViewerError = event.error
                        )
                    }
                }

                is ReaderEvent.OnEstimatedMinutesLeft -> {
                    if (event.bookId != _state.value.book.id) return@launch
                    if (event.sessionGeneration <= 0 ||
                        !readerGeneration.isCurrent(event.sessionGeneration)
                    ) return@launch
                    if (_state.value.book.estimatedMinutesLeft == event.minutes) return@launch
                    _state.update {
                        it.copy(
                            book = it.book.copy(estimatedMinutesLeft = event.minutes)
                        )
                    }
                    saveCurrentBook()
                    LibraryScreen.refreshListChannel.trySend(0)
                }

                is ReaderEvent.OnShowPdfSearch -> {
                    _state.update {
                        it.copy(
                            showPdfSearch = true,
                            pdfSearchQuery = "",
                            pdfSearchResults = emptyList(),
                            isPdfSearching = false,
                            pdfSearchProgress = null,
                            pdfSearchError = null
                        )
                    }
                }

                is ReaderEvent.OnDismissPdfSearch -> {
                    pdfSearchGeneration.incrementAndGet()
                    pdfSearchJob?.cancel()
                    _state.update {
                        it.copy(
                            showPdfSearch = false,
                            isPdfSearching = false,
                            pdfSearchProgress = null,
                            pdfSearchError = null
                        )
                    }
                }

                is ReaderEvent.OnPdfSearchQueryChanged -> {
                    val generation = pdfSearchGeneration.incrementAndGet()
                    val query = event.query
                    val bookId = _state.value.book.id
                    _state.update {
                        it.copy(
                            pdfSearchQuery = query,
                            pdfSearchResults = if (query.isBlank()) emptyList() else it.pdfSearchResults,
                            pdfSearchError = null,
                            isPdfSearching = query.isNotBlank(),
                            pdfSearchProgress = if (query.isNotBlank()) 0f else null
                        )
                    }
                    pdfSearchJob?.cancel()
                    if (query.isNotBlank()) {
                        pdfSearchJob = viewModelScope.launch(Dispatchers.IO) {
                            delay(250)
                            searchPdfPagesUseCase(bookId, query, onProgress = { progress ->
                                if (generation == pdfSearchGeneration.get()) {
                                    viewModelScope.launch {
                                        if (generation == pdfSearchGeneration.get()) {
                                            _state.update { it.copy(pdfSearchProgress = progress) }
                                        }
                                    }
                                }
                            })
                                .onSuccess { results ->
                                    if (generation != pdfSearchGeneration.get()) return@onSuccess
                                    _state.update {
                                        it.copy(
                                            pdfSearchResults = results,
                                            isPdfSearching = false,
                                            pdfSearchProgress = null
                                        )
                                    }
                                }
                                .onFailure { error ->
                                    if (generation != pdfSearchGeneration.get()) return@onFailure
                                    _state.update {
                                        it.copy(
                                            isPdfSearching = false,
                                            pdfSearchProgress = null,
                                            pdfSearchError = error.message
                                        )
                                    }
                                }
                        }
                    }
                }

                is ReaderEvent.OnSelectPdfSearchResult -> {
                    pdfSearchGeneration.incrementAndGet()
                    pdfSearchJob?.cancel()
                    _state.update {
                        it.copy(
                            book = it.book.copy(pdfPage = event.page),
                            pdfNavigationRequest = it.pdfNavigationRequest + 1,
                            showPdfSearch = false,
                            isPdfSearching = false,
                            pdfSearchProgress = null
                        )
                    }
                    saveCurrentBook()
                }

                is ReaderEvent.OnRestoreScroll -> {
                    snapshotFlow { _state.value.listState.layoutInfo.totalItemsCount }.first { it > 0 }

                    _state.value.listState.requestScrollToItem(
                        index = _state.value.book.scrollIndex,
                        scrollOffset = _state.value.book.scrollOffset
                    )

                    _state.update {
                        val (currentChapter, currentChapterProgress) = getChapterProgressUseCase(
                            it.book.scrollIndex,
                            it.text
                        )
                        it.copy(
                            currentChapter = currentChapter,
                            currentChapterProgress = currentChapterProgress,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                    syncWithSpeech(speechController.state.value)
                }

                is ReaderEvent.OnMenuVisibility -> {
                    if (event.show) readingSessionTracker.activity()
                    withContext(Dispatchers.Default) {
                        if (_state.value.lockMenu) return@withContext

                        _effects.emit(
                            ReaderEffect.OnSystemBarsVisibility(
                                show = if (event.show) true
                                else null
                            )
                        )

                        if (event.saveCheckpoint && event.show) {
                            val checkpoints = _state.value.checkpoints.toMutableList()
                            checkpoints.removeIf {
                                it.index == _state.value.listState.firstVisibleItemIndex
                            }
                            checkpoints.add(
                                Checkpoint(
                                    _state.value.listState.firstVisibleItemIndex,
                                    _state.value.listState.firstVisibleItemScrollOffset
                                )
                            )

                            _state.update {
                                it.copy(checkpoints = checkpoints)
                            }
                        }

                        _state.update {
                            it.copy(showMenu = event.show)
                        }
                    }
                }

                is ReaderEvent.OnChangeProgress -> {
                    withContext(Dispatchers.Default) {
                        _state.update {
                            it.copy(
                                book = it.book.copy(
                                    progress = event.progress,
                                    scrollIndex = event.firstVisibleItemIndex,
                                    scrollOffset = event.firstVisibleItemOffset
                                )
                            )
                        }

                        saveCurrentBook()

                        readingSessionTracker.activity(_state.value.book.progress)

                        LibraryScreen.refreshListChannel.trySend(300)
                        HistoryScreen.refreshListChannel.trySend(300)
                    }
                }

                is ReaderEvent.OnUpdateChapter -> {
                    _state.update {
                        val (currentChapter, currentChapterProgress) = getChapterProgressUseCase(
                            event.index,
                            _state.value.text
                        )
                        it.copy(
                            currentChapter = currentChapter,
                            currentChapterProgress = currentChapterProgress
                        )
                    }
                }

                is ReaderEvent.OnScrollToChapter -> {
                    withContext(Dispatchers.Default) {
                        val chapterIndex = _state.value.text
                            .indexOf(event.chapter)
                            .takeIf { it != -1 }
                        if (chapterIndex == null) return@withContext

                        _state.value.listState.requestScrollToItem(
                            index = chapterIndex,
                            scrollOffset = 0
                        )

                        onEvent(ReaderEvent.OnUpdateChapter(chapterIndex))
                        onEvent(
                            ReaderEvent.OnChangeProgress(
                                progress = calculateProgress(chapterIndex),
                                firstVisibleItemIndex = chapterIndex,
                                firstVisibleItemOffset = 0
                            )
                        )
                    }
                }

                is ReaderEvent.OnScroll -> {
                    scrollJob?.cancel()
                    scrollJob = viewModelScope.launch(Dispatchers.IO) {
                        delay(300)

                        val scrollTo = (_state.value.text.lastIndex * event.progress).roundToInt()

                        _state.value.listState.requestScrollToItem(
                            index = scrollTo,
                            scrollOffset = 0
                        )

                        onEvent(ReaderEvent.OnUpdateChapter(scrollTo))
                    }
                }

                is ReaderEvent.OnRestoreCheckpoint -> {
                    withContext(Dispatchers.Default) {
                        _state.update {
                            val checkpoints = it.checkpoints.toMutableList()
                            if (checkpoints.size > 1) checkpoints.remove(event.checkpoint)

                            it.copy(
                                checkpoints = checkpoints
                            )
                        }

                        _state.value.listState.requestScrollToItem(
                            index = event.checkpoint.index,
                            scrollOffset = event.checkpoint.offset
                        )

                        onEvent(ReaderEvent.OnUpdateChapter(event.checkpoint.index))
                        onEvent(
                            ReaderEvent.OnChangeProgress(
                                progress = calculateProgress(event.checkpoint.index),
                                firstVisibleItemIndex = event.checkpoint.index,
                                firstVisibleItemOffset = event.checkpoint.offset,
                            )
                        )
                    }
                }

                is ReaderEvent.OnLeave -> {
                    val leavingSession = pdfWordSessionId
                    cancelTtsPreparation()
                    textLoadGeneration.incrementAndGet()
                    textLoadJob?.cancelAndJoin()
                    pdfSearchGeneration.incrementAndGet()
                    pdfSearchJob?.cancelAndJoin()
                    readingSessionTracker.stopReader()
                    readingTrackerActive = false
                    pdfPageSaveJob?.cancelAndJoin()
                    closePdfWordBoxesUseCase(leavingSession)
                    if (_state.value.book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
                        saveCurrentBook()
                    }
                    _state.update {
                        it.copy(
                            lockMenu = true
                        )
                    }

                    if (
                        !_state.value.isLoading &&
                        _state.value.listState.layoutInfo.totalItemsCount > 0 &&
                        _state.value.text.isNotEmpty() &&
                        _state.value.errorMessage == null
                    ) {
                        val currentSpeech = speechController.state.value
                        val speechMatchesBook = currentSpeech.error == null &&
                                currentSpeech.bookId == _state.value.book.id &&
                                (currentSpeech.isPlaying || currentSpeech.isPreparing)
                        if (!speechMatchesBook) {
                            _state.update {
                                it.copy(
                                    book = it.book.copy(
                                        progress = calculateProgress(),
                                        scrollIndex = _state.value.listState.firstVisibleItemIndex,
                                        scrollOffset = _state.value.listState.firstVisibleItemScrollOffset
                                    )
                                )
                            }
                        }

                        saveCurrentBook()

                        LibraryScreen.refreshListChannel.trySend(0)
                        HistoryScreen.refreshListChannel.trySend(0)
                    }

                    _effects.emit(
                        ReaderEffect.OnSystemBarsVisibility(
                            show = true
                        )
                    )
                    _effects.emit(ReaderEffect.OnResetBrightness)
                    event.navigate()
                }

                is ReaderEvent.OnOpenTranslator -> {
                    _effects.emit(
                        ReaderEffect.OnOpenTranslator(
                            textToTranslate = event.textToTranslate,
                            translateWholeParagraph = event.translateWholeParagraph
                        )
                    )
                }

                is ReaderEvent.OnOpenShareApp -> {
                    _effects.emit(
                        ReaderEffect.OnOpenShareApp(
                            textToShare = event.textToShare
                        )
                    )
                }

                is ReaderEvent.OnOpenWebBrowser -> {
                    _effects.emit(
                        ReaderEffect.OnOpenWebBrowser(
                            textToSearch = event.textToSearch
                        )
                    )
                }

                is ReaderEvent.OnOpenDictionary -> {
                    _effects.emit(
                        ReaderEffect.OnOpenDictionary(
                            textToDefine = event.textToDefine
                        )
                    )
                }

                is ReaderEvent.OnAddTextNote -> {
                    withContext(Dispatchers.Default) {
                        val text = _state.value.text
                        val segments = NoteAnchorMatcher.findSegments(
                            selection = event.selectedText,
                            text = text,
                            fromIndex = _state.value.listState.firstVisibleItemIndex
                        )
                        val anchorIndex = segments.firstOrNull()?.listItemIndex
                            ?: _state.value.listState.firstVisibleItemIndex
                        val chapterIndex = getChapterProgressUseCase(
                            index = anchorIndex,
                            text = text
                        ).first?.let { chapter -> text.indexOf(chapter) }?.takeIf { it != -1 }

                        _state.update {
                            it.copy(
                                editingNote = Note(
                                    bookId = it.book.id,
                                    selectedText = event.selectedText.trim(),
                                    chapterIndex = chapterIndex,
                                    segments = segments,
                                    createdAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }

                is ReaderEvent.OnAddPdfNote -> {
                    _state.update {
                        it.copy(
                            editingNote = Note(
                                bookId = it.book.id,
                                selectedText = event.selectedText,
                                pageIndex = event.pageIndex,
                                rects = event.rects,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    }
                }

                is ReaderEvent.OnSaveNote -> {
                    if (event.note.id == 0) {
                        insertNoteUseCase(event.note)
                    } else {
                        updateNoteUseCase(event.note)
                    }
                    _state.update { it.copy(editingNote = null) }
                }

                is ReaderEvent.OnDeleteNote -> {
                    deleteNoteUseCase(event.noteId)
                    _state.update { it.copy(editingNote = null) }
                }

                is ReaderEvent.OnEditNote -> {
                    _state.update { it.copy(editingNote = event.note) }
                }

                is ReaderEvent.OnDismissNoteEditor -> {
                    _state.update { it.copy(editingNote = null) }
                }

                is ReaderEvent.OnShowNotesBottomSheet -> {
                    _state.update {
                        it.copy(
                            bottomSheet = ReaderScreen.NOTES_BOTTOM_SHEET,
                            drawer = null
                        )
                    }
                }

                is ReaderEvent.OnSelectNote -> {
                    when {
                        event.note.anchoredToPdf -> {
                            _state.update {
                                it.copy(
                                    book = it.book.copy(pdfPage = event.note.pageIndex ?: 0),
                                    pdfNavigationRequest = it.pdfNavigationRequest + 1,
                                    bottomSheet = null
                                )
                            }
                            saveCurrentBook()
                        }

                        event.note.segments.isNotEmpty() -> {
                            _state.update { it.copy(bottomSheet = null) }
                            // Text anchors are only reachable while the text
                            // layout is composed; in the native PDF viewer
                            // the sheet just closes.
                            if (_state.value.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF) {
                                val current = _state.value
                                val segments = if (current.book.filePath.endsWith(".pdf", true)) {
                                    withContext(Dispatchers.Default) {
                                        val context = currentCoroutineContext()
                                        NoteAnchorMatcher.resolveExisting(event.note.selectedText, current.text, event.note.segments) { context.ensureActive() }
                                    }
                                } else event.note.segments
                                if (_state.value.book.id != current.book.id || _state.value.book.pdfOpenMode != current.book.pdfOpenMode) return@launch
                                if (segments.isEmpty()) {
                                    android.widget.Toast.makeText(context, R.string.pdf_anchor_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                                    return@launch
                                }
                                val target = segments.first().listItemIndex
                                _state.value.listState.requestScrollToItem(
                                    index = target,
                                    scrollOffset = 0
                                )
                                onEvent(ReaderEvent.OnUpdateChapter(target))
                                onEvent(
                                    ReaderEvent.OnChangeProgress(
                                        progress = calculateProgress(target),
                                        firstVisibleItemIndex = target,
                                        firstVisibleItemOffset = 0
                                    )
                                )
                            }
                        }

                        else -> {
                            _state.update { it.copy(bottomSheet = null) }
                        }
                    }
                }

                is ReaderEvent.OnExportNotes -> {
                    val currentState = _state.value
                    if (currentState.notes.isEmpty()) return@launch

                    withContext(Dispatchers.IO) {
                        runCatching {
                            val markdown = exportNotesUseCase(
                                book = currentState.book,
                                author = currentState.book.author.asString(context),
                                notes = currentState.notes,
                                text = currentState.text,
                                pdfPageLabel = { page ->
                                    context.getString(R.string.note_pdf_page, page + 1)
                                }
                            )
                            val directory = File(context.cacheDir, "notes").apply { mkdirs() }
                            directory.listFiles()?.forEach { it.delete() }
                            val safeName = currentState.book.title
                                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                .take(60)
                                .ifBlank { "book" }
                            val file = File(directory, "$safeName-notes.md")
                                .apply { writeText(markdown, Charsets.UTF_8) }
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                        }.onSuccess { uri ->
                            _effects.emit(ReaderEffect.OnShareNotes(uri))
                        }.onFailure {
                            _effects.emit(ReaderEffect.OnNotesExportError)
                        }
                    }
                }

                is ReaderEvent.OnShowBookmarksBottomSheet -> {
                    _state.update {
                        it.copy(
                            bottomSheet = ReaderScreen.BOOKMARKS_BOTTOM_SHEET,
                            drawer = null
                        )
                    }
                }

                is ReaderEvent.OnAddBookmark -> {
                    withContext(Dispatchers.Default) {
                        val state = _state.value
                        if (state.lockMenu) return@withContext

                        val bookmark = if (state.book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
                            Bookmark(
                                bookId = state.book.id,
                                createdAt = System.currentTimeMillis(),
                                progress = state.book.pdfProgress,
                                pageIndex = state.book.pdfPage
                            )
                        } else {
                            if (state.text.isEmpty()) return@withContext

                            val position = if (state.book.filePath.endsWith(".pdf", true)) {
                                pdfBookmarkPosition(state.text, state.listState.firstVisibleItemIndex,
                                    state.listState.firstVisibleItemScrollOffset) ?: return@withContext
                            } else state.listState.firstVisibleItemIndex to state.listState.firstVisibleItemScrollOffset
                            val (index, offset) = position
                            Bookmark(
                                bookId = state.book.id,
                                createdAt = System.currentTimeMillis(),
                                scrollIndex = index,
                                scrollOffset = offset,
                                progress = state.book.progress,
                                previewText = bookmarkPreview(state.text, index),
                                chapterTitle = state.currentChapter?.title
                            )
                        }

                        // Do not duplicate a bookmark of the same position.
                        val alreadyBookmarked = state.bookmarks.any { existing ->
                            if (bookmark.pageIndex != null) {
                                existing.pageIndex == bookmark.pageIndex
                            } else {
                                existing.pageIndex == null &&
                                        existing.scrollIndex == bookmark.scrollIndex
                            }
                        }
                        if (!alreadyBookmarked) {
                            addBookmarkUseCase(bookmark)
                        }
                    }
                }

                is ReaderEvent.OnDeleteBookmark -> {
                    deleteBookmarkUseCase(event.bookmarkId)
                }

                is ReaderEvent.OnSelectBookmark -> {
                    _state.update { it.copy(bottomSheet = null) }

                    when {
                        event.bookmark.anchoredToPdf -> {
                            if (_state.value.book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
                                _state.update {
                                    it.copy(
                                        book = it.book.copy(
                                            pdfPage = event.bookmark.pageIndex ?: 0
                                        ),
                                        pdfNavigationRequest = it.pdfNavigationRequest + 1
                                    )
                                }
                                saveCurrentBook()
                            }
                        }

                        else -> {
                            // Text anchors are only reachable in the text layout.
                            if (_state.value.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF) {
                                val current = _state.value
                                val position = if (current.book.filePath.endsWith(".pdf", true)) {
                                    withContext(Dispatchers.Default) { resolvePdfBookmark(event.bookmark, current.text) }
                                } else event.bookmark.scrollIndex to event.bookmark.scrollOffset
                                if (_state.value.book.id != current.book.id || _state.value.book.pdfOpenMode != current.book.pdfOpenMode) return@launch
                                if (position == null) {
                                    android.widget.Toast.makeText(context, R.string.pdf_anchor_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                                    return@launch
                                }
                                val (target, offset) = position
                                _state.value.listState.requestScrollToItem(
                                    index = target,
                                    scrollOffset = offset
                                )
                                onEvent(ReaderEvent.OnUpdateChapter(target))
                                onEvent(
                                    ReaderEvent.OnChangeProgress(
                                        progress = calculateProgress(target),
                                        firstVisibleItemIndex = target,
                                        firstVisibleItemOffset = offset
                                    )
                                )
                            }
                        }
                    }
                }

                is ReaderEvent.OnShowTextSearch -> {
                    textSearchGeneration.incrementAndGet()
                    textSearchJob?.cancel()
                    _state.update {
                        it.copy(
                            showTextSearch = true,
                            textSearchQuery = "",
                            textSearchResults = emptyList(),
                            isTextSearching = false
                        )
                    }
                }

                is ReaderEvent.OnDismissTextSearch -> {
                    textSearchGeneration.incrementAndGet()
                    textSearchJob?.cancel()
                    _state.update {
                        it.copy(
                            showTextSearch = false,
                            isTextSearching = false
                        )
                    }
                }

                is ReaderEvent.OnTextSearchQueryChanged -> {
                    val generation = textSearchGeneration.incrementAndGet()
                    val query = event.query
                    _state.update {
                        it.copy(
                            textSearchQuery = query,
                            textSearchResults = if (query.isBlank()) emptyList() else it.textSearchResults,
                            isTextSearching = query.isNotBlank() && it.text.isNotEmpty()
                        )
                    }
                    textSearchJob?.cancel()
                    if (query.isNotBlank()) {
                        textSearchJob = viewModelScope.launch(Dispatchers.Default) {
                            delay(250)
                            val text = _state.value.text
                            val results = searchTextUseCase(text, query)
                            if (generation != textSearchGeneration.get()) return@launch
                            _state.update {
                                it.copy(
                                    textSearchResults = results,
                                    isTextSearching = false
                                )
                            }
                        }
                    }
                }

                is ReaderEvent.OnSelectTextSearchResult -> {
                    textSearchGeneration.incrementAndGet()
                    textSearchJob?.cancel()
                    _state.update { it.copy(showTextSearch = false) }

                    val target = event.listItemIndex
                    _state.value.listState.requestScrollToItem(
                        index = target,
                        scrollOffset = 0
                    )
                    onEvent(ReaderEvent.OnUpdateChapter(target))
                    onEvent(
                        ReaderEvent.OnChangeProgress(
                            progress = calculateProgress(target),
                            firstVisibleItemIndex = target,
                            firstVisibleItemOffset = 0
                        )
                    )
                }

                is ReaderEvent.OnShowSettingsBottomSheet -> {
                    _state.update {
                        it.copy(
                            bottomSheet = ReaderScreen.SETTINGS_BOTTOM_SHEET,
                            drawer = null
                        )
                    }
                }

                is ReaderEvent.OnDismissBottomSheet -> {
                    _state.update {
                        it.copy(
                            bottomSheet = null
                        )
                    }
                }

                is ReaderEvent.OnShowTtsSheet -> {
                    _state.update {
                        it.copy(
                            bottomSheet = ReaderScreen.TTS_BOTTOM_SHEET,
                            drawer = null
                        )
                    }
                }

                is ReaderEvent.OnDismissTtsSheet -> {
                    _state.update { it.copy(bottomSheet = null) }
                }

                is ReaderEvent.OnTtsPlayPause -> {
                    val current = _state.value
                    val book = current.book
                    val speech = speechController.state.value
                    if (speech.bookId == book.id && speech.error == null) {
                        if (speech.isPlaying) speechController.pause()
                        else if (!speech.isPreparing) speechController.resume()
                        return@launch
                    }
                    speechController.refreshEngine()
                    val speed = settingsManager.ttsSpeed.lastValue
                    val voice = settingsManager.ttsVoice.lastValue
                    val statisticsEnabled = settingsManager.readingStatisticsEnabled.lastValue
                    if (book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
                        ttsPrepareJob?.cancel()
                        val prepareGeneration = ttsPrepareGeneration.incrementAndGet()
                        speechController.setPreparing(book, speed, voice)
                        ttsPrepareJob = viewModelScope.launch loadPdf@{
                            val pages = getPdfPageTextsUseCase(book.id).getOrNull().orEmpty()
                            if (prepareGeneration != ttsPrepareGeneration.get()) return@loadPdf
                            ttsPrepareJob = null
                            if (_state.value.book.id != book.id) {
                                val speechNow = speechController.state.value
                                if (speechNow.bookId == book.id && speechNow.isPreparing) {
                                    speechController.stop()
                                }
                                return@loadPdf
                            }
                            val speechNow = speechController.state.value
                            if (speechNow.bookId != book.id ||
                                !speechNow.isPreparing ||
                                speechNow.error != null
                            ) return@loadPdf
                            val segments = buildPdfSpeechSegments(pages)
                            if (segments.isEmpty()) {
                                speechController.fail(book.id, book.title, SpeechError.NO_PDF_TEXT)
                                return@loadPdf
                            }
                            val startPage = _state.value.book.pdfPage
                            speechController.play(
                                book = _state.value.book,
                                segments = segments,
                                startSegmentIndex = speechStartIndex(segments, startPage) ?: 0,
                                totalItems = pages.size.coerceAtLeast(1),
                                speed = settingsManager.ttsSpeed.lastValue,
                                voiceName = settingsManager.ttsVoice.lastValue,
                                statisticsEnabled = settingsManager.readingStatisticsEnabled.lastValue
                            )
                        }
                    } else {
                        if (current.isLoading) return@launch
                        val segments = buildTextSpeechSegments(current.text)
                        if (segments.isEmpty()) {
                            speechController.fail(book.id, book.title, SpeechError.NO_TEXT)
                            return@launch
                        }
                        val startItem = if (current.listState.layoutInfo.totalItemsCount > 0) {
                            current.listState.firstVisibleItemIndex
                        } else current.book.scrollIndex
                        speechController.play(
                            book = book,
                            segments = segments,
                            startSegmentIndex = speechStartIndex(segments, startItem) ?: 0,
                            totalItems = current.text.size.coerceAtLeast(1),
                            speed = speed,
                            voiceName = voice,
                            statisticsEnabled = statisticsEnabled
                        )
                    }
                }

                is ReaderEvent.OnTtsStop -> {
                    cancelTtsPreparation()
                    speechController.stop()
                }

                is ReaderEvent.OnTtsRefreshEngine -> speechController.refreshEngine()

                is ReaderEvent.OnTtsNextChapter -> speechController.nextChapter()

                is ReaderEvent.OnTtsPreviousChapter -> speechController.previousChapter()

                is ReaderEvent.OnTtsSetSpeed -> {
                    settingsManager.ttsSpeed.update(event.speed)
                    speechController.setSpeed(event.speed)
                }

                is ReaderEvent.OnTtsSetVoice -> {
                    settingsManager.ttsVoice.update(event.voiceName)
                    speechController.setVoice(event.voiceName)
                }

                is ReaderEvent.OnTtsSetSleepTimer -> speechController.setSleepTimer(event.timer)

                is ReaderEvent.OnTtsClearError -> speechController.clearError()

                is ReaderEvent.OnShowChaptersDrawer -> {
                    _state.update {
                        it.copy(
                            drawer = ReaderScreen.CHAPTERS_DRAWER,
                            bottomSheet = null
                        )
                    }
                }

                is ReaderEvent.OnDismissDrawer -> {
                    _state.update {
                        it.copy(
                            drawer = null
                        )
                    }
                }

                is ReaderEvent.OnNavigateBack -> {
                    _effects.emit(ReaderEffect.OnNavigateBack)
                }

                is ReaderEvent.OnNavigateToBookInfo -> {
                    _effects.emit(ReaderEffect.OnNavigateToBookInfo(event.changePath))
                }
            }
        }.also {
            if (event is ReaderEvent.OnLoadText) textLoadJob = it
            synchronized(eventStack) { eventStack.add(it) }
        }
    }

    fun init(bookId: Int): Int {
        cancelTtsPreparation()
        val generation = readerGeneration.next()
        viewModelScope.launch {
            val book = getBookUseCase(bookId)
            if (!readerGeneration.isCurrent(generation)) return@launch

            if (book == null) {
                _effects.emit(ReaderEffect.OnNavigateBack)
                return@launch
            }

            val pdfUri = if (book.filePath.endsWith(".pdf", true)) getFileFromBookUseCase(bookId)?.uri else null
            if (!readerGeneration.isCurrent(generation)) return@launch
            readerLifecycleMutex.withLock {
            if (!readerGeneration.isCurrent(generation)) return@withLock
            clear()
            if (!readerGeneration.isCurrent(generation)) return@withLock
            pdfWordSessionId = UUID.randomUUID().toString()
            savedPdfOpenModeOverride = null

            _state.update { current ->
                if (!readerGeneration.isCurrent(generation)) return@update current
                ReaderState(
                    book = book,
                    showMenu = book.pdfOpenMode == PdfOpenMode.NATIVE_PDF,
                    pdfUri = pdfUri,
                    isPdfViewerLoading = book.pdfOpenMode == PdfOpenMode.NATIVE_PDF,
                    showPdfModeDialog = book.filePath.endsWith(".pdf", true) &&
                            book.pdfOpenMode == null,
                    isLoading = !(book.filePath.endsWith(".pdf", true) &&
                            book.pdfOpenMode == null)
                )
            }
            if (!readerGeneration.isCurrent(generation)) return@withLock

            notesJob?.cancel()
            notesJob = viewModelScope.launch {
                getNotesUseCase(bookId).collect { notes ->
                    _state.update { if (readerGeneration.isCurrent(generation) && it.book.id == bookId) it.copy(notes = notes) else it }
                }
            }

            bookmarksJob?.cancel()
            bookmarksJob = viewModelScope.launch {
                getBookmarksUseCase(bookId).collect { bookmarks ->
                    _state.update { if (readerGeneration.isCurrent(generation) && it.book.id == bookId) it.copy(bookmarks = bookmarks) else it }
                }
            }

            if (book.pdfOpenMode != null || !book.filePath.endsWith(".pdf", true)) {
                if (book.pdfOpenMode == PdfOpenMode.TEXT ||
                    !book.filePath.endsWith(".pdf", true)
                ) {
                    onEvent(ReaderEvent.OnLoadText)
                }
            }
            }
        }
        return generation
    }

    fun isLatestReaderGeneration(generation: Int): Boolean =
        readerGeneration.isLatest(generation)

    /** Saves the current position before replacing the reader screen with another book. */
    suspend fun saveBeforeBookSwitch() {
        pdfPageSaveJob?.cancelAndJoin()
        val current = _state.value
        if (current.book.id < 0) return
        if (current.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF &&
            current.text.isNotEmpty() &&
            !current.isLoading &&
            current.errorMessage == null &&
            current.listState.layoutInfo.totalItemsCount > 0
        ) {
            val index = current.listState.firstVisibleItemIndex
            val offset = current.listState.firstVisibleItemScrollOffset
            val progress = calculateProgress(index)
            _state.update { state ->
                if (state.book.id != current.book.id ||
                    state.book.pdfOpenMode != current.book.pdfOpenMode
                ) state
                else state.copy(
                    book = state.book.copy(
                        progress = progress,
                        scrollIndex = index,
                        scrollOffset = offset
                    )
                )
            }
        }
        saveCurrentBook()
        readingSessionTracker.stopReader()
        LibraryScreen.refreshListChannel.trySend(0)
        HistoryScreen.refreshListChannel.trySend(0)
    }

    fun clearAsync(generation: Int) {
        if (!readerGeneration.close(generation)) return
        val closedGeneration = generation
        cancelTtsPreparation()
        textLoadGeneration.incrementAndGet()
        val session = pdfWordSessionId
        val jobs = synchronized(eventStack) { eventStack.toList().also { eventStack.clear() } }
        val oldNotesJob = notesJob
        val oldBookmarksJob = bookmarksJob
        val oldSearchJob = textSearchJob
        val oldPdfSearchJob = pdfSearchJob
        val oldPdfSaveJob = pdfPageSaveJob
        viewModelScope.launch {
            jobs.forEach { it.cancel() }
            oldNotesJob?.cancel()
            oldBookmarksJob?.cancel()
            oldSearchJob?.cancel()
            oldPdfSearchJob?.cancel()
            oldPdfSaveJob?.cancel()
            readerLifecycleMutex.withLock {
                jobs.forEach { it.join() }
                closePdfWordBoxesUseCase(session)
                if (readerGeneration.lastIssued() == closedGeneration) {
                    _state.update { ReaderState() }
                }
            }
        }
    }

    fun setReadingForeground(foreground: Boolean) {
        if (!foreground) {
            resetPaceTracking()
            cancelTtsPreparation()
        }
        viewModelScope.launch {
            readerForeground = foreground
            refreshReadingTrackerForeground()
            if (!foreground && _state.value.book.id >= 0) {
                pdfPageSaveJob?.cancelAndJoin()
                val current = _state.value
                if (!speechActive &&
                    current.book.pdfOpenMode != PdfOpenMode.NATIVE_PDF &&
                    current.text.isNotEmpty() && !current.isLoading && current.errorMessage == null
                ) {
                    val index = current.listState.firstVisibleItemIndex
                    val offset = current.listState.firstVisibleItemScrollOffset
                    val progress = calculateProgress(index)
                    _state.update { state ->
                        if (state.book.id != current.book.id || state.book.pdfOpenMode != current.book.pdfOpenMode) state
                        else state.copy(book = state.book.copy(scrollIndex = index, scrollOffset = offset, progress = progress))
                    }
                }
                saveCurrentBook()
            }
        }
    }

    /**
     * Word boxes of a PDF page for the selection overlay; null while
     * loading or when the page has no extractable text.
     */
    suspend fun getPdfWordBoxes(pageIndex: Int): List<PdfWord>? {
        return getPdfWordBoxesUseCase(_state.value.book.id, pdfWordSessionId, pageIndex).getOrNull()
    }

    fun onReaderDisposed() {
        cancelTtsPreparation()
        viewModelScope.launch { readingSessionTracker.stopReader() }
    }

    private fun cancelTtsPreparation() {
        ttsPrepareGeneration.incrementAndGet()
        ttsPrepareJob?.cancel()
        ttsPrepareJob = null
        val speech = speechController.state.value
        if (speech.isPreparing && !speech.isPlaying) {
            speechController.stop()
        }
    }

    private suspend fun syncWithSpeech(speech: SpeechPlaybackState) {
        val current = _state.value
        val matchesBook = speech.bookId != null &&
                speech.bookId == current.book.id &&
                speech.error == null
        val activeForBook = matchesBook && (speech.isPlaying || speech.isPreparing)
        speechActive = activeForBook
        refreshReadingTrackerForeground()

        val segment = speech.currentSegment
        if (!activeForBook || segment == null || current.isLoading || current.errorMessage != null) {
            return
        }

        val progress = speechProgress(segment.itemIndex, speech.totalItems)
        if (segment.pageIndex != null && current.book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
            val target = segment.pageIndex
            val changed = current.book.pdfPage != target
            _state.update {
                if (it.book.id != speech.bookId) it
                else it.copy(
                    book = it.book.copy(pdfPage = target, pdfProgress = progress),
                    pdfPageCount = speech.totalItems.coerceAtLeast(it.pdfPageCount),
                    pdfNavigationRequest = if (changed) {
                        it.pdfNavigationRequest + 1
                    } else it.pdfNavigationRequest
                )
            }
        } else if (current.text.isNotEmpty()) {
            val index = segment.itemIndex.coerceIn(0, current.text.lastIndex)
            val (chapter, chapterProgress) = getChapterProgressUseCase(index, current.text)
            _state.update {
                if (it.book.id != speech.bookId) it
                else it.copy(
                    book = it.book.copy(
                        scrollIndex = index,
                        scrollOffset = 0,
                        progress = progress
                    ),
                    currentChapter = chapter,
                    currentChapterProgress = chapterProgress
                )
            }
        }
    }

    private suspend fun refreshReadingTrackerForeground() {
        val shouldBeActive = readerForeground && !speechActive
        readingTrackerActive = shouldBeActive
        readingSessionTracker.setForeground(shouldBeActive)
    }

    suspend fun clear() {
        cancelTtsPreparation()
        val oldPdfSession = pdfWordSessionId
        val jobs = synchronized(eventStack) { eventStack.toList().also { eventStack.clear() } }
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
        closePdfWordBoxesUseCase(oldPdfSession)
        notesJob?.cancel()
        bookmarksJob?.cancel()
        textSearchJob?.cancel()
        _state.update { ReaderState() }
    }

    @OptIn(FlowPreview::class)
    suspend fun updateProgress(listState: LazyListState) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.distinctUntilChanged().debounce(300).collectLatest { (index, offset) ->
            if (
                _state.value.isLoading ||
                listState.layoutInfo.totalItemsCount == 0 ||
                _state.value.text.isEmpty() ||
                _state.value.errorMessage != null
            ) return@collectLatest

            val progress = calculateProgress(index)
            val (currentChapter, currentChapterProgress) = getChapterProgressUseCase(
                index = index,
                text = _state.value.text
            )

            _state.update {
                it.copy(
                    book = it.book.copy(
                        progress = progress,
                        scrollIndex = index,
                        scrollOffset = offset
                    ),
                    currentChapter = currentChapter,
                    currentChapterProgress = currentChapterProgress
                )
            }

            saveCurrentBook()

            LibraryScreen.refreshListChannel.trySend(0)
            HistoryScreen.refreshListChannel.trySend(0)
        }
    }

    fun findChapterIndexAndLength(index: Int): Pair<Int, Int> {
        val (chapter, _) = getChapterProgressUseCase(index = index, text = _state.value.text)
        return chapter?.let { chapter ->
            val startIndex = _state.value.text
                .indexOf(chapter)
                .coerceIn(0, _state.value.text.lastIndex)
            val endIndex = (_state.value.text.indexOfFirst {
                it is Chapter && _state.value.text.indexOf(it) > startIndex
            }.takeIf { it != -1 }) ?: (_state.value.text.lastIndex + 1)

            val currentIndexInChapter = (index - startIndex).coerceAtLeast(1)
            val chapterLength = endIndex - (startIndex + 1)
            currentIndexInChapter to chapterLength
        } ?: (-1 to -1)
    }

    /** Short text of the item at [index] to recognize the bookmark by. */
    private fun bookmarkPreview(text: List<ReaderText>, index: Int): String {
        return when (val item = text.getOrNull(index)) {
            is ReaderText.Text -> item.line.text.take(120)
            is Chapter -> item.title.take(120)
            else -> ""
        }
    }

    private fun currentReadingSpeed(): Int {
        val learned = settingsManager.learnedReadingPace.lastValue
        return if (settingsManager.autoReadingPace.lastValue && learned in 50..600) {
            learned
        } else {
            settingsManager.readingWordsPerMinute.lastValue.coerceAtLeast(1)
        }
    }

    private suspend fun saveCurrentBook() = bookSaveMutex.withLock {
        val current = _state.value
        val book = current.book
        val estimated = if (current.text.isNotEmpty() && textWordCounts.isNotEmpty()) {
            estimateRemainingMinutes(
                wordCounts = textWordCounts,
                index = book.scrollIndex,
                wordsPerMinute = currentReadingSpeed()
            )
        } else null
        val bookWithEstimate = if (current.text.isNotEmpty()) {
            book.copy(estimatedMinutesLeft = estimated)
        } else {
            book
        }
        val saved = savedPdfOpenModeOverride?.let {
            bookWithEstimate.copy(pdfOpenMode = it.value)
        } ?: bookWithEstimate
        if (book.id >= 0) {
            updateBookUseCase(saved)
            if (book.estimatedMinutesLeft != saved.estimatedMinutesLeft) {
                _state.update {
                    if (it.book.id == saved.id) {
                        it.copy(book = it.book.copy(estimatedMinutesLeft = saved.estimatedMinutesLeft))
                    } else it
                }
            }
        }
    }

    /** Wrapper so a saved `null` mode (never chosen) differs from "no override". */
    private class Optional<T>(val value: T)

    /**
     * Book's saved PDF mode while the reader temporarily uses another one
     * (opening a note from the library); null when there is no override.
     */
    private var savedPdfOpenModeOverride: Optional<PdfOpenMode?>? = null

    private fun calculateProgress(firstVisibleItemIndex: Int? = null): Float {
        if (
            _state.value.isLoading ||
            _state.value.listState.layoutInfo.totalItemsCount == 0 ||
            _state.value.text.isEmpty() ||
            _state.value.errorMessage != null
        ) return _state.value.book.progress

        if ((firstVisibleItemIndex ?: _state.value.listState.firstVisibleItemIndex) == 0) return 0f

        val lastVisibleItemIndex = _state.value.listState.layoutInfo.visibleItemsInfo.last().index
        if (lastVisibleItemIndex >= _state.value.text.lastIndex) return 1f

        return (firstVisibleItemIndex ?: _state.value.listState.firstVisibleItemIndex)
            .div(_state.value.text.lastIndex.toFloat())
            .coerceAndPreventNaN()
    }

    private suspend inline fun <T> MutableStateFlow<T>.update(function: (T) -> T) {
        mutex.withLock {
            coroutineContext.ensureActive()
            this.value = function(this.value)
        }
    }
}
