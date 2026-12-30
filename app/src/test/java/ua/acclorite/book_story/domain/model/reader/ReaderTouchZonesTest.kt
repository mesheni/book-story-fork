/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderTouchZonesTest {
    private val zones = ReaderTouchZones(
        enabled = true,
        left = TouchZoneAction.PREVIOUS,
        center = TouchZoneAction.MENU,
        right = TouchZoneAction.NEXT
    )

    @Test
    fun disabledZonesFallBackToDefaultTapBehavior() {
        assertNull(resolveTouchZone(10f, 300f, DEFAULT_TOUCH_ZONES))
        assertNull(resolveTouchZone(10f, 300f, zones.copy(enabled = false)))
        assertNull(resolveTouchZone(10f, 0f, zones))
    }

    @Test
    fun resolvesLeftCenterRightByThirdBoundaries() {
        assertEquals(TouchZoneAction.PREVIOUS, resolveTouchZone(0f, 300f, zones))
        assertEquals(TouchZoneAction.PREVIOUS, resolveTouchZone(99f, 300f, zones))
        assertEquals(TouchZoneAction.MENU, resolveTouchZone(100f, 300f, zones))
        assertEquals(TouchZoneAction.MENU, resolveTouchZone(199f, 300f, zones))
        assertEquals(TouchZoneAction.NEXT, resolveTouchZone(200f, 300f, zones))
        assertEquals(TouchZoneAction.NEXT, resolveTouchZone(299f, 300f, zones))
    }

    @Test
    fun noneActionAndClampedPositionsAreHandled() {
        val withNone = zones.copy(left = TouchZoneAction.NONE, right = TouchZoneAction.NONE)
        assertEquals(TouchZoneAction.NONE, resolveTouchZone(-50f, 300f, withNone))
        assertEquals(TouchZoneAction.NONE, resolveTouchZone(1000f, 300f, withNone))
        assertEquals(TouchZoneAction.PREVIOUS, resolveTouchZone(-50f, 300f, zones))
        assertEquals(TouchZoneAction.NEXT, resolveTouchZone(1000f, 300f, zones))
    }
}
