/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.reader

import android.content.pm.ActivityInfo
import android.os.Parcelable
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.parcelize.Parcelize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.core.helpers.calculateProgress
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.reader.ReaderTouchZones
import ua.acclorite.book_story.domain.use_case.book.ReadingTimeEstimate
import ua.acclorite.book_story.domain.use_case.book.estimateReadingTime
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.presentation.reader.model.ReaderColorEffects
import ua.acclorite.book_story.presentation.reader.model.ReaderProgressCount
import ua.acclorite.book_story.presentation.reader.model.ReaderTextAlignment
import ua.acclorite.book_story.presentation.settings.SettingsModel
import ua.acclorite.book_story.ui.common.helpers.LocalActivity
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.common.helpers.setBrightness
import ua.acclorite.book_story.ui.reader.ReaderContent
import ua.acclorite.book_story.ui.reader.ReaderEffects
import ua.acclorite.book_story.ui.reader.SpeechHighlight
import ua.acclorite.book_story.ui.reader.TtsBottomSheet
import kotlin.math.roundToInt

@Parcelize
data class ReaderScreen(
    val bookId: Int,
    val noteId: Int? = null,
    val textItemIndex: Int? = null,
    val pdfPage: Int? = null
) : Screen, Parcelable {

    companion object {
        const val CHAPTERS_DRAWER = "chapters_drawer"
        const val SETTINGS_BOTTOM_SHEET = "settings_bottom_sheet"
        const val NOTES_BOTTOM_SHEET = "notes_bottom_sheet"
        const val BOOKMARKS_BOTTOM_SHEET = "bookmarks_bottom_sheet"
        const val TTS_BOTTOM_SHEET = "tts_bottom_sheet"
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content() {
        val screenModel = hiltViewModel<ReaderModel>()
        var sessionGeneration by remember(screenModel, bookId) { mutableStateOf(0) }
        val settingsModel = hiltViewModel<SettingsModel>()
        val settings = LocalSettings.current

        val state = screenModel.state.collectAsStateWithLifecycle()
        val speechState = screenModel.speechState.collectAsStateWithLifecycle()
        var noteOpened by rememberSaveable(bookId, noteId) { mutableStateOf(false) }
        LaunchedEffect(noteId, state.value) {
            if (noteOpened || noteId == null || state.value.book.id != bookId) return@LaunchedEffect
            val note = state.value.notes.firstOrNull { it.id == noteId } ?: return@LaunchedEffect
            val book = state.value.book
            if (book.filePath.endsWith(".pdf", true)) {
                val requiredMode = if (note.anchoredToPdf) PdfOpenMode.NATIVE_PDF else PdfOpenMode.TEXT
                if (book.pdfOpenMode != requiredMode) {
                    // Session-only: opening a note must not change the book's saved mode
                    screenModel.onEvent(ReaderEvent.OnSelectPdfMode(requiredMode, persist = false))
                    return@LaunchedEffect
                }
            }
            if (book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
                if (state.value.isPdfViewerLoading || state.value.pdfPageCount <= 0 || state.value.pdfViewerError != null) return@LaunchedEffect
            } else if (state.value.isLoading || state.value.text.isEmpty()) return@LaunchedEffect
            noteOpened = true
            screenModel.onEvent(ReaderEvent.OnSelectNote(note))
        }
        var searchTargetOpened by rememberSaveable(bookId, textItemIndex, pdfPage) {
            mutableStateOf(false)
        }
        LaunchedEffect(textItemIndex, pdfPage, state.value) {
            if (searchTargetOpened || noteId != null || state.value.book.id != bookId) return@LaunchedEffect
            if (textItemIndex == null && pdfPage == null) return@LaunchedEffect
            val book = state.value.book
            when {
                pdfPage != null -> {
                    if (!book.filePath.endsWith(".pdf", true)) {
                        searchTargetOpened = true
                        return@LaunchedEffect
                    }
                    if (book.pdfOpenMode != PdfOpenMode.NATIVE_PDF) {
                        screenModel.onEvent(
                            ReaderEvent.OnSelectPdfMode(PdfOpenMode.NATIVE_PDF, persist = false)
                        )
                        return@LaunchedEffect
                    }
                    if (state.value.isPdfViewerLoading ||
                        state.value.pdfPageCount <= 0 ||
                        state.value.pdfViewerError != null
                    ) return@LaunchedEffect
                    searchTargetOpened = true
                    screenModel.onEvent(ReaderEvent.OnSelectPdfSearchResult(pdfPage))
                }

                else -> {
                    val target = textItemIndex ?: return@LaunchedEffect
                    if (book.filePath.endsWith(".pdf", true) &&
                        book.pdfOpenMode != PdfOpenMode.TEXT
                    ) {
                        screenModel.onEvent(
                            ReaderEvent.OnSelectPdfMode(PdfOpenMode.TEXT, persist = false)
                        )
                        return@LaunchedEffect
                    }
                    if (state.value.isLoading ||
                        state.value.text.isEmpty() ||
                        book.pdfOpenMode == PdfOpenMode.NATIVE_PDF
                    ) return@LaunchedEffect
                    searchTargetOpened = true
                    screenModel.onEvent(ReaderEvent.OnSelectTextSearchResult(target))
                }
            }
        }
        val settingsState = settingsModel.state.collectAsStateWithLifecycle()

        val activity = LocalActivity.current
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, screenModel, sessionGeneration) {
            val generation = sessionGeneration
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> screenModel.setReadingForeground(true)
                    Lifecycle.Event.ON_STOP -> screenModel.setReadingForeground(false)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                screenModel.setReadingForeground(true)
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                if (generation > 0 && screenModel.isLatestReaderGeneration(generation)) {
                    screenModel.onReaderDisposed()
                }
            }
        }
        val density = LocalDensity.current
        val listState = rememberSaveable(
            state.value.listState,
            saver = LazyListState.Saver
        ) {
            state.value.listState
        }
        val nestedScrollConnection = remember {
            derivedStateOf {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (source == NestedScrollSource.UserInput && consumed.y != 0f) {
                            screenModel.recordReadingScroll(listState.firstVisibleItemIndex)
                        }
                        consumed.y.let { velocity ->
                            if (velocity in -70f..70f) return@let
                            if (!state.value.showMenu) return@let
                            if (state.value.lockMenu) return@let
                            if (!settings.hideBarsOnFastScroll.lastValue) return@let

                            screenModel.onEvent(
                                ReaderEvent.OnMenuVisibility(
                                    show = false,
                                    saveCheckpoint = false
                                )
                            )
                        }
                        return super.onPostScroll(consumed, available, source)
                    }
                }
            }
        }

        val backgroundColor = animateColorAsState(
            targetValue = settingsState.value.selectedColorPreset.backgroundColor
        )
        val fontColor = animateColorAsState(
            targetValue = settingsState.value.selectedColorPreset.fontColor
        )
        val lineHeight = remember(
            settings.fontSize.value,
            settings.lineHeight.value
        ) {
            (settings.fontSize.lastValue + settings.lineHeight.lastValue).sp
        }
        val letterSpacing = remember(settings.letterSpacing.value) {
            (settings.letterSpacing.lastValue / 100f).em
        }
        val sidePadding = remember(settings.sidePadding.value) {
            (settings.sidePadding.lastValue * 3).dp
        }
        val verticalPadding = remember(settings.verticalPadding.value) {
            (settings.verticalPadding.lastValue * 4.5f).dp
        }
        val paragraphHeight = remember(
            settings.paragraphHeight.value,
            settings.lineHeight.value
        ) {
            ((settings.paragraphHeight.lastValue * 3).dp).coerceAtLeast(
                with(density) { settings.lineHeight.lastValue.sp.toDp().value * 0.5f }.dp
            )
        }
        val fontStyle = remember(settings.italic.value) {
            when (settings.italic.lastValue) {
                true -> FontStyle.Italic
                false -> FontStyle.Normal
            }
        }
        val paragraphIndentation = remember(
            settings.paragraphIndentation.value,
            settings.textAlignment.value
        ) {
            if (
                settings.textAlignment.lastValue == ReaderTextAlignment.CENTER ||
                settings.textAlignment.lastValue == ReaderTextAlignment.END
            ) return@remember 0.sp
            (settings.paragraphIndentation.lastValue * 6).sp
        }
        val perceptionExpanderPadding = remember(
            sidePadding,
            settings.perceptionExpanderPadding.value
        ) {
            sidePadding + (settings.perceptionExpanderPadding.lastValue * 8).dp
        }
        val perceptionExpanderThickness = remember(
            settings.perceptionExpanderThickness.value
        ) {
            (settings.perceptionExpanderThickness.lastValue * 0.25f).dp
        }
        val horizontalLimiterHeight = remember(
            settings.horizontalLimiterHeight.value
        ) {
            (settings.horizontalLimiterHeight.lastValue * 20).dp
        }
        val horizontalLimiterRulerThickness = remember(
            settings.horizontalLimiterRulerThickness.value
        ) {
            (settings.horizontalLimiterRulerThickness.lastValue * 0.25f).dp
        }
        val horizontalGestureSensitivity = remember(settings.horizontalGestureSensitivity.value) {
            (36f + settings.horizontalGestureSensitivity.lastValue * (4f - 36f)).dp
        }
        val highlightedReadingThickness = remember(settings.highlightedReadingThickness.value) {
            when (settings.highlightedReadingThickness.lastValue) {
                2 -> FontWeight.SemiBold
                3 -> FontWeight.Bold
                else -> FontWeight.Medium
            }
        }
        val horizontalAlignment = remember(settings.textAlignment.value) {
            when (settings.textAlignment.lastValue) {
                ReaderTextAlignment.START, ReaderTextAlignment.JUSTIFY -> Alignment.Start
                ReaderTextAlignment.CENTER -> Alignment.CenterHorizontally
                ReaderTextAlignment.END -> Alignment.End
            }
        }
        val imagesWidth = remember(settings.imagesWidth.value) {
            settings.imagesWidth.lastValue.coerceAtLeast(0.01f)
        }
        val imagesCornersRoundness = remember(
            settings.imagesCornersRoundness.value,
            settings.imagesWidth.value
        ) {
            (settings.imagesCornersRoundness.lastValue * 3 * imagesWidth).dp
        }
        val imagesColorEffects = remember(
            settings.imagesColorEffects.value,
            fontColor.value,
            backgroundColor.value
        ) {
            when (settings.imagesColorEffects.lastValue) {
                ReaderColorEffects.OFF -> null

                ReaderColorEffects.GRAYSCALE -> ColorFilter.colorMatrix(
                    ColorMatrix().apply { setToSaturation(0f) }
                )

                ReaderColorEffects.FONT -> ColorFilter.tint(
                    color = fontColor.value,
                    blendMode = BlendMode.Color
                )

                ReaderColorEffects.BACKGROUND -> ColorFilter.tint(
                    color = backgroundColor.value,
                    blendMode = BlendMode.Color
                )
            }
        }
        val progressBarPadding = remember(settings.progressBarPadding.value) {
            (settings.progressBarPadding.lastValue * 3).dp
        }
        val progressBarFontSize = remember(settings.progressBarFontSize.value) {
            (settings.progressBarFontSize.lastValue * 2).sp
        }

        val layoutDirection = LocalLayoutDirection.current
        val cutoutInsets = WindowInsets.displayCutout
        val systemBarsInsets = WindowInsets.systemBarsIgnoringVisibility

        val cutoutInsetsPadding = remember(settings.cutoutPadding.value) {
            derivedStateOf {
                cutoutInsets.asPaddingValues(density = density).run {
                    if (settings.cutoutPadding.lastValue) PaddingValues(
                        top = calculateTopPadding(),
                        start = calculateStartPadding(layoutDirection),
                        end = calculateEndPadding(layoutDirection),
                        bottom = calculateBottomPadding()
                    ) else PaddingValues(0.dp)
                }
            }
        }
        val systemBarsInsetsPadding = remember(settings.fullscreen.value) {
            derivedStateOf {
                systemBarsInsets.asPaddingValues(density = density).run {
                    if (!settings.fullscreen.lastValue) PaddingValues(
                        top = calculateTopPadding(),
                        start = calculateStartPadding(layoutDirection),
                        end = calculateEndPadding(layoutDirection),
                        bottom = calculateBottomPadding()
                    ) else PaddingValues(0.dp)
                }
            }
        }
        val contentPadding = remember(
            cutoutInsetsPadding.value,
            systemBarsInsetsPadding.value
        ) {
            PaddingValues(
                top = systemBarsInsetsPadding.value.calculateTopPadding().run {
                    if (equals(0.dp)) return@run cutoutInsetsPadding.value
                        .calculateTopPadding()
                    this
                },
                start = systemBarsInsetsPadding.value.calculateStartPadding(layoutDirection).run {
                    if (equals(0.dp)) return@run cutoutInsetsPadding.value
                        .calculateStartPadding(layoutDirection)
                    this
                },
                end = systemBarsInsetsPadding.value.calculateEndPadding(layoutDirection).run {
                    if (equals(0.dp)) return@run cutoutInsetsPadding.value
                        .calculateEndPadding(layoutDirection)
                    this
                },
                bottom = systemBarsInsetsPadding.value.calculateBottomPadding().run {
                    if (equals(0.dp)) return@run cutoutInsetsPadding.value
                        .calculateBottomPadding()
                    this
                }
            )
        }
        val bottomBarPadding = remember(settings.bottomBarPadding.value) {
            (settings.bottomBarPadding.lastValue * 4f).dp
        }

        val bookProgress = remember(
            state.value.book.progress,
            state.value.text,
            settings.progressCount.value
        ) {
            when (settings.progressCount.lastValue) {
                ReaderProgressCount.PERCENTAGE -> {
                    "${state.value.book.progress.calculateProgress(2)}%"
                }

                ReaderProgressCount.QUANTITY -> {
                    val index =
                        (state.value.book.progress * state.value.text.lastIndex + 1).roundToInt()
                    "$index / ${state.value.text.size}"
                }
            }
        }
        val chapterProgress = remember(
            state.value.text,
            state.value.book.progress,
            state.value.currentChapter,
            state.value.currentChapterProgress,
            settings.progressCount.value
        ) {
            if (state.value.currentChapter == null) return@remember ""
            when (settings.progressCount.lastValue) {
                ReaderProgressCount.PERCENTAGE -> {
                    " (${state.value.currentChapterProgress.calculateProgress(2)}%)"
                }

                ReaderProgressCount.QUANTITY -> {
                    val (index, length) = screenModel.findChapterIndexAndLength(
                        (state.value.book.progress * state.value.text.lastIndex).roundToInt()
                    ).apply { if (first == -1 && second == -1) return@remember "" }
                    " (${index} / ${length})"
                }
            }
        }
        // Reading time lives inside the progress bar: it must not force the bar
        // on for users who disabled it (showReadingTime defaults to true)
        val timeEnabled = settings.showReadingTime.value && settings.progressBar.value
        val manualReadingSpeed = settings.readingWordsPerMinute.value
        val autoReadingPace = settings.autoReadingPace.value
        val learnedReadingPace = settings.learnedReadingPace.value
        val readingSpeed = if (autoReadingPace && learnedReadingPace in 50..600) learnedReadingPace else manualReadingSpeed
        val readingText = state.value.text
        val visibleIndex = listState.firstVisibleItemIndex
        val estimate by produceState<ReadingTimeEstimate?>(null, readingText, visibleIndex, readingSpeed, timeEnabled) {
            value = if (timeEnabled) withContext(Dispatchers.Default) { estimateReadingTime(readingText, visibleIndex, readingSpeed) } else null
        }
        val timeLabel = estimate?.let {
            stringResource(if (it.isChapter) R.string.reading_time_chapter else R.string.reading_time_book, it.minutes)
        }
        val progress = "${bookProgress}${chapterProgress}" + (timeLabel?.let { " · $it" } ?: "")

        LaunchedEffect(bookId, screenModel) {
            sessionGeneration = screenModel.init(bookId = bookId)
        }
        LaunchedEffect(settings.fullscreen.value) {
            screenModel.onEvent(
                ReaderEvent.OnMenuVisibility(
                    show = state.value.showMenu,
                    saveCheckpoint = false
                )
            )
        }
        LaunchedEffect(listState) {
            screenModel.updateProgress(listState)
        }

        DisposableEffect(settings.screenOrientation.value, sessionGeneration) {
            val generation = sessionGeneration
            activity.requestedOrientation = settings.screenOrientation.lastValue.code
            onDispose {
                if (generation > 0 && screenModel.isLatestReaderGeneration(generation)) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
        DisposableEffect(
            settings.screenBrightness.value,
            settings.customScreenBrightness.value,
            sessionGeneration
        ) {
            val generation = sessionGeneration
            when (settings.customScreenBrightness.lastValue) {
                true -> activity.setBrightness(brightness = settings.screenBrightness.lastValue)
                false -> activity.setBrightness(brightness = null)
            }

            onDispose {
                if (generation > 0 && screenModel.isLatestReaderGeneration(generation)) {
                    activity.setBrightness(brightness = null)
                }
            }
        }
        DisposableEffect(settings.keepScreenOn.value, sessionGeneration) {
            val generation = sessionGeneration
            when (settings.keepScreenOn.lastValue) {
                true -> activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                false -> activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            onDispose {
                if (generation > 0 && screenModel.isLatestReaderGeneration(generation)) {
                    activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        DisposableEffect(sessionGeneration) {
            val generation = sessionGeneration
            onDispose {
                if (generation > 0) {
                    screenModel.clearAsync(generation)
                    if (screenModel.isLatestReaderGeneration(generation)) {
                        WindowCompat.getInsetsController(
                            activity.window,
                            activity.window.decorView
                        ).show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }

        ReaderEffects(
            effects = screenModel.effects,
            book = state.value.book,
            fullscreen = settings.fullscreen.value
        )

        val touchZones = ReaderTouchZones(
            enabled = settings.readerTouchZonesEnabled.value,
            left = settings.touchZoneLeft.value,
            center = settings.touchZoneCenter.value,
            right = settings.touchZoneRight.value
        )

        val currentSpeech = speechState.value
        val speechForBook = currentSpeech.bookId == state.value.book.id &&
                currentSpeech.error == null
        val speechSegment = currentSpeech.currentSegment
        val speechHighlight = speechSegment
            ?.takeIf {
                speechForBook &&
                        it.pageIndex == null &&
                        it.itemIndex in state.value.text.indices
            }
            ?.let { SpeechHighlight(it.itemIndex, it.start, it.end) }
        val speechAutoScroll = speechForBook && speechSegment?.pageIndex == null

        ReaderContent(
            book = state.value.book,
            text = state.value.text,
            bottomSheet = state.value.bottomSheet,
            drawer = state.value.drawer,
            listState = listState,
            currentChapter = state.value.currentChapter,
            nestedScrollConnection = nestedScrollConnection.value,
            fastColorPresetChange = settings.fastColorPresetChange.value,
            perceptionExpander = settings.perceptionExpander.value,
            perceptionExpanderPadding = perceptionExpanderPadding,
            perceptionExpanderThickness = perceptionExpanderThickness,
            horizontalLimiter = settings.horizontalLimiter.value,
            horizontalLimiterHeight = horizontalLimiterHeight,
            horizontalLimiterVerticalOffset = settings.horizontalLimiterVerticalOffset.value,
            horizontalLimiterRuler = settings.horizontalLimiterRuler.value,
            horizontalLimiterRulerThickness = horizontalLimiterRulerThickness,
            horizontalLimiterDimming = settings.horizontalLimiterDimming.value,
            currentChapterProgress = state.value.currentChapterProgress,
            isLoading = state.value.isLoading,
            textExtractionProgress = state.value.textExtractionProgress,
            errorMessage = state.value.errorMessage,
            showPdfModeDialog = state.value.showPdfModeDialog,
            pdfUri = state.value.pdfUri,
            pdfPage = state.value.book.pdfPage,
            pdfNavigationRequest = state.value.pdfNavigationRequest,
            pdfPageCount = state.value.pdfPageCount,
            isPdfViewerLoading = state.value.isPdfViewerLoading,
            pdfViewerError = state.value.pdfViewerError,
            showPdfSearch = state.value.showPdfSearch,
            pdfSearchQuery = state.value.pdfSearchQuery,
            pdfSearchResults = state.value.pdfSearchResults,
            isPdfSearching = state.value.isPdfSearching,
            pdfSearchProgress = state.value.pdfSearchProgress,
            pdfSearchError = state.value.pdfSearchError,
            notes = state.value.notes,
            editingNote = state.value.editingNote,
            bookmarks = state.value.bookmarks,
            showTextSearch = state.value.showTextSearch,
            textSearchQuery = state.value.textSearchQuery,
            textSearchResults = state.value.textSearchResults,
            isTextSearching = state.value.isTextSearching,
            loadPdfWordBoxes = screenModel::getPdfWordBoxes,
            selectPdfMode = screenModel::onEvent,
            dismissPdfModeDialog = screenModel::onEvent,
            showPdfModeDialogAction = screenModel::onEvent,
            pdfPageChanged = screenModel::onEvent,
            pdfViewerInitialized = screenModel::onEvent,
            estimatedMinutesLeftChanged = screenModel::onEvent,
            showPdfSearchAction = screenModel::onEvent,
            pdfMenuVisibility = screenModel::onEvent,
            dismissPdfSearch = screenModel::onEvent,
            pdfSearchQueryChanged = screenModel::onEvent,
            selectPdfSearchResult = screenModel::onEvent,
            checkpoints = state.value.checkpoints,
            showMenu = state.value.showMenu,
            lockMenu = state.value.lockMenu,
            contentPadding = contentPadding,
            verticalPadding = verticalPadding,
            horizontalGesture = settings.horizontalGesture.value,
            horizontalGestureScroll = settings.horizontalGestureScroll.value,
            horizontalGestureSensitivity = horizontalGestureSensitivity,
            horizontalGestureAlphaAnim = settings.horizontalGestureAlphaAnim.value,
            horizontalGesturePullAnim = settings.horizontalGesturePullAnim.value,
            horizontalGestureDisableScrolling = settings.horizontalGestureDisableScrolling.value,
            touchZones = touchZones,
            sessionGeneration = sessionGeneration,
            highlightedReading = settings.highlightedReading.value,
            highlightedReadingThickness = highlightedReadingThickness,
            progress = progress,
            progressBar = settings.progressBar.value,
            progressBarPadding = progressBarPadding,
            progressBarAlignment = settings.progressBarAlignment.value,
            progressBarFontSize = progressBarFontSize,
            paragraphHeight = paragraphHeight,
            sidePadding = sidePadding,
            bottomBarPadding = bottomBarPadding,
            backgroundColor = backgroundColor.value,
            fontColor = fontColor.value,
            images = settings.images.value,
            imagesCaptions = settings.imagesCaptions.value,
            imagesCornersRoundness = imagesCornersRoundness,
            imagesAlignment = settings.imagesAlignment.value,
            imagesWidth = imagesWidth,
            imagesColorEffects = imagesColorEffects,
            fontFamily = settings.fontFamily.value,
            lineHeight = lineHeight,
            fontThickness = settings.fontThickness.value,
            fontStyle = fontStyle,
            chapterTitleAlignment = settings.chapterTitleAlignment.value,
            textAlignment = settings.textAlignment.value,
            horizontalAlignment = horizontalAlignment,
            fontSize = settings.fontSize.value.sp,
            letterSpacing = letterSpacing,
            paragraphIndentation = paragraphIndentation,
            doubleClickTranslation = settings.doubleClickTranslation.value,
            switchColorPreset = settingsModel::onEvent,
            leave = screenModel::onEvent,
            restoreCheckpoint = screenModel::onEvent,
            scroll = screenModel::onEvent,
            changeProgress = screenModel::onEvent,
            menuVisibility = screenModel::onEvent,
            openShareApp = screenModel::onEvent,
            openWebBrowser = screenModel::onEvent,
            openTranslator = screenModel::onEvent,
            openDictionary = screenModel::onEvent,
            addTextNote = screenModel::onEvent,
            addPdfNote = screenModel::onEvent,
            saveNote = screenModel::onEvent,
            deleteNote = screenModel::onEvent,
            editNote = screenModel::onEvent,
            dismissNoteEditor = screenModel::onEvent,
            selectNote = screenModel::onEvent,
            showNotesBottomSheet = screenModel::onEvent,
            exportNotes = screenModel::onEvent,
            addBookmark = screenModel::onEvent,
            selectBookmark = screenModel::onEvent,
            deleteBookmark = screenModel::onEvent,
            showBookmarksBottomSheet = screenModel::onEvent,
            speechHighlight = speechHighlight,
            speechAutoScroll = speechAutoScroll,
            showTtsSheet = screenModel::onEvent,
            showTextSearchAction = screenModel::onEvent,
            dismissTextSearch = screenModel::onEvent,
            textSearchQueryChanged = screenModel::onEvent,
            selectTextSearchResult = screenModel::onEvent,
            scrollToChapter = screenModel::onEvent,
            showSettingsBottomSheet = screenModel::onEvent,
            dismissBottomSheet = screenModel::onEvent,
            showChaptersDrawer = screenModel::onEvent,
            dismissDrawer = screenModel::onEvent,
            navigateBack = screenModel::onEvent,
            navigateToBookInfo = screenModel::onEvent
        )

        if (state.value.bottomSheet == ReaderScreen.TTS_BOTTOM_SHEET) {
            TtsBottomSheet(
                book = state.value.book,
                speechState = currentSpeech,
                onPlayPause = { screenModel.onEvent(ReaderEvent.OnTtsPlayPause) },
                onStop = { screenModel.onEvent(ReaderEvent.OnTtsStop) },
                onNextChapter = { screenModel.onEvent(ReaderEvent.OnTtsNextChapter) },
                onPreviousChapter = { screenModel.onEvent(ReaderEvent.OnTtsPreviousChapter) },
                onSetSpeed = { screenModel.onEvent(ReaderEvent.OnTtsSetSpeed(it)) },
                onSetVoice = { screenModel.onEvent(ReaderEvent.OnTtsSetVoice(it)) },
                onSetSleepTimer = { screenModel.onEvent(ReaderEvent.OnTtsSetSleepTimer(it)) },
                onRefreshEngine = { screenModel.onEvent(ReaderEvent.OnTtsRefreshEngine) },
                onDismiss = { screenModel.onEvent(ReaderEvent.OnDismissTtsSheet) }
            )
        }
    }
}
