/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.domain.model.library.LibraryGrouping
import ua.acclorite.book_story.presentation.library.model.SelectableBook
import ua.acclorite.book_story.ui.common.components.common.LazyVerticalGridWithScrollbar
import ua.acclorite.book_story.ui.common.data.ScrollbarData

@Composable
fun LibraryGridLayout(
    sections: List<LibraryBookSection>,
    grouping: LibraryGrouping,
    gridSize: Int,
    autoGridSize: Boolean,
    itemContent: @Composable (book: SelectableBook) -> Unit
) {
    val headers = sections.map { section -> sectionHeaderTitle(section, grouping) }
    LazyVerticalGridWithScrollbar(
        columns = if (autoGridSize) GridCells.Adaptive(120.dp)
        else GridCells.Fixed(gridSize.coerceAtLeast(1)),
        modifier = Modifier.fillMaxSize(),
        scrollbarSettings = ScrollbarData.primaryScrollbar,
        contentPadding = PaddingValues(8.dp)
    ) {
        sections.forEachIndexed { index, section ->
            val header = headers[index]
            if (header != null) {
                item(
                    key = librarySectionHeaderKey(section, grouping),
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    Box(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp)) {
                        LibrarySectionHeader(header)
                    }
                }
            }
            items(
                section.books,
                key = { it.data.id }
            ) { book ->
                Box(modifier = Modifier.animateItem()) {
                    itemContent(book)
                }
            }
        }
    }
}
