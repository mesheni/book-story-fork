/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.speech

const val MIN_TTS_SPEED = 0.5f
const val MAX_TTS_SPEED = 2.0f
const val DEFAULT_TTS_SPEED = 1.0f

val TTS_SPEED_OPTIONS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

fun normalizeTtsSpeed(raw: Float): Float =
    if (raw.isFinite()) raw.coerceIn(MIN_TTS_SPEED, MAX_TTS_SPEED) else DEFAULT_TTS_SPEED

fun formatTtsSpeed(speed: Float): String {
    val normalized = normalizeTtsSpeed(speed)
    val text = String.format(java.util.Locale.US, "%.2f", normalized)
        .trimEnd('0')
        .trimEnd('.')
    return "${text}x"
}
