/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.reader

import android.os.Build
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.reader.ReaderText
import ua.acclorite.book_story.domain.model.reader.ReaderTouchZones
import ua.acclorite.book_story.domain.model.reader.TouchZoneAction
import ua.acclorite.book_story.domain.model.reader.resolveTouchZone
import ua.acclorite.book_story.presentation.reader.ReaderEvent
import ua.acclorite.book_story.presentation.reader.model.NoteAnchorMatcher
import ua.acclorite.book_story.presentation.reader.model.ReaderFontThickness
import ua.acclorite.book_story.presentation.reader.model.ReaderHorizontalGesture
import ua.acclorite.book_story.presentation.reader.model.ReaderTextAlignment
import ua.acclorite.book_story.ui.common.components.common.AnimatedVisibility
import ua.acclorite.book_story.ui.common.components.common.LazyColumnWithScrollbar
import ua.acclorite.book_story.ui.common.components.common.SelectionContainer
import ua.acclorite.book_story.ui.common.components.common.SpacedItem
import ua.acclorite.book_story.ui.common.helpers.LocalActivity
import ua.acclorite.book_story.ui.common.helpers.noRippleClickable
import ua.acclorite.book_story.ui.common.helpers.showToast
import ua.acclorite.book_story.ui.reader.model.FontWithName
import ua.acclorite.book_story.ui.theme.model.HorizontalAlignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

