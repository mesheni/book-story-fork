/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsOptionsTest {
    @Test
    fun normalizesSpeedAndKeepsKnownOptionsSorted() {
        assertEquals(1f, normalizeTtsSpeed(1f), 0.0001f)
        assertEquals(MIN_TTS_SPEED, normalizeTtsSpeed(0.1f), 0.0001f)
        assertEquals(MAX_TTS_SPEED, normalizeTtsSpeed(5f), 0.0001f)
        assertEquals(DEFAULT_TTS_SPEED, normalizeTtsSpeed(Float.NaN), 0.0001f)
        assertEquals(DEFAULT_TTS_SPEED, normalizeTtsSpeed(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(TTS_SPEED_OPTIONS.sorted(), TTS_SPEED_OPTIONS)
        assertTrue(TTS_SPEED_OPTIONS.all { it in MIN_TTS_SPEED..MAX_TTS_SPEED })
        assertTrue(DEFAULT_TTS_SPEED in TTS_SPEED_OPTIONS)
    }

    @Test
    fun formatsSpeedOptionsForUi() {
        assertEquals("1x", formatTtsSpeed(1f))
        assertEquals("0.5x", formatTtsSpeed(0.5f))
        assertEquals("1.25x", formatTtsSpeed(1.25f))
        assertEquals("1.75x", formatTtsSpeed(1.75f))
        assertEquals("2x", formatTtsSpeed(5f))
    }
}
