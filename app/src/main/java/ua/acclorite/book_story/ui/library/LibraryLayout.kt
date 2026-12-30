/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.LibraryGrouping
import ua.acclorite.book_story.presentation.library.model.LibraryLayout
import ua.acclorite.book_story.presentation.library.model.SelectableBook
import ua.acclorite.book_story.ui.common.components.common.StyledText
import java.util.Locale

data class LibraryBookSection(
    val title: String?,
    val books: List<SelectableBook>
)

internal fun librarySectionHeaderKey(
    section: LibraryBookSection,
    grouping: LibraryGrouping
): String = if (section.title == null) {
    "header:fallback:${grouping.name}"
} else {
    "header:named:${section.title.lowercase(Locale.ROOT)}"
}

@Composable
internal fun sectionHeaderTitle(
    section: LibraryBookSection,
    grouping: LibraryGrouping
): String? = section.title ?: when (grouping) {
    LibraryGrouping.NONE -> null
    LibraryGrouping.AUTHOR -> stringResource(id = R.string.unknown_author)
    LibraryGrouping.SERIES -> stringResource(id = R.string.no_series)
}

@Composable
internal fun LibrarySectionHeader(title: String) {
    StyledText(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            color = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
fun LibraryLayout(
    sections: List<LibraryBookSection>,
    grouping: LibraryGrouping,
    layout: LibraryLayout,
    gridSize: Int,
    autoGridSize: Boolean,
    itemContent: @Composable (book: SelectableBook) -> Unit
) {
    when (layout) {
        LibraryLayout.LIST -> {
            LibraryListLayout(
                sections = sections,
                grouping = grouping,
                itemContent = itemContent
            )
        }

        LibraryLayout.GRID -> {
            LibraryGridLayout(
                sections = sections,
                grouping = grouping,
                gridSize = gridSize,
                autoGridSize = autoGridSize,
                itemContent = itemContent
            )
        }
    }
}
