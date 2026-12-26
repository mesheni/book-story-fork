/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ExternalSnapshotMoveTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun movesFileIntoPlaceAndReplacesExistingDestination() {
        val directory = temp.newFolder("snapshots")
        val source = File.createTempFile("import-", ".tmp", temp.root).apply {
            writeText("new content")
        }
        val destination = File(directory, "book.epub").apply { writeText("old content") }

        moveFileAtomically(source, destination)

        assertEquals("new content", destination.readText())
        assertFalse(source.exists())
        assertTrue(directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun failureDoesNotDeleteExistingDestination() {
        val directory = temp.newFolder("snapshots")
        val destination = File(directory, "book.epub").apply { writeText("old content") }
        val missingSource = File(temp.root, "missing.tmp")

        assertThrows(IOException::class.java) {
            moveFileAtomically(missingSource, destination)
        }
        assertEquals("old content", destination.readText())
        assertTrue(directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }
}
