/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.reader

enum class TouchZoneAction {
    MENU,
    PREVIOUS,
    NEXT,
    NONE
}

data class ReaderTouchZones(
    val enabled: Boolean,
    val left: TouchZoneAction,
    val center: TouchZoneAction,
    val right: TouchZoneAction
)

val DEFAULT_TOUCH_ZONES = ReaderTouchZones(
    enabled = false,
    left = TouchZoneAction.PREVIOUS,
    center = TouchZoneAction.MENU,
    right = TouchZoneAction.NEXT
)

/**
 * Resolves a tap [x] coordinate to its configured action.
 * Returns null when touch zones are disabled or unavailable.
 */
fun resolveTouchZone(
    x: Float,
    width: Float,
    zones: ReaderTouchZones
): TouchZoneAction? {
    if (!zones.enabled || width <= 0f || !width.isFinite() || !x.isFinite()) return null
    val fraction = (x / width).coerceIn(0f, 1f)
    val action = when {
        fraction < 1f / 3f -> zones.left
        fraction < 2f / 3f -> zones.center
        else -> zones.right
    }
    return action.takeUnless { it == TouchZoneAction.NONE }
}
