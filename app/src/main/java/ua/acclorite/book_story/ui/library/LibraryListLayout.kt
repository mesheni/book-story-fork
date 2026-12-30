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
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.domain.model.library.LibraryGrouping
import ua.acclorite.book_story.presentation.library.model.SelectableBook
import ua.acclorite.book_story.ui.common.components.common.LazyColumnWithScrollbar
import ua.acclorite.book_story.ui.common.data.ScrollbarData

@Composable
fun LibraryListLayout(
    sections: List<LibraryBookSection>,
    grouping: LibraryGrouping,
    itemContent: @Composable (book: SelectableBook) -> Unit
) {
    val headers = sections.map { section -> sectionHeaderTitle(section, grouping) }
    LazyColumnWithScrollbar(
        modifier = Modifier.fillMaxSize(),
        scrollbarSettings = ScrollbarData.primaryScrollbar,
        contentPadding = PaddingValues(8.dp)
    ) {
        sections.forEachIndexed { index, section ->
            val header = headers[index]
            if (header != null) {
                item(key = librarySectionHeaderKey(section, grouping)) {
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
