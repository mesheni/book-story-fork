/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import java.io.File
import java.net.URI

const val BACKUP_COVERS_DIR = "covers"

/**
 * Resolves an existing local cover file referenced by `BookEntity.image`,
 * keeping reads inside the app's covers directory.
 */
fun resolveExistingCoverFile(imageUri: String?, coversDirectory: File): File? {
    if (imageUri.isNullOrBlank()) return null
    val candidate = when {
        imageUri.startsWith("file:") -> runCatching { File(URI(imageUri)) }.getOrNull()
        else -> File(imageUri)
    } ?: return null
    if (!candidate.isFile) return null
    val root = runCatching { coversDirectory.canonicalFile }.getOrNull() ?: return null
    val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    val rootPrefix = root.path + File.separator
    return canonical.takeIf { it.path.startsWith(rootPrefix) }
}
