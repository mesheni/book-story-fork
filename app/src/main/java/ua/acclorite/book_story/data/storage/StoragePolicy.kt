/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.storage

import java.io.File
import java.util.Locale

data class BookCopyEntry(
    val file: File,
    val sourceUri: String?,
    /** True for app snapshot files that no library book references (safe to remove). */
    val orphanSnapshot: Boolean = false,
    /** True while an external import still needs this file before it reaches the DB. */
    val activeImport: Boolean = false
)

data class StorageUsage(
    val cacheBytes: Long,
    val bookCopyBytes: Long,
    val removableBookCopyBytes: Long,
    val userDataBytes: Long
)

fun directoryBytes(directory: File): Long {
    if (!directory.exists()) return 0L
    return directory.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
}

/**
 * Only app-made book copies whose original source is still reachable may be
 * removed. Restored books and copies without an accessible source are kept.
 */
fun isBookCopyRemovable(
    sourceUri: String?,
    orphanSnapshot: Boolean,
    activeImport: Boolean,
    canRestoreSource: (String) -> Boolean
): Boolean =
    !activeImport &&
            ((sourceUri != null && canRestoreSource(sourceUri)) ||
                    (sourceUri == null && orphanSnapshot))

fun removableBookCopyBytes(
    entries: List<BookCopyEntry>,
    canRestoreSource: (String) -> Boolean
): Long {
    return entries
        .filter { entry ->
            isBookCopyRemovable(
                sourceUri = entry.sourceUri,
                orphanSnapshot = entry.orphanSnapshot,
                activeImport = entry.activeImport,
                canRestoreSource = canRestoreSource
            )
        }
        .sumOf { it.file.length() }
}

/**
 * Only a persisted read grant (or an existing readable local file) is a durable
 * source. A temporary content URI grant disappears and cannot justify deleting
 * the app's private snapshot copy.
 */
fun isDurableSourceAccessible(
    sourceUri: String,
    persistedReadUris: Set<String>,
    canReadFile: (String) -> Boolean
): Boolean {
    if (sourceUri in persistedReadUris) return true
    return sourceUri.startsWith("file:") && canReadFile(sourceUri)
}

fun cacheUsageBytes(diskCacheBytes: Long, pdfTextCacheBytes: Long): Long =
    diskCacheBytes.coerceAtLeast(0L) + pdfTextCacheBytes.coerceAtLeast(0L)

/**
 * User data shares the database file with the regenerable PDF text cache.
 * Subtract that cache from the database footprint so the cache is shown once
 * (in the cache category) instead of being counted again as user data.
 */
fun userDataUsageBytes(
    databaseBytes: Long,
    pdfTextCacheBytes: Long,
    otherUserDataBytes: Long
): Long {
    val userDatabaseBytes = (databaseBytes.coerceAtLeast(0L) - pdfTextCacheBytes.coerceAtLeast(0L))
        .coerceAtLeast(0L)
    return userDatabaseBytes + otherUserDataBytes.coerceAtLeast(0L)
}

fun formatStorageSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = safe.toDouble() / 1024.0
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
}
