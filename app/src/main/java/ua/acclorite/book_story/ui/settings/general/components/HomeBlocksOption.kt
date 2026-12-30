/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.settings.general.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.home.normalizeHomeBlockOrder
import ua.acclorite.book_story.ui.common.components.common.StyledText
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import ua.acclorite.book_story.ui.home.descriptionRes
import ua.acclorite.book_story.ui.home.titleRes
import ua.acclorite.book_story.ui.settings.components.SettingsSubcategoryTitle

@Composable
fun HomeBlocksOption() {
    val settings = LocalSettings.current
    val orderValue = settings.homeBlockOrder.value
    val hiddenValue = settings.homeHiddenBlocks.value
    val order = remember(orderValue) {
        normalizeHomeBlockOrder(orderValue)
    }
    val hidden = remember(hiddenValue) {
        hiddenValue.toSet()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        SettingsSubcategoryTitle(
            title = stringResource(id = R.string.home_blocks_option),
            padding = 0.dp
        )

        order.forEachIndexed { index, block ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    StyledText(
                        text = stringResource(id = block.titleRes()),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    StyledText(
                        text = stringResource(id = block.descriptionRes()),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }

                IconButton(
                    enabled = index > 0,
                    onClick = {
                        val reordered = order.toMutableList()
                        val item = reordered.removeAt(index)
                        reordered.add(index - 1, item)
                        settings.homeBlockOrder.update(reordered.map { it.id })
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = stringResource(id = R.string.move_up_content_desc)
                    )
                }

                IconButton(
                    enabled = index < order.lastIndex,
                    onClick = {
                        val reordered = order.toMutableList()
                        val item = reordered.removeAt(index)
                        reordered.add(index + 1, item)
                        settings.homeBlockOrder.update(reordered.map { it.id })
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(id = R.string.move_down_content_desc)
                    )
                }

                Spacer(Modifier.width(4.dp))

                Switch(
                    checked = block.id !in hidden,
                    onCheckedChange = { checked ->
                        val updated = if (checked) hidden - block.id else hidden + block.id
                        settings.homeHiddenBlocks.update(updated.toList())
                    }
                )
            }
        }
    }
}
