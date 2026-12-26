/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.main

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider as AndroidFileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ua.acclorite.book_story.core.CoverImage
import ua.acclorite.book_story.data.parser.file.BookFormat
import ua.acclorite.book_story.data.parser.file.bookFormatFromName
import ua.acclorite.book_story.data.parser.file.isZipMagicBytes
import ua.acclorite.book_story.data.parser.file.resolveBookFormat
import ua.acclorite.book_story.data.service.ExternalPdfSnapshotStore
import ua.acclorite.book_story.domain.model.file.File
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.use_case.book.AddBookOutcome
import ua.acclorite.book_story.domain.use_case.book.AddBookUseCase
import ua.acclorite.book_story.domain.use_case.book.GetBookBySourceUriUseCase
import ua.acclorite.book_story.domain.use_case.file_system.GetBookFromFileUseCase
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.library.LibraryScreen
import java.io.File as JavaFile
import java.util.zip.ZipFile
import javax.inject.Inject

internal fun externalBookPath(path: String, displayName: String, format: BookFormat): String {
    val baseName = displayName.substringAfterLast('/').substringAfterLast('\\').trim().ifBlank { "document" }
    val ensuredName = if (format.matchesName(baseName)) baseName else baseName + format.preferredExtension
    if (path.isNotBlank() && format.matchesName(path)) return path
    return ensuredName
}

internal fun externalPdfBookPath(path: String, displayName: String): String =
    externalBookPath(path, displayName, BookFormat.PDF)

internal fun ensureExternalDisplayName(displayName: String?, format: BookFormat): String {
    val base = displayName?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
        .ifBlank { "document" }
    return if (format.matchesName(base)) base else base + format.preferredExtension
}

data class PendingExternalBooks(
    val sourceUri: String,
    val displayName: String,
    val books: List<Pair<Book, CoverImage?>>
)

