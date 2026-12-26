/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** SAF tree implementation of the backup folder contract. */
@Singleton
class SafBackupFolderStore @Inject constructor(
    private val application: Application
) : BackupFolderStore {

    private val resolver get() = application.contentResolver

    override suspend fun hasAccess(folderUri: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(folderUri)
            resolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission && it.isWritePermission
            }
        }.getOrDefault(false)
    }

    override suspend fun list(folderUri: String): List<BackupFolderEntry> = withContext(Dispatchers.IO) {
        val treeUri = Uri.parse(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val entries = mutableListOf<BackupFolderEntry>()
        val cursor = resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE
            ),
            null, null, null
        ) ?: error("Unable to list backup folder")
        cursor.use {
            val idIndex = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val sizeIndex = it.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (it.moveToNext()) {
                val name = it.getString(nameIndex) ?: continue
                val size = if (sizeIndex >= 0 && !it.isNull(sizeIndex)) it.getLong(sizeIndex) else 0L
                entries.add(BackupFolderEntry(it.getString(idIndex), name, size))
            }
        }
        entries
    }

    override suspend fun write(
        folderUri: String,
        name: String,
        write: suspend (java.io.OutputStream) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val treeUri = Uri.parse(folderUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val documentUri = DocumentsContract.createDocument(resolver, parentUri, "application/zip", name)
            ?: error("Unable to create backup file")
        try {
            val output = resolver.openOutputStream(documentUri, "w") ?: error("Unable to open backup file")
            output.buffered().use { stream -> write(stream) }
            DocumentsContract.getDocumentId(documentUri)
        } catch (e: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, documentUri) }
            throw e
        }
    }

    /**
     * Accepts a raw document id (as returned by [write] or [list]) or a full
     * document URI. This prevents a full document URI being rebuilt as a
     * document id when validating or deleting the just-written archive.
     */
    private fun resolveDocumentUri(treeUri: Uri, documentReference: String): Uri {
        val parsed = Uri.parse(documentReference)
        return if (parsed.scheme == "content" || parsed.scheme == "file") {
            parsed
        } else {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, documentReference)
        }
    }

    override suspend fun read(
        folderUri: String,
        documentId: String,
        read: suspend (java.io.InputStream) -> Unit
    ) = withContext(Dispatchers.IO) {
        val treeUri = Uri.parse(folderUri)
        val documentUri = resolveDocumentUri(treeUri, documentId)
        val input = resolver.openInputStream(documentUri) ?: error("Unable to open backup file")
        input.buffered().use { stream -> read(stream) }
    }

    override suspend fun delete(folderUri: String, documentId: String): Unit = withContext(Dispatchers.IO) {
        val treeUri = Uri.parse(folderUri)
        val documentUri = resolveDocumentUri(treeUri, documentId)
        DocumentsContract.deleteDocument(resolver, documentUri)
        Unit
    }
}
