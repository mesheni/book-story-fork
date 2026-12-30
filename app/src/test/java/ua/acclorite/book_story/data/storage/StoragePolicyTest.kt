/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoragePolicyTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun directoryBytesSumsNestedFilesAndHandlesMissingDirectories() {
        val directory = temp.newFolder("cache")
        File(directory, "a.bin").writeBytes(ByteArray(10))
        val nested = File(directory, "nested").apply { mkdirs() }
        File(nested, "b.bin").writeBytes(ByteArray(25))
        assertEquals(35L, directoryBytes(directory))
        assertEquals(0L, directoryBytes(File(temp.root, "missing")))
    }

    @Test
    fun onlyCopiesWithRestorableSourcesAreRemovable() {
        val dir = temp.newFolder("external-pdfs")
        val accessible = File(dir, "a.pdf").apply { writeBytes(ByteArray(100)) }
        val inaccessible = File(dir, "b.pdf").apply { writeBytes(ByteArray(200)) }
        val restored = File(temp.root, "restored.fb2").apply { writeBytes(ByteArray(300)) }

        val entries = listOf(
            BookCopyEntry(accessible, "content://provider/accessible"),
            BookCopyEntry(inaccessible, "content://provider/gone"),
            BookCopyEntry(restored, null)
        )
        val removable = removableBookCopyBytes(entries) { source -> source.endsWith("accessible") }
        assertEquals(100L, removable)
        assertEquals(0L, removableBookCopyBytes(entries) { false })
        assertEquals(0L, removableBookCopyBytes(emptyList()) { true })

        // Orphan snapshots (no book references them) are safe to remove;
        // restored user books are never removable.
        val orphanSnapshot = File(dir, "orphan.epub").apply { writeBytes(ByteArray(70)) }
        val orphanEntries = entries + BookCopyEntry(orphanSnapshot, sourceUri = null, orphanSnapshot = true)
        assertEquals(170L, removableBookCopyBytes(orphanEntries) { source -> source.endsWith("accessible") })
    }

    @Test
    fun activeImportsAreNeverRemovable() {
        val dir = temp.newFolder("external-pdfs")
        val accessible = File(dir, "a.pdf").apply { writeBytes(ByteArray(100)) }
        val activeWithSource = File(dir, "pending.fb2.zip").apply { writeBytes(ByteArray(40)) }
        val activeOrphan = File(dir, "pending-orphan.fb2.zip").apply { writeBytes(ByteArray(20)) }
        val entries = listOf(
            BookCopyEntry(accessible, "content://provider/accessible"),
            BookCopyEntry(
                activeWithSource,
                sourceUri = "content://provider/accessible",
                activeImport = true
            ),
            BookCopyEntry(activeOrphan, sourceUri = null, activeImport = true)
        )
        assertEquals(100L, removableBookCopyBytes(entries) { source -> source.endsWith("accessible") })
    }

    @Test
    fun onlyDurableSourceAccessMakesBookCopiesRemovable() {
        assertTrue(
            isDurableSourceAccessible(
                sourceUri = "content://provider/book.pdf",
                persistedReadUris = setOf("content://provider/book.pdf"),
                canReadFile = { false }
            )
        )
        // A temporary read grant (not persisted) is not a durable source.
        assertFalse(
            isDurableSourceAccessible(
                sourceUri = "content://provider/temp.pdf",
                persistedReadUris = emptySet(),
                canReadFile = { false }
            )
        )
        assertTrue(
            isDurableSourceAccessible(
                sourceUri = "file:///storage/book.epub",
                persistedReadUris = emptySet(),
                canReadFile = { true }
            )
        )
        assertFalse(
            isDurableSourceAccessible(
                sourceUri = "file:///storage/book.epub",
                persistedReadUris = emptySet(),
                canReadFile = { false }
            )
        )
    }

    @Test
    fun combinedCacheBytesIncludePdfTextCache() {
        assertEquals(150L, cacheUsageBytes(100L, 50L))
        assertEquals(100L, cacheUsageBytes(100L, -5L))
        assertEquals(0L, cacheUsageBytes(-1L, -1L))
    }

    @Test
    fun userDataDoesNotDoubleCountPdfTextCache() {
        // DB file 1000 B holds 300 B of regenerable PDF text plus user data.
        assertEquals(800L, userDataUsageBytes(databaseBytes = 1000L, pdfTextCacheBytes = 300L, otherUserDataBytes = 100L))
        assertEquals(0L, userDataUsageBytes(databaseBytes = 100L, pdfTextCacheBytes = 500L, otherUserDataBytes = 0L))
        assertEquals(0L, userDataUsageBytes(databaseBytes = -1L, pdfTextCacheBytes = -2L, otherUserDataBytes = -3L))
    }

    @Test
    fun formatsSizesForDisplay() {
        assertEquals("0 B", formatStorageSize(0))
        assertEquals("512 B", formatStorageSize(512))
        assertEquals("1.0 KB", formatStorageSize(1024))
        assertEquals("1.5 KB", formatStorageSize(1536))
        assertEquals("1.0 MB", formatStorageSize(1024L * 1024L))
        assertEquals("2.5 GB", formatStorageSize(2_684_354_560L))
        assertEquals("0 B", formatStorageSize(-5))
    }
}
