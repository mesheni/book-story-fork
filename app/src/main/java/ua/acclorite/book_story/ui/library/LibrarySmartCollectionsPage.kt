/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.LibrarySmartCollection
import ua.acclorite.book_story.domain.model.library.isSmartCollectionAvailable
import ua.acclorite.book_story.ui.common.components.settings.ChipsWithTitle
import ua.acclorite.book_story.ui.common.model.ListItem

@Composable
fun LibrarySmartCollectionsPage(
    activeSmartCollection: LibrarySmartCollection?,
    selectedTag: String?,
    availableTags: List<String>,
    hasReadingEstimates: Boolean,
    selectSmartCollection: (LibrarySmartCollection?) -> Unit,
    selectTag: (String?) -> Unit
) {
    val hasAnyEstimate = hasReadingEstimates
    val smartCollections = LibrarySmartCollection.entries.filter { collection ->
        collection != LibrarySmartCollection.LESS_THAN_HOUR || hasAnyEstimate
    }

    val allBooksChip = ListItem<LibrarySmartCollection?>(
        item = null,
        title = stringResource(id = R.string.smart_collection_all),
        selected = activeSmartCollection == null
    )
    val smartChips: List<ListItem<LibrarySmartCollection?>> = listOf(allBooksChip) +
            smartCollections.map { collection ->
                ListItem<LibrarySmartCollection?>(
                    item = collection,
                    title = stringResource(
                        id = when (collection) {
                            LibrarySmartCollection.LONG_UNOPENED -> R.string.smart_collection_long_unopened
                            LibrarySmartCollection.WITH_NOTES -> R.string.smart_collection_with_notes
                            LibrarySmartCollection.LESS_THAN_HOUR -> R.string.smart_collection_less_than_hour
                        }
                    ),
                    selected = activeSmartCollection == collection
                )
            }
    val allTagsChip = ListItem<String?>(
        item = null,
        title = stringResource(id = R.string.tags_filter_all),
        selected = selectedTag == null
    )
    val tagChips: List<ListItem<String?>> = listOf(allTagsChip) +
            availableTags.map { tag ->
                ListItem<String?>(
                    item = tag,
                    title = tag,
                    selected = selectedTag == tag
                )
            }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        ChipsWithTitle<LibrarySmartCollection?>(
            title = stringResource(id = R.string.smart_collections_title),
            chips = smartChips,
            onClick = { selectSmartCollection(it) }
        )

        if (availableTags.isNotEmpty()) {
            ChipsWithTitle<String?>(
                title = stringResource(id = R.string.tags_filter_title),
                chips = tagChips,
                onClick = { selectTag(it) }
            )
        }
    }
}
