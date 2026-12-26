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
    fun readFb2Entries(archive: File): List<Fb2ArchiveEntry> {
        val entries = mutableListOf<Fb2ArchiveEntry>()
        var totalBytes = 0L
        var entryCount = 0
        ZipFile(archive).use { zip ->
            val zipEntries = zip.entries()
            while (zipEntries.hasMoreElements()) {
                val entry = zipEntries.nextElement()
                entryCount++
                require(entryCount <= MAX_ENTRIES) { "Archive has too many entries" }
                val name = entry.name
                require(isSafeName(name)) { "Unsafe archive entry: $name" }
                if (entry.isDirectory || !name.endsWith(".fb2", ignoreCase = true)) continue

                require(entry.size <= MAX_ENTRY_BYTES) { "Archive entry is too large: $name" }
                val bytes = zip.getInputStream(entry).use { input ->
                    readFb2EntryBytes(input, expectedCrc = entry.crc, maxBytes = MAX_ENTRY_BYTES)
                }
                require(bytes.isNotEmpty()) { "Empty FB2 entry: $name" }
                totalBytes += bytes.size
                require(totalBytes <= MAX_TOTAL_BYTES) { "Archive is too large" }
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
