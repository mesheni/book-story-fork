/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.reader.model

import java.util.concurrent.atomic.AtomicInteger

/** Rejects results and disposal requests belonging to an older reader. */
internal class ReaderGeneration {
    private val active = AtomicInteger(0)
    private val issued = AtomicInteger(0)

    fun next(): Int = issued.incrementAndGet().also { active.set(it) }

    fun isCurrent(generation: Int): Boolean =
        generation > 0 && active.get() == generation

    /** True while no newer reader session has been created after [generation]. */
    fun isLatest(generation: Int): Boolean =
        generation > 0 && issued.get() == generation

    fun lastIssued(): Int = issued.get()

    fun close(generation: Int): Boolean =
        generation > 0 && active.compareAndSet(generation, 0)
}
