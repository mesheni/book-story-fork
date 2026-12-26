/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.service

import android.os.SystemClock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Injectable time and time-zone source so session logic is deterministic in tests. */
interface ReadingClock {
    fun elapsedRealtime(): Long
    fun currentTimeMillis(): Long
    fun zoneId(): ZoneId
}

@Singleton
class AndroidReadingClock @Inject constructor() : ReadingClock {
    override fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}
