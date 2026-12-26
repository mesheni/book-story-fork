/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.storage

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.data.local.room.BookDatabase
import ua.acclorite.book_story.data.service.externalSnapshotBase
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageManager @Inject constructor(
    private val application: Application,
    private val database: BookDatabase
) {
    suspend fun usage(): StorageUsage = withContext(Dispatchers.IO) {
        val externalDir = File(application.filesDir, "external-pdfs")
        val restoredDir = File(application.filesDir, "restored-books")
        val books = database.bookDao.getAllBooks()
        val sourceByBase = books.mapNotNull { book ->
            book.sourceUri?.let { uri -> externalSnapshotBase(uri) to uri }
        }.toMap()
        val snapshotEntries = externalDir.listFiles()
            ?.filter { it.isFile }
            ?.map { file ->
                val sourceUri = sourceByBase[file.name.substringBefore('.')]
                BookCopyEntry(file, sourceUri, orphanSnapshot = sourceUri == null)
            }
            .orEmpty()

        StorageUsage(
            cacheBytes = cacheUsageBytes(
                diskCacheBytes = directoryBytes(application.cacheDir),
                pdfTextCacheBytes = database.pdfPageTextDao.totalTextBytes()
            ),
            bookCopyBytes = directoryBytes(externalDir) + directoryBytes(restoredDir),
            removableBookCopyBytes = removableBookCopyBytes(snapshotEntries) { uri -> hasDurableSourceAccess(uri) },
            userDataBytes = databaseBytes() +
                    directoryBytes(File(application.filesDir, "datastore")) +
                    directoryBytes(File(application.filesDir, "covers"))
        )
    }

    /** Clears only regenerable data: app cache and cached PDF page text. */
    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val before = directoryBytes(application.cacheDir)
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        database.pdfPageTextDao.deleteAll()
        before
    }

    /**
     * Removes only external book snapshots whose original source URI is still
     * readable, so the app can reopen/re-copy them. Restored books, covers,
     * user files in SAF folders and user data are never touched here.
     */
    suspend fun clearRestorableBookCopies(): Long = withContext(Dispatchers.IO) {
        val externalDir = File(application.filesDir, "external-pdfs")
        val files = externalDir.listFiles()?.filter { it.isFile }.orEmpty()
        if (files.isEmpty()) return@withContext 0L
        val books = database.bookDao.getAllBooks()
        val sourceByBase = books.mapNotNull { book ->
            book.sourceUri?.let { uri -> externalSnapshotBase(uri) to uri }
        }.toMap()

        var freed = 0L
        files.forEach { file ->
            val sourceUri = sourceByBase[file.name.substringBefore('.')]
            if (sourceUri == null || hasDurableSourceAccess(sourceUri)) {
                val length = file.length()
                if (file.delete()) freed += length
            }
        }
        freed
    }

    private fun hasDurableSourceAccess(sourceUri: String): Boolean {
        val persistedReadUris = application.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()
        return isDurableSourceAccessible(sourceUri, persistedReadUris) { fileUri ->
            runCatching {
                val path = Uri.parse(fileUri).path ?: return@runCatching false
                val file = File(path)
                file.isFile && file.canRead()
            }.getOrDefault(false)
        }
    }

    private fun databaseBytes(): Long {
        val path = application.getDatabasePath("book_db") ?: return 0L
        return listOf(path, File("${path.path}-wal"), File("${path.path}-shm"))
            .filter { it.isFile }
            .sumOf { it.length() }
    }
}
