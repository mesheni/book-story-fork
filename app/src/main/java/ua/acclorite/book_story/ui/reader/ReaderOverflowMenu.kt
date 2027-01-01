/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import ua.acclorite.book_story.R
import ua.acclorite.book_story.ui.common.components.common.IconButton

internal data class ReaderOverflowMenuItem(
    val icon: ImageVector,
    @StringRes val title: Int,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * "More actions" button for reader top bars.
 * Keeps secondary actions inside a drop-down menu so the top bar never
 * overflows on narrow screens.
 */
@Composable
internal fun ReaderOverflowMenu(
    enabled: Boolean,
    items: List<ReaderOverflowMenuItem>,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = R.string.more_content_desc,
            disableOnClick = false,
            enabled = enabled
        ) {
            expanded = true
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(stringResource(item.title)) },
                    leadingIcon = {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null
                        )
                    },
                    enabled = item.enabled,
                    onClick = {
                        expanded = false
                        item.onClick()
                    }
                )
            }
        }
    }
}
