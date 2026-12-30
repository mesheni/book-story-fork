/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.archive

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipFile

private const val MAX_ENTRIES = 1_000
private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024
private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024

data class Fb2ArchiveEntry(
    val name: String,
    val bytes: ByteArray
)

/**
 * Reads a single entry stream while enforcing [maxBytes] during the read and
 * verifying the entry CRC against the ZIP central directory.
 */
internal fun readFb2EntryBytes(
    input: InputStream,
    expectedCrc: Long,
    maxBytes: Long
): ByteArray {
    require(maxBytes > 0L)
    val output = ByteArrayOutputStream()
    val crc = CRC32()
    val buffer = ByteArray(8192)
    var total = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        require(total <= maxBytes) { "Archive entry is too large" }
        output.write(buffer, 0, count)
        crc.update(buffer, 0, count)
    }
    if (expectedCrc >= 0L) {
        require(crc.value == expectedCrc) { "Archive entry CRC mismatch" }
    }
    return output.toByteArray()
}

/**
 * Reads every `.fb2` entry from a ZIP archive. The whole archive is rejected
 * (exception) if it is corrupt, has unsafe entry names, exceeds limits, or
 * contains no FB2 files, so callers never import a partial archive.
 */
object ZipFb2Reader {
    fun readFb2Entries(archive: File): List<Fb2ArchiveEntry> =
        readFb2Entries(archive, MAX_ENTRIES, MAX_ENTRY_BYTES, MAX_TOTAL_BYTES)

    internal fun readFb2Entries(
        archive: File,
        maxEntries: Int,
        maxEntryBytes: Long,
        maxTotalBytes: Long
    ): List<Fb2ArchiveEntry> {
        val entries = mutableListOf<Fb2ArchiveEntry>()
        var totalBytes = 0L
        var entryCount = 0
        ZipFile(archive).use { zip ->
            val zipEntries = zip.entries()
            while (zipEntries.hasMoreElements()) {
                val entry = zipEntries.nextElement()
                entryCount++
                require(entryCount <= maxEntries) { "Archive has too many entries" }
                val name = entry.name
                require(isSafeName(name)) { "Unsafe archive entry: $name" }
                if (entry.isDirectory || !name.endsWith(".fb2", ignoreCase = true)) continue

                // Account for the remaining archive budget while reading this
                // entry, so a nearly exhausted budget never allocates a full
                // 64 MiB entry and only fails afterwards.
                val bytes = readFb2EntryWithinBudget(
                    name = name,
                    declaredSize = entry.size,
                    expectedCrc = entry.crc,
                    maxEntryBytes = maxEntryBytes,
                    remainingTotalBytes = maxTotalBytes - totalBytes
                ) { zip.getInputStream(entry) }
                require(bytes.isNotEmpty()) { "Empty FB2 entry: $name" }
                totalBytes += bytes.size
                require(totalBytes <= maxTotalBytes) { "Archive is too large" }
                entries.add(Fb2ArchiveEntry(name = name, bytes = bytes))
            }
        }
        require(entries.isNotEmpty()) { "No FB2 files in archive" }
        return entries
    }

    private fun isSafeName(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.contains('\\')) return false
        return name.split('/').none { it == ".." }
    }
}

/**
 * Reads one FB2 entry within both the per-entry and remaining archive budgets.
 * Keeping this separate makes the streaming budget bound testable even when a
 * ZIP central directory declares an unknown or inaccurate entry size.
 */
internal fun readFb2EntryWithinBudget(
    name: String,
    declaredSize: Long,
    expectedCrc: Long,
    maxEntryBytes: Long,
    remainingTotalBytes: Long,
    openInput: () -> InputStream
): ByteArray {
    require(remainingTotalBytes > 0L) { "Archive is too large" }
    require(declaredSize <= maxEntryBytes) { "Archive entry is too large: $name" }
    val entryBudget = minOf(maxEntryBytes, remainingTotalBytes)
    require(declaredSize < 0L || declaredSize <= entryBudget) { "Archive is too large" }
    return openInput().use { input ->
        readFb2EntryBytes(input, expectedCrc = expectedCrc, maxBytes = entryBudget)
    }
}
