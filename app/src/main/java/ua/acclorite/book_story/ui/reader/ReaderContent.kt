/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.reader

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import ua.acclorite.book_story.core.BottomSheet
import ua.acclorite.book_story.core.Drawer
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.bookmark.Bookmark
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.reader.PdfWord
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.reader.PdfSearchResult
import ua.acclorite.book_story.domain.model.reader.TextSearchResult
import ua.acclorite.book_story.domain.model.reader.ReaderText.Chapter
import ua.acclorite.book_story.domain.model.reader.ReaderTouchZones
import ua.acclorite.book_story.presentation.reader.ReaderEvent
import ua.acclorite.book_story.presentation.reader.model.Checkpoint
import ua.acclorite.book_story.presentation.reader.model.ReaderFontThickness
import ua.acclorite.book_story.presentation.reader.model.ReaderHorizontalGesture
import ua.acclorite.book_story.presentation.reader.model.ReaderTextAlignment
import ua.acclorite.book_story.presentation.settings.SettingsEvent
import ua.acclorite.book_story.ui.reader.model.FontWithName
import ua.acclorite.book_story.ui.theme.model.HorizontalAlignment

@Composable
fun ReaderContent(
    book: Book,
    text: List<ReaderText>,
    bottomSheet: BottomSheet?,
    drawer: Drawer?,
    listState: LazyListState,
    currentChapter: Chapter?,
    nestedScrollConnection: NestedScrollConnection,
    fastColorPresetChange: Boolean,
    perceptionExpander: Boolean,
    perceptionExpanderPadding: Dp,
    perceptionExpanderThickness: Dp,
    horizontalLimiter: Boolean,
    horizontalLimiterHeight: Dp,
    horizontalLimiterVerticalOffset: Float,
    horizontalLimiterRulerThickness: Dp,
    horizontalLimiterRuler: Boolean,
    horizontalLimiterDimming: Float,
    currentChapterProgress: Float,
    isLoading: Boolean,
    textExtractionProgress: Float?,
    errorMessage: UIText?,
    showPdfModeDialog: Boolean,
    pdfUri: String?,
    pdfPage: Int,
    pdfNavigationRequest: Int,
    pdfPageCount: Int,
    isPdfViewerLoading: Boolean,
    pdfViewerError: String?,
    showPdfSearch: Boolean,
    pdfSearchQuery: String,
    pdfSearchResults: List<PdfSearchResult>,
    isPdfSearching: Boolean,
    pdfSearchProgress: Float?,
    pdfSearchError: String?,
    notes: List<Note>,
    editingNote: Note?,
    bookmarks: List<Bookmark>,
    showTextSearch: Boolean,
    textSearchQuery: String,
    textSearchResults: List<TextSearchResult>,
    isTextSearching: Boolean,
    loadPdfWordBoxes: suspend (Int) -> List<PdfWord>?,
    selectPdfMode: (ReaderEvent.OnSelectPdfMode) -> Unit,
    dismissPdfModeDialog: (ReaderEvent.OnDismissPdfModeDialog) -> Unit,
    showPdfModeDialogAction: (ReaderEvent.OnShowPdfModeDialog) -> Unit,
    pdfPageChanged: (ReaderEvent.OnPdfPageChanged) -> Unit,
    pdfViewerInitialized: (ReaderEvent.OnPdfViewerInitialized) -> Unit,
    estimatedMinutesLeftChanged: (ReaderEvent.OnEstimatedMinutesLeft) -> Unit,
    showPdfSearchAction: (ReaderEvent.OnShowPdfSearch) -> Unit,
    pdfMenuVisibility: (ReaderEvent.OnMenuVisibility) -> Unit,
    dismissPdfSearch: (ReaderEvent.OnDismissPdfSearch) -> Unit,
    pdfSearchQueryChanged: (ReaderEvent.OnPdfSearchQueryChanged) -> Unit,
    selectPdfSearchResult: (ReaderEvent.OnSelectPdfSearchResult) -> Unit,
    checkpoints: List<Checkpoint>,
    showMenu: Boolean,
    lockMenu: Boolean,
    contentPadding: PaddingValues,
    verticalPadding: Dp,
    horizontalGesture: ReaderHorizontalGesture,
    horizontalGestureScroll: Float,
    horizontalGestureSensitivity: Dp,
    horizontalGestureAlphaAnim: Boolean,
    horizontalGesturePullAnim: Boolean,
    horizontalGestureDisableScrolling: Boolean,
    touchZones: ReaderTouchZones,
    sessionGeneration: Int,
    highlightedReading: Boolean,
    highlightedReadingThickness: FontWeight,
    progress: String,
    progressBar: Boolean,
    progressBarPadding: Dp,
    progressBarAlignment: HorizontalAlignment,
    progressBarFontSize: TextUnit,
    paragraphHeight: Dp,
    sidePadding: Dp,
    bottomBarPadding: Dp,
    backgroundColor: Color,
    fontColor: Color,
    images: Boolean,
    imagesCaptions: Boolean,
    imagesCornersRoundness: Dp,
    imagesAlignment: HorizontalAlignment,
    imagesWidth: Float,
    imagesColorEffects: ColorFilter?,
    fontFamily: FontWithName,
    lineHeight: TextUnit,
    fontThickness: ReaderFontThickness,
    fontStyle: FontStyle,
    chapterTitleAlignment: ReaderTextAlignment,
    textAlignment: ReaderTextAlignment,
    horizontalAlignment: Alignment.Horizontal,
    fontSize: TextUnit,
    letterSpacing: TextUnit,
    paragraphIndentation: TextUnit,
    doubleClickTranslation: Boolean,
    switchColorPreset: (SettingsEvent.OnSwitchColorPreset) -> Unit,
    menuVisibility: (ReaderEvent.OnMenuVisibility) -> Unit,
    leave: (ReaderEvent.OnLeave) -> Unit,
    restoreCheckpoint: (ReaderEvent.OnRestoreCheckpoint) -> Unit,
    scroll: (ReaderEvent.OnScroll) -> Unit,
    changeProgress: (ReaderEvent.OnChangeProgress) -> Unit,
    openShareApp: (ReaderEvent.OnOpenShareApp) -> Unit,
    openWebBrowser: (ReaderEvent.OnOpenWebBrowser) -> Unit,
    openTranslator: (ReaderEvent.OnOpenTranslator) -> Unit,
    openDictionary: (ReaderEvent.OnOpenDictionary) -> Unit,
    addTextNote: (ReaderEvent.OnAddTextNote) -> Unit,
    addPdfNote: (ReaderEvent.OnAddPdfNote) -> Unit,
    saveNote: (ReaderEvent.OnSaveNote) -> Unit,
    deleteNote: (ReaderEvent.OnDeleteNote) -> Unit,
    editNote: (ReaderEvent.OnEditNote) -> Unit,
    dismissNoteEditor: (ReaderEvent.OnDismissNoteEditor) -> Unit,
    selectNote: (ReaderEvent.OnSelectNote) -> Unit,
    showNotesBottomSheet: (ReaderEvent.OnShowNotesBottomSheet) -> Unit,
    exportNotes: (ReaderEvent.OnExportNotes) -> Unit,
    addBookmark: (ReaderEvent.OnAddBookmark) -> Unit,
    selectBookmark: (ReaderEvent.OnSelectBookmark) -> Unit,
    deleteBookmark: (ReaderEvent.OnDeleteBookmark) -> Unit,
    showBookmarksBottomSheet: (ReaderEvent.OnShowBookmarksBottomSheet) -> Unit,
    speechHighlight: SpeechHighlight?,
    speechAutoScroll: Boolean,
    showTtsSheet: (ReaderEvent.OnShowTtsSheet) -> Unit,
    showTextSearchAction: (ReaderEvent.OnShowTextSearch) -> Unit,
    dismissTextSearch: (ReaderEvent.OnDismissTextSearch) -> Unit,
    textSearchQueryChanged: (ReaderEvent.OnTextSearchQueryChanged) -> Unit,
    selectTextSearchResult: (ReaderEvent.OnSelectTextSearchResult) -> Unit,
    scrollToChapter: (ReaderEvent.OnScrollToChapter) -> Unit,
    showSettingsBottomSheet: (ReaderEvent.OnShowSettingsBottomSheet) -> Unit,
    dismissBottomSheet: (ReaderEvent.OnDismissBottomSheet) -> Unit,
    showChaptersDrawer: (ReaderEvent.OnShowChaptersDrawer) -> Unit,
    dismissDrawer: (ReaderEvent.OnDismissDrawer) -> Unit,
    navigateToBookInfo: (ReaderEvent.OnNavigateToBookInfo) -> Unit,
    navigateBack: (ReaderEvent.OnNavigateBack) -> Unit
) {
    if (showPdfModeDialog) {
        PdfModeDialog(
            onSelect = { mode ->
                selectPdfMode(ReaderEvent.OnSelectPdfMode(mode))
            },
            onDismiss = {
                dismissPdfModeDialog(ReaderEvent.OnDismissPdfModeDialog)
            }
        )
    }

    ReaderBottomSheet(
        bottomSheet = bottomSheet,
        isPdfText = book.filePath.endsWith(".pdf", true) && book.pdfOpenMode == PdfOpenMode.TEXT,
        notes = notes,
        bookmarks = bookmarks,
        text = text,
        menuVisibility = menuVisibility,
        selectNote = selectNote,
        editNote = editNote,
        exportNotes = exportNotes,
        addBookmark = addBookmark,
        selectBookmark = selectBookmark,
        deleteBookmark = deleteBookmark,
        dismissBottomSheet = dismissBottomSheet
    )

    editingNote?.let { note ->
        NoteEditorDialog(
            note = note,
            saveNote = saveNote,
            deleteNote = deleteNote,
            dismiss = dismissNoteEditor
        )
    }

    if (showTextSearch) {
        TextSearchDialog(
            query = textSearchQuery,
            results = textSearchResults,
            isSearching = isTextSearching,
            onQueryChange = { textSearchQueryChanged(ReaderEvent.OnTextSearchQueryChanged(it)) },
            onDismiss = { dismissTextSearch(ReaderEvent.OnDismissTextSearch) },
            onSelectResult = { selectTextSearchResult(ReaderEvent.OnSelectTextSearchResult(it)) }
        )
    }

    if (book.pdfOpenMode == PdfOpenMode.NATIVE_PDF) {
        PdfViewerScaffold(
            book = book,
            uri = pdfUri,
            initialPage = pdfPage,
            navigationRequest = pdfNavigationRequest,
            pageCount = pdfPageCount,
            isLoading = isPdfViewerLoading,
            viewerError = pdfViewerError,
            showMenu = showMenu,
            lockMenu = lockMenu,
            notes = notes,
            loadPdfWordBoxes = loadPdfWordBoxes,
            leave = leave,
            navigateBack = navigateBack,
            showPdfModeDialog = showPdfModeDialogAction,
            showNotesBottomSheet = showNotesBottomSheet,
            showBookmarksBottomSheet = showBookmarksBottomSheet,
            showTtsSheet = showTtsSheet,
            onPageChanged = pdfPageChanged,
            onViewerInitialized = pdfViewerInitialized,
            showPdfSearch = showPdfSearch,
            pdfSearchQuery = pdfSearchQuery,
            pdfSearchResults = pdfSearchResults,
            isPdfSearching = isPdfSearching,
            pdfSearchProgress = pdfSearchProgress,
            pdfSearchError = pdfSearchError,
            showPdfSearchAction = showPdfSearchAction,
            onToggleMenu = pdfMenuVisibility,
            dismissPdfSearch = dismissPdfSearch,
            pdfSearchQueryChanged = pdfSearchQueryChanged,
            selectPdfSearchResult = selectPdfSearchResult,
            addPdfNote = addPdfNote,
            openTranslator = openTranslator,
            openShareApp = openShareApp,
            touchZones = touchZones,
            sessionGeneration = sessionGeneration,
            onEstimatedMinutesLeft = estimatedMinutesLeftChanged
        )
    } else if (isLoading || errorMessage == null) {
        ReaderScaffold(
            book = book,
            text = text,
            listState = listState,
            currentChapter = currentChapter,
            nestedScrollConnection = nestedScrollConnection,
            fastColorPresetChange = fastColorPresetChange,
            perceptionExpander = perceptionExpander,
            perceptionExpanderPadding = perceptionExpanderPadding,
            perceptionExpanderThickness = perceptionExpanderThickness,
            horizontalLimiter = horizontalLimiter,
            horizontalLimiterHeight = horizontalLimiterHeight,
            horizontalLimiterVerticalOffset = horizontalLimiterVerticalOffset,
            horizontalLimiterRuler = horizontalLimiterRuler,
            horizontalLimiterRulerThickness = horizontalLimiterRulerThickness,
            horizontalLimiterDimming = horizontalLimiterDimming,
            currentChapterProgress = currentChapterProgress,
            isLoading = isLoading,
            textExtractionProgress = textExtractionProgress,
            checkpoints = checkpoints,
            notes = notes,
            showMenu = showMenu,
            lockMenu = lockMenu,
            contentPadding = contentPadding,
            verticalPadding = verticalPadding,
            horizontalGesture = horizontalGesture,
            horizontalGestureScroll = horizontalGestureScroll,
            horizontalGestureSensitivity = horizontalGestureSensitivity,
            horizontalGestureAlphaAnim = horizontalGestureAlphaAnim,
            horizontalGesturePullAnim = horizontalGesturePullAnim,
            horizontalGestureDisableScrolling = horizontalGestureDisableScrolling,
            touchZones = touchZones,
            highlightedReading = highlightedReading,
            highlightedReadingThickness = highlightedReadingThickness,
            speechHighlight = speechHighlight,
            speechAutoScroll = speechAutoScroll,
            progress = progress,
            progressBar = progressBar,
            progressBarPadding = progressBarPadding,
            progressBarAlignment = progressBarAlignment,
            progressBarFontSize = progressBarFontSize,
            paragraphHeight = paragraphHeight,
            sidePadding = sidePadding,
            bottomBarPadding = bottomBarPadding,
            backgroundColor = backgroundColor,
            fontColor = fontColor,
            images = images,
            imagesCaptions = imagesCaptions,
            imagesCornersRoundness = imagesCornersRoundness,
            imagesAlignment = imagesAlignment,
            imagesWidth = imagesWidth,
            imagesColorEffects = imagesColorEffects,
            fontFamily = fontFamily,
            lineHeight = lineHeight,
            fontThickness = fontThickness,
            fontStyle = fontStyle,
            chapterTitleAlignment = chapterTitleAlignment,
            textAlignment = textAlignment,
            horizontalAlignment = horizontalAlignment,
            fontSize = fontSize,
            letterSpacing = letterSpacing,
            paragraphIndentation = paragraphIndentation,
            doubleClickTranslation = doubleClickTranslation,
            switchColorPreset = switchColorPreset,
            addTextNote = addTextNote,
            showNotesBottomSheet = showNotesBottomSheet,
            showBookmarksBottomSheet = showBookmarksBottomSheet,
            showTextSearch = showTextSearchAction,
            menuVisibility = menuVisibility,
            leave = leave,
            restoreCheckpoint = restoreCheckpoint,
            scroll = scroll,
            changeProgress = changeProgress,
            openShareApp = openShareApp,
            openWebBrowser = openWebBrowser,
            openTranslator = openTranslator,
            openDictionary = openDictionary,
            showSettingsBottomSheet = showSettingsBottomSheet,
            showTtsSheet = showTtsSheet,
            showChaptersDrawer = showChaptersDrawer,
            navigateBack = navigateBack,
            navigateToBookInfo = navigateToBookInfo,
            togglePdfMode = {
                showPdfModeDialogAction(ReaderEvent.OnShowPdfModeDialog)
            }
        )
    } else {
        ReaderErrorPlaceholder(
            errorMessage = errorMessage,
            openPdfPages = if (book.filePath.endsWith(".pdf", true)) {
                { selectPdfMode(ReaderEvent.OnSelectPdfMode(PdfOpenMode.NATIVE_PDF)) }
            } else null,
            leave = leave,
            navigateToBookInfo = navigateToBookInfo,
            navigateBack = navigateBack
        )
    }

    ReaderDrawer(
        drawer = drawer,
        chapters = remember(text) { text.filterIsInstance<Chapter>() },
        currentChapter = currentChapter,
        currentChapterProgress = currentChapterProgress,
        scrollToChapter = scrollToChapter,
        dismissDrawer = dismissDrawer
    )

    ReaderBackHandler(
        leave = leave,
        navigateBack = navigateBack
    )
}

@Composable
private fun PdfModeDialog(
    onSelect: (PdfOpenMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(ua.acclorite.book_story.R.string.open_pdf_mode_title)) },
        text = {
            androidx.compose.foundation.layout.Column {
                TextButton(
                    onClick = { onSelect(PdfOpenMode.TEXT) }
                ) {
                    Text(stringResource(ua.acclorite.book_story.R.string.open_pdf_as_text))
                }
                TextButton(
                    onClick = { onSelect(PdfOpenMode.NATIVE_PDF) }
                ) {
                    Text(stringResource(ua.acclorite.book_story.R.string.open_pdf_as_pages))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(ua.acclorite.book_story.R.string.cancel))
            }
        }
    )
}
