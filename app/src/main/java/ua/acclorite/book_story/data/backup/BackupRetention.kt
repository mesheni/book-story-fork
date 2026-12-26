/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val BACKUP_NAME_REGEX = Regex("^bookstory-backup-(\\d{8})-(\\d{6})(?:-(\\d+))?\\.zip$")
private val BACKUP_NAME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

private fun backupArchiveKey(name: String): Pair<Long, Int>? {
    val match = BACKUP_NAME_REGEX.matchEntire(name) ?: return null
    val stamp = "${match.groupValues[1]}-${match.groupValues[2]}"
    val epochSeconds = runCatching {
        LocalDateTime.parse(stamp, BACKUP_NAME_FORMATTER).toEpochSecond(ZoneOffset.UTC)
    }.getOrNull() ?: return null
    val suffix = match.groupValues[3].toIntOrNull() ?: 0
    return epochSeconds to suffix
}

fun isBackupArchiveName(name: String): Boolean = backupArchiveKey(name) != null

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
 * archive is added. Archives are ordered by parsed timestamp and numeric
 * suffix (so `-1` is newer than the base name and a clock rollback does not
 * make the new archive oldest). [protectedName] is the just-written archive
 * and is never returned for deletion. Non-backup files are never touched.
 */
fun retentionDeleteCandidates(
    names: List<String>,
    keepCount: Int,
    protectedName: String? = null
): List<String> {
    val keep = keepCount.coerceAtLeast(1)
    val archives = names
        .filter { backupArchiveKey(it) != null }
        .sortedWith(compareBy({ backupArchiveKey(it)!!.first }, { backupArchiveKey(it)!!.second }))
    val protected = protectedName?.takeIf { it in archives }
    val kept: Set<String> = when {
        protected != null && keep == 1 -> setOf(protected)
        protected != null -> setOf(protected) + archives.filter { it != protected }.takeLast(keep - 1)
        else -> archives.takeLast(keep).toSet()
    }
    return archives.filterNot { it in kept }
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
