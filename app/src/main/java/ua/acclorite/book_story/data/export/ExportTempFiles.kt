/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.export

import java.io.File
import java.io.OutputStream

/** Writes a prepared export to a stable temp file that survives process recreation. */
fun createPendingExportFile(directory: File, content: String, prefix: String = "pending-export-"): File {
    if (!directory.exists()) directory.mkdirs()
    val file = File.createTempFile(prefix, ".md", directory)
    file.writeText(content, Charsets.UTF_8)
    return file
}

/** Copies a prepared export file to the user-picked destination stream. */
fun copyPendingExportTo(file: File, output: OutputStream) {
    require(file.isFile) { "Pending export file is missing" }
    file.inputStream().use { input -> input.copyTo(output) }
}

fun deletePendingExportFile(file: File?) {
    runCatching { file?.delete() }
}
