/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupCoversTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun resolvesOnlyExistingCoverFilesInsideCoversDirectory() {
        val covers = File(temp.root, "covers").apply { mkdirs() }
        val cover = File(covers, "book.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val outside = File(temp.root, "outside.webp").apply { writeBytes(byteArrayOf(1)) }

        assertEquals(cover.canonicalFile, resolveExistingCoverFile(cover.toURI().toString(), covers)?.canonicalFile)
        assertEquals(cover.canonicalFile, resolveExistingCoverFile(cover.absolutePath, covers)?.canonicalFile)
        assertNull(resolveExistingCoverFile(null, covers))
        assertNull(resolveExistingCoverFile("", covers))
        assertNull(resolveExistingCoverFile(File(covers, "missing.webp").toURI().toString(), covers))
        assertNull(resolveExistingCoverFile(outside.toURI().toString(), covers))
        assertNull(resolveExistingCoverFile("content://example/cover.webp", covers))
    }
}
