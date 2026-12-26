/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.archive

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

private const val MAX_ENTRIES = 1_000
private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024
private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024

data class Fb2ArchiveEntry(
    val name: String,
    val bytes: ByteArray
)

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
                val output = ByteArrayOutputStream()
                zip.getInputStream(entry).use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        require(totalBytes <= MAX_TOTAL_BYTES) { "Archive is too large" }
                        output.write(buffer, 0, read)
                    }
                }
                require(output.size() > 0) { "Empty FB2 entry: $name" }
                entries.add(Fb2ArchiveEntry(name = name, bytes = output.toByteArray()))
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
