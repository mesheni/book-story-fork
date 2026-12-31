/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import ua.acclorite.book_story.domain.model.reader.ReaderText.Text
import ua.acclorite.book_story.presentation.reader.ReaderEvent
import ua.acclorite.book_story.presentation.reader.model.ReaderFontThickness
import ua.acclorite.book_story.presentation.reader.model.ReaderTextAlignment
import ua.acclorite.book_story.ui.common.components.common.StyledText
import ua.acclorite.book_story.ui.common.helpers.noRippleClickable
import ua.acclorite.book_story.ui.reader.model.FontWithName

/** A note highlight range inside one paragraph. */
data class NoteHighlight(
    val start: Int,
    val end: Int,
    val color: Color
)

@Composable
fun LazyItemScope.ReaderLayoutTextParagraph(
    paragraph: Text,
    showMenu: Boolean,
    fontFamily: FontWithName,
    fontColor: Color,
    lineHeight: TextUnit,
    fontThickness: ReaderFontThickness,
    fontStyle: FontStyle,
    textAlignment: ReaderTextAlignment,
    horizontalAlignment: Alignment.Horizontal,
    fontSize: TextUnit,
    letterSpacing: TextUnit,
    sidePadding: Dp,
    paragraphIndentation: TextUnit,
    doubleClickTranslation: Boolean,
    highlightedReading: Boolean,
    highlightedReadingThickness: FontWeight,
    noteHighlights: List<NoteHighlight>,
    speechHighlight: SpeechHighlight?,
    onSpeechHighlightLayout: (SpeechHighlight, Float, Float) -> Unit,
    toolbarHidden: Boolean,
    touchZonesEnabled: Boolean,
    onTouchZoneTap: (Float) -> Unit,
    openTranslator: (ReaderEvent.OnOpenTranslator) -> Unit,
    menuVisibility: (ReaderEvent.OnMenuVisibility) -> Unit
) {
    var speechLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    LaunchedEffect(speechHighlight, speechLayoutResult) {
        val highlight = speechHighlight ?: return@LaunchedEffect
        val layout = speechLayoutResult ?: return@LaunchedEffect
        val lineLength = paragraph.line.length
        if (lineLength <= 0 || highlight.start >= lineLength) return@LaunchedEffect
        val start = highlight.start.coerceAtLeast(0)
        val endExclusive = highlight.end.coerceIn(start + 1, lineLength)
        val top = layout.getBoundingBox(start).top
        val bottom = layout.getBoundingBox(endExclusive - 1).bottom
        onSpeechHighlightLayout(highlight, top, bottom)
    }

    val speechHighlightColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    val styledLine = remember(paragraph.line, noteHighlights, speechHighlight, speechHighlightColor) {
        if (noteHighlights.isEmpty() && speechHighlight == null) {
            paragraph.line
        } else {
            AnnotatedString.Builder().apply {
                append(paragraph.line)
                speechHighlight?.let { highlight ->
                    addStyle(
                        SpanStyle(background = speechHighlightColor),
                        highlight.start.coerceIn(0, paragraph.line.length),
                        highlight.end.coerceIn(0, paragraph.line.length)
                    )
                }
                noteHighlights.forEach { highlight ->
                    addStyle(
                        SpanStyle(background = highlight.color.copy(alpha = 0.4f)),
                        highlight.start.coerceIn(0, paragraph.line.length),
                        highlight.end.coerceIn(0, paragraph.line.length)
                    )
                }
            }.toAnnotatedString()
        }
    }

    val xInRoot = remember { mutableFloatStateOf(0f) }
    val currentOnTouchZoneTap = rememberUpdatedState(onTouchZoneTap)
    val textModifier = when {
        doubleClickTranslation && toolbarHidden && touchZonesEnabled -> {
            Modifier
                .onGloballyPositioned { coordinates ->
                    xInRoot.floatValue = coordinates.positionInRoot().x
                }
                .pointerInput(paragraph.line, touchZonesEnabled, doubleClickTranslation, toolbarHidden) {
                    detectTapGestures(
                        onDoubleTap = {
                            openTranslator(
                                ReaderEvent.OnOpenTranslator(
                                    textToTranslate = paragraph.line.text,
                                    translateWholeParagraph = true
                                )
                            )
                        },
                        onTap = { offset ->
                            currentOnTouchZoneTap.value(xInRoot.floatValue + offset.x)
                        }
                    )
                }
        }
        doubleClickTranslation && toolbarHidden -> {
            Modifier.noRippleClickable(
                onDoubleClick = {
                    openTranslator(
                        ReaderEvent.OnOpenTranslator(
                            textToTranslate = paragraph.line.text,
                            translateWholeParagraph = true
                        )
                    )
                },
                onClick = {
                    menuVisibility(
                        ReaderEvent.OnMenuVisibility(
                            show = !showMenu,
                            saveCheckpoint = true
                        )
                    )
                }
            )
        }
        else -> Modifier
    }

    Column(
        modifier = Modifier
            .animateItem(fadeInSpec = null, fadeOutSpec = null)
            .fillMaxWidth()
            .padding(horizontal = sidePadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = horizontalAlignment
    ) {
        StyledText(
            text = styledLine,
            modifier = textModifier,
            style = TextStyle(
                fontFamily = fontFamily.font,
                fontWeight = fontThickness.thickness,
                textAlign = textAlignment.textAlignment,
                textIndent = TextIndent(firstLine = paragraphIndentation),
                fontStyle = fontStyle,
                letterSpacing = letterSpacing,
                fontSize = fontSize,
                lineHeight = lineHeight,
                color = fontColor,
                lineBreak = LineBreak.Paragraph
            ),
            highlightText = highlightedReading,
            highlightThickness = highlightedReadingThickness,
            onTextLayout = { speechLayoutResult = it }
        )
    }
}