@HiltViewModel
class ExternalPdfModel @Inject constructor(
    private val application: Application,
    private val getBookBySourceUriUseCase: GetBookBySourceUriUseCase,
    private val getBookFromFileUseCase: GetBookFromFileUseCase,
    private val addBookUseCase: AddBookUseCase,
    private val bookRepository: BookRepository,
    private val snapshots: ExternalPdfSnapshotStore
) : ViewModel() {

    private val _effects = Channel<ExternalPdfEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private val pendingUris = Channel<Uri>(Channel.BUFFERED)

    private val _pendingSelection = MutableStateFlow<PendingExternalBooks?>(null)
    val pendingSelection = _pendingSelection.asStateFlow()

    fun openUri(uri: Uri) {
        pendingUris.trySend(uri)
    }

    init {
        viewModelScope.launch {
            pendingUris.receiveAsFlow().collect { uri ->
                try {
                    snapshots.withLock { open(uri) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _effects.send(ExternalPdfEffect.OpenError)
                }
            }
        }
    }

    fun selectPending(index: Int) {
        val pending = _pendingSelection.value ?: return
        val selected = pending.books.getOrNull(index) ?: return
        _pendingSelection.value = null
        viewModelScope.launch {
            try {
                snapshots.withLock {
                    if (getBookBySourceUriUseCase(pending.sourceUri) == null) {
                        val snapshot = snapshots.snapshot(pending.sourceUri)
                        if (snapshot == null) {
                            _effects.send(ExternalPdfEffect.OpenError)
                            return@withLock
                        }
                        addAndOpen(pending.sourceUri, selected.first, selected.second)
                    } else {
                        getBookBySourceUriUseCase(pending.sourceUri)?.let { existing ->
                            HistoryScreen.insertHistoryChannel.trySend(existing.id)
                            _effects.send(ExternalPdfEffect.OpenBook(existing.id))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _effects.send(ExternalPdfEffect.OpenError)
            }
        }
    }

    fun dismissPending() {
        val pending = _pendingSelection.value ?: return
        _pendingSelection.value = null
        viewModelScope.launch {
            snapshots.withLock {
                if (getBookBySourceUriUseCase(pending.sourceUri) == null) {
                    snapshots.delete(pending.sourceUri)
                }
            }
        }
    }

    private suspend fun open(uri: Uri) {
        val sourceUri = uri.toString()
        val existingBook = getBookBySourceUriUseCase(sourceUri)
        if (existingBook != null) {
            HistoryScreen.insertHistoryChannel.trySend(existingBook.id)
            _effects.send(ExternalPdfEffect.OpenBook(existingBook.id))
            return
        }

        val mimeType = runCatching { application.contentResolver.getType(uri) }.getOrNull()
        val metadata = queryMetadata(uri)
        val displayName = metadata.first?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }

        val temporary = snapshots.prepare(uri)
        var committed: JavaFile? = null
        try {
            val format = resolveFormat(temporary, displayName, mimeType) ?: error("Unsupported book format")
            val snapshot = snapshots.commit(sourceUri, temporary, format.storageExtension)
            committed = snapshot
            val name = ensureExternalDisplayName(displayName, format)
            val bookPath = externalBookPath("", name, format)

            val snapshotUri = AndroidFileProvider.getUriForFile(
                application,
                "${application.packageName}.fileprovider",
                snapshot
            )
            val parsed = getBookFromFileUseCase(
                File(
                    name = name,
                    uri = snapshotUri.toString(),
                    path = bookPath,
                    size = snapshot.length(),
                    lastModified = snapshot.lastModified(),
                    isDirectory = false
                )
            )
            if (parsed.isEmpty()) error("Unable to parse book")

            val prepared = parsed.map { (book, coverImage) ->
                book.copy(sourceUri = sourceUri, filePath = bookPath) to coverImage
            }

            if (prepared.size == 1) {
                val (book, coverImage) = prepared.single()
                addAndOpen(sourceUri, book, coverImage)
                committed = null
            } else {
                committed = null
                _pendingSelection.value = PendingExternalBooks(
                    sourceUri = sourceUri,
                    displayName = name,
                    books = prepared
                )
            }
        } catch (e: Throwable) {
            temporary.delete()
            committed?.let { file ->
                if (getBookBySourceUriUseCase(sourceUri) == null) {
                    file.delete()
                }
            }
            throw e
        }
    }

    private suspend fun addAndOpen(sourceUri: String, book: Book, coverImage: CoverImage?) {
        val addedBook = when (val outcome = addBookUseCase(book, coverImage)) {
            AddBookOutcome.Added -> getBookBySourceUriUseCase(sourceUri) ?: error("Unable to add book")
            is AddBookOutcome.Duplicate -> {
                // Keep the existing book's progress and notes; drop the redundant copy.
                snapshots.delete(sourceUri)
                bookRepository.getBook(outcome.existingBookId).getOrThrow()
            }
            is AddBookOutcome.Failed -> error(outcome.reason ?: "Unable to add book")
        }
        LibraryScreen.refreshListChannel.trySend(0)
        HistoryScreen.insertHistoryChannel.trySend(addedBook.id)
        _effects.send(ExternalPdfEffect.OpenBook(addedBook.id))
    }

    private fun queryMetadata(uri: Uri): Pair<String?, Long?> {
        return runCatching {
            application.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null to null
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                name to size
            }
        }.getOrNull() ?: (null to null)
    }

    private fun resolveFormat(localFile: JavaFile, displayName: String?, mimeType: String?): BookFormat? {
        val head = runCatching {
            localFile.inputStream().use { input ->
                val buffer = ByteArray(8192)
                val read = input.read(buffer)
                if (read > 0) buffer.copyOf(read) else ByteArray(0)
            }
        }.getOrDefault(ByteArray(0))

        val needsZipEntries = isZipMagicBytes(head) ||
                bookFormatFromName(displayName) == BookFormat.EPUB ||
                bookFormatFromName(displayName) == BookFormat.FB2_ZIP
        val zipEntries = if (needsZipEntries) {
            runCatching {
                ZipFile(localFile).use { zip ->
                    zip.entries().asSequence().take(500).map { it.name }.toList()
                }
            }.getOrNull()
        } else null
        return resolveBookFormat(displayName, mimeType, head, zipEntries)
    }
}

sealed interface ExternalPdfEffect {
    data class OpenBook(val bookId: Int) : ExternalPdfEffect
    data object OpenError : ExternalPdfEffect
}
