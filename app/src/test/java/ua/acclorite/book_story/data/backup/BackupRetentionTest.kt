/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class BackupRetentionTest {
    @Test
    fun recognizesOnlyTimestampedBackupArchives() {
        assertTrue(isBackupArchiveName("bookstory-backup-20261226-120000.zip"))
        assertTrue(isBackupArchiveName("bookstory-backup-20261226-120000-1.zip"))
        assertFalse(isBackupArchiveName("bookstory-backup.zip"))
        assertFalse(isBackupArchiveName("bookstory-backup-20261226.zip"))
        assertFalse(isBackupArchiveName("../bookstory-backup-20261226-120000.zip"))
        assertFalse(isBackupArchiveName("bookstory-backup-20261226-120000.zip.tmp"))
        assertFalse(isBackupArchiveName("other.zip"))
    }

    @Test
    fun retentionKeepsNewestArchivesAndIgnoresOtherFiles() {
        val names = listOf(
            "bookstory-backup-20261224-030000.zip",
            "bookstory-backup-20261226-030000.zip",
            "bookstory-backup-20261225-030000.zip",
            "bookstory-backup.zip",
            "notes.txt"
        )
        assertEquals(
            listOf("bookstory-backup-20261224-030000.zip"),
            retentionDeleteCandidates(names, keepCount = 2)
        )
        assertEquals(
            listOf(
                "bookstory-backup-20261224-030000.zip",
                "bookstory-backup-20261225-030000.zip"
            ),
            retentionDeleteCandidates(names, keepCount = 1)
        )
        assertEquals(emptyList<String>(), retentionDeleteCandidates(names, keepCount = 5))
        assertEquals(
            listOf(
                "bookstory-backup-20261224-030000.zip",
                "bookstory-backup-20261225-030000.zip"
            ),
            retentionDeleteCandidates(names, keepCount = 0)
        )
        assertEquals(
            listOf(
                "bookstory-backup-20261224-030000.zip",
                "bookstory-backup-20261225-030000.zip"
            ),
            retentionDeleteCandidates(names, keepCount = -3)
        )
    }

    @Test
    fun buildsMatchingArchiveNames() {
        val name = backupArchiveName(
            timestampMillis = 1_800_000_000_000L,
            zone = ZoneOffset.UTC
        )
        assertTrue(isBackupArchiveName(name))
        assertEquals("bookstory-backup-20270115-080000.zip", name)
        assertEquals(
            "bookstory-backup-20270115-080000-1.zip",
            backupArchiveName(1_800_000_000_000L, ZoneOffset.UTC, disambiguator = 1)
        )
    }

    @Test
    fun retentionPrefersSuffixAndProtectedNewArchiveOverNames() {
        val base = "bookstory-backup-20270115-080000.zip"
        val suffixed = "bookstory-backup-20270115-080000-1.zip"
        // Same second: "-1" suffix is newer than the base archive.
        assertEquals(
            listOf(base),
            retentionDeleteCandidates(listOf(base, suffixed), keepCount = 1)
        )
        // The just-written archive must survive even when it sorts older.
        assertEquals(
            listOf(base),
            retentionDeleteCandidates(listOf(base, suffixed), keepCount = 1, protectedName = suffixed)
        )
        val newerOld = "bookstory-backup-20280115-080000.zip"
        val protectedRollback = "bookstory-backup-20260115-080000.zip"
        assertEquals(
            listOf(newerOld),
            retentionDeleteCandidates(
                listOf(newerOld, protectedRollback),
                keepCount = 1,
                protectedName = protectedRollback
            )
        )
        assertEquals(
            listOf("bookstory-backup-20270116-080000.zip"),
            retentionDeleteCandidates(
                listOf(base, "bookstory-backup-20270116-080000.zip", "bookstory-backup-20270117-080000.zip"),
                keepCount = 2,
                protectedName = base
            )
        )
    }

    @Test
    fun choosesNextFreeArchiveName() {
        val base = backupArchiveName(1_800_000_000_000L, ZoneOffset.UTC)
        assertEquals(
            "bookstory-backup-20270115-080000-1.zip",
            chooseArchiveName(setOf(base), 1_800_000_000_000L, ZoneOffset.UTC)
        )
        assertEquals(
            "bookstory-backup-20270115-080000-2.zip",
            chooseArchiveName(
                setOf(base, "bookstory-backup-20270115-080000-1.zip"),
                1_800_000_000_000L,
                ZoneOffset.UTC
            )
        )
    }
}
