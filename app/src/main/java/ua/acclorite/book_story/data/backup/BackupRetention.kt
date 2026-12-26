/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val BACKUP_NAME_REGEX = Regex("^bookstory-backup-\\d{8}-\\d{6}(-\\d+)?\\.zip$")
private val BACKUP_NAME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

fun isBackupArchiveName(name: String): Boolean = BACKUP_NAME_REGEX.matches(name)

fun backupArchiveName(
    timestampMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    disambiguator: Int? = null
): String {
    val stamp = BACKUP_NAME_FORMATTER.format(Instant.ofEpochMilli(timestampMillis).atZone(zone))
    val suffix = disambiguator?.let { "-$it" }.orEmpty()
    return "bookstory-backup-$stamp$suffix.zip"
}

/**
 * Returns backup archive names to delete (oldest first) after a new verified
 * archive is added. Non-backup files are never touched; at least one
 * archive is always kept.
 */
fun retentionDeleteCandidates(names: List<String>, keepCount: Int): List<String> {
    val keep = keepCount.coerceAtLeast(1)
    val archives = names.filter(::isBackupArchiveName).sorted()
    return archives.dropLast(keep)
}

fun chooseArchiveName(
    existingNames: Set<String>,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault()
): String {
    val base = backupArchiveName(now, zone)
    if (base !in existingNames) return base
    var disambiguator = 1
    while (true) {
        val candidate = backupArchiveName(now, zone, disambiguator)
        if (candidate !in existingNames) return candidate
        disambiguator++
    }
}