@Composable
fun ReaderLayout(
    text: List<ReaderText>,
    isPdfText: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    verticalPadding: Dp,
    horizontalGesture: ReaderHorizontalGesture,
    horizontalGestureScroll: Float,
    horizontalGestureSensitivity: Dp,
    horizontalGestureAlphaAnim: Boolean,
    horizontalGesturePullAnim: Boolean,
    horizontalGestureDisableScrolling: Boolean,
    touchZones: ReaderTouchZones,
    highlightedReading: Boolean,
    highlightedReadingThickness: FontWeight,
    speechHighlight: SpeechHighlight?,
    speechAutoScroll: Boolean,
    progress: String,
    progressBar: Boolean,
    progressBarPadding: Dp,
    progressBarAlignment: HorizontalAlignment,
    progressBarFontSize: TextUnit,
    paragraphHeight: Dp,
    sidePadding: Dp,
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
    isLoading: Boolean,
    notes: List<Note>,
    showMenu: Boolean,
    menuVisibility: (ReaderEvent.OnMenuVisibility) -> Unit,
    addTextNote: (ReaderEvent.OnAddTextNote) -> Unit,
    openShareApp: (ReaderEvent.OnOpenShareApp) -> Unit,
    openWebBrowser: (ReaderEvent.OnOpenWebBrowser) -> Unit,
    openTranslator: (ReaderEvent.OnOpenTranslator) -> Unit,
    openDictionary: (ReaderEvent.OnOpenDictionary) -> Unit
) {
    val activity = LocalActivity.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val showMenuState = rememberUpdatedState(showMenu)

    fun toggleMenu() {
        menuVisibility(
            ReaderEvent.OnMenuVisibility(
                show = !showMenuState.value,
                saveCheckpoint = true
            )
        )
    }

    fun handleTouchZoneTap(x: Float, width: Float) {
        when (resolveTouchZone(x, width, touchZones)) {
            TouchZoneAction.MENU, null -> toggleMenu()
            TouchZoneAction.PREVIOUS -> scope.launch {
                val step = (listState.layoutInfo.viewportSize.height
                    .takeIf { it > 0 } ?: 1000) * 0.85f
                listState.scrollBy(-step)
            }
            TouchZoneAction.NEXT -> scope.launch {
                val step = (listState.layoutInfo.viewportSize.height
                    .takeIf { it > 0 } ?: 1000) * 0.85f
                listState.scrollBy(step)
            }
            TouchZoneAction.NONE -> Unit
        }
    }

    // Char ranges to highlight per LazyColumn item, derived from anchored notes.
    // Regular books: stored anchors are exact, compute synchronously (no flicker).
    // PDF text: anchors are re-resolved in the background; the previous highlights
    // stay visible until the new ones are ready instead of resetting to empty.
    val directHighlights = remember(notes, isPdfText) {
        if (isPdfText) null else notes.flatMap { note ->
            note.segments.map { segment -> segment.listItemIndex to NoteHighlight(segment.start, segment.end, note.color) }
        }.groupBy({ it.first }, { it.second })
    }
    val resolvedPdfHighlights by produceState<Map<Int, List<NoteHighlight>>>(emptyMap(), notes, text, isPdfText) {
        if (!isPdfText) return@produceState
        value = withContext(Dispatchers.Default) {
            val context = currentCoroutineContext()
            val resolved = NoteAnchorMatcher.resolveAll(notes, text) { context.ensureActive() }
            notes.flatMap { note ->
                resolved[note.id].orEmpty().map { segment ->
                    segment.listItemIndex to NoteHighlight(segment.start, segment.end, note.color)
                }
            }.groupBy({ it.first }, { it.second })
        }
    }
    val noteHighlights = directHighlights ?: resolvedPdfHighlights

    var speechBounds by remember { mutableStateOf<SpeechBounds?>(null) }

    LaunchedEffect(speechHighlight, speechAutoScroll) {
        val highlight = speechHighlight ?: return@LaunchedEffect
        if (!speechAutoScroll || listState.isScrollInProgress) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == highlight.itemIndex }
        if (!visible) {
            listState.animateScrollToItem(highlight.itemIndex)
        }
        if (listState.isScrollInProgress) return@LaunchedEffect
        val (itemInfo, bounds) = snapshotFlow {
            val bounds = speechBounds?.takeIf {
                it.itemIndex == highlight.itemIndex &&
                        it.start == highlight.start &&
                        it.end == highlight.end
            } ?: return@snapshotFlow null
            val item = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == highlight.itemIndex } ?: return@snapshotFlow null
            item to bounds
        }.filterNotNull().first()
        val layoutInfo = listState.layoutInfo
        val margin = with(density) { 24.dp.toPx() }
        val top = itemInfo.offset + bounds.top
        val bottom = itemInfo.offset + bounds.bottom
        val viewportTop = layoutInfo.viewportStartOffset + margin
        val viewportBottom = layoutInfo.viewportEndOffset - margin
        val delta = when {
            bottom > viewportBottom -> bottom - viewportBottom
            top < viewportTop -> top - viewportTop
            else -> 0f
        }
        if (delta != 0f && !listState.isScrollInProgress) {
            listState.animateScrollBy(delta)
        }
    }

    SelectionContainer(
        onCopyRequested = {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                activity.getString(R.string.copied)
                    .showToast(context = activity, longToast = false)
            }
        },
        onShareRequested = { textToShare ->
            openShareApp(
                ReaderEvent.OnOpenShareApp(
                    textToShare = textToShare
                )
            )
        },
        onWebSearchRequested = { textToSearch ->
            openWebBrowser(
                ReaderEvent.OnOpenWebBrowser(
                    textToSearch = textToSearch
                )
            )
        },
        onTranslateRequested = { textToTranslate ->
            openTranslator(
                ReaderEvent.OnOpenTranslator(
                    textToTranslate = textToTranslate,
                    translateWholeParagraph = false
                )
            )
        },
        onDictionaryRequested = { textToDefine ->
            openDictionary(
                ReaderEvent.OnOpenDictionary(
                    textToDefine = textToDefine
                )
            )
        },
        onNoteRequested = { selectedText ->
            addTextNote(
                ReaderEvent.OnAddTextNote(
                    selectedText = selectedText
                )
            )
        }
    ) { toolbarHidden ->
        Column(
            Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .then(
                    if (!isLoading && toolbarHidden) {
                        if (touchZones.enabled) {
                            Modifier.pointerInput(touchZones) {
                                detectTapGestures { offset ->
                                    handleTouchZoneTap(offset.x, size.width.toFloat())
                                }
                            }
                        } else {
                            Modifier.noRippleClickable(onClick = { toggleMenu() })
                        }
                    } else Modifier
                )
                .padding(contentPadding)
                .padding(vertical = verticalPadding)
                .readerHorizontalGesture(
                    listState = listState,
                    horizontalGesture = horizontalGesture,
                    horizontalGestureScroll = horizontalGestureScroll,
                    horizontalGestureSensitivity = horizontalGestureSensitivity,
                    horizontalGestureAlphaAnim = horizontalGestureAlphaAnim,
                    horizontalGesturePullAnim = horizontalGesturePullAnim,
                    isLoading = isLoading
                )
        ) {
            LazyColumnWithScrollbar(
                state = listState,
                enableScrollbar = false,
                parentModifier = Modifier.weight(1f),
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !horizontalGestureDisableScrolling,
                contentPadding = PaddingValues(
                    top = (WindowInsets.displayCutout.asPaddingValues()
                        .calculateTopPadding() + paragraphHeight)
                        .coerceAtLeast(18.dp),
                    bottom = (WindowInsets.displayCutout.asPaddingValues()
                        .calculateBottomPadding() + paragraphHeight)
                        .coerceAtLeast(18.dp),
                )
            ) {
                itemsIndexed(
                    text,
                    key = { index, _ -> index }
                ) { index, entry ->
                    val previousEntry = text.getOrNull(index - 1)

                    when {
                        !images && (entry is ReaderText.Image || previousEntry is ReaderText.Image) -> return@itemsIndexed
                        !imagesCaptions && previousEntry is ReaderText.Image -> return@itemsIndexed
                        else -> {
                            SpacedItem(
                                index = index,
                                spacing = paragraphHeight
                            ) {
                                ReaderLayoutText(
                                    showMenu = showMenu,
                                    entry = entry,
                                    imagesCornersRoundness = imagesCornersRoundness,
                                    imagesAlignment = imagesAlignment,
                                    imagesWidth = imagesWidth,
                                    imagesColorEffects = imagesColorEffects,
                                    fontFamily = fontFamily,
                                    fontColor = fontColor,
                                    lineHeight = lineHeight,
                                    fontThickness = fontThickness,
                                    fontStyle = fontStyle,
                                    chapterTitleAlignment = chapterTitleAlignment,
                                    textAlignment = textAlignment,
                                    horizontalAlignment = horizontalAlignment,
                                    fontSize = fontSize,
                                    letterSpacing = letterSpacing,
                                    sidePadding = sidePadding,
                                    paragraphIndentation = paragraphIndentation,
                                    doubleClickTranslation = doubleClickTranslation,
                                    highlightedReading = highlightedReading,
                                    highlightedReadingThickness = highlightedReadingThickness,
                                    noteHighlights = noteHighlights[index].orEmpty(),
                                    speechHighlight = speechHighlight?.takeIf { it.itemIndex == index },
                                    onSpeechHighlightLayout = { highlight, top, bottom ->
                                        speechBounds = SpeechBounds(
                                            itemIndex = highlight.itemIndex,
                                            start = highlight.start,
                                            end = highlight.end,
                                            top = top,
                                            bottom = bottom
                                        )
                                    },
                                    toolbarHidden = toolbarHidden,
                                    touchZonesEnabled = touchZones.enabled,
                                    onTouchZoneTap = { rootX ->
                                        handleTouchZoneTap(rootX, view.width.toFloat())
                                    },
                                    openTranslator = openTranslator,
                                    menuVisibility = menuVisibility
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !showMenu && progressBar,
                enter = slideInVertically { it } + expandVertically(),
                exit = slideOutVertically { it } + shrinkVertically()
            ) {
                ReaderProgressBar(
                    progress = progress,
                    progressBarPadding = progressBarPadding,
                    progressBarAlignment = progressBarAlignment,
                    progressBarFontSize = progressBarFontSize,
                    fontColor = fontColor,
                    sidePadding = sidePadding
                )
            }
        }
    }
}
