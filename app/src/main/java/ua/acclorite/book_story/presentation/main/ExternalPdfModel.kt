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
import ua.acclorite.book_story.data.service.ExternalImportLease
import ua.acclorite.book_story.data.service.ExternalPdfSnapshotStore
import ua.acclorite.book_story.domain.model.file.File
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.use_case.book.AddBookOutcome
import ua.acclorite.book_story.domain.use_case.book.AddBookUseCase
import ua.acclorite.book_story.domain.use_case.book.GetBooksBySourceUriUseCase
import ua.acclorite.book_story.domain.use_case.file_system.GetBookFromFileUseCase
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.library.LibraryScreen
import java.io.File as JavaFile
import java.util.concurrent.ConcurrentHashMap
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

/** Archive entries share a container URI, so identity also includes archiveEntry. */
internal fun findExistingExternalBook(
    books: List<Book>,
    sourceUri: String,
    archiveEntry: String?
): Book? = books.firstOrNull { it.sourceUri == sourceUri && it.archiveEntry == archiveEntry }

internal sealed interface ExternalOpenDecision {
    data class OpenExisting(val bookId: Int) : ExternalOpenDecision
    data class AddBook(val book: Book, val coverImage: CoverImage?) : ExternalOpenDecision
    data object ShowPicker : ExternalOpenDecision
}

internal fun decideExternalOpen(
    existingBooks: List<Book>,
    sourceUri: String,
    prepared: List<Pair<Book, CoverImage?>>
): ExternalOpenDecision {
    require(prepared.isNotEmpty()) { "No books to open" }
    findExistingExternalBook(existingBooks, sourceUri, archiveEntry = null)?.let {
        return ExternalOpenDecision.OpenExisting(it.id)
    }
    // A multi-book archive must always offer its entries again: the user may
    // have added one volume earlier and now wants another from the same file.
    if (prepared.size > 1) return ExternalOpenDecision.ShowPicker
    val (book, coverImage) = prepared.single()
    val existingEntry = findExistingExternalBook(existingBooks, sourceUri, book.archiveEntry)
    return if (existingEntry != null) {
        ExternalOpenDecision.OpenExisting(existingEntry.id)
    } else {
        ExternalOpenDecision.AddBook(book, coverImage)
    }
}

internal sealed interface PendingSelectionDecision {
    data class OpenExisting(val bookId: Int) : PendingSelectionDecision
    data class AddBook(val book: Book, val coverImage: CoverImage?) : PendingSelectionDecision
}

internal fun decidePendingSelection(
    existingBooks: List<Book>,
    sourceUri: String,
    selected: Pair<Book, CoverImage?>
): PendingSelectionDecision {
    val existing = findExistingExternalBook(existingBooks, sourceUri, selected.first.archiveEntry)
    return if (existing != null) {
        PendingSelectionDecision.OpenExisting(existing.id)
    } else {
        PendingSelectionDecision.AddBook(selected.first, selected.second)
    }
}

data class PendingExternalBooks(
    val sourceUri: String,
    val displayName: String,
    val books: List<Pair<Book, CoverImage?>>
)

@HiltViewModel
class ExternalPdfModel @Inject constructor(
    private val application: Application,
    private val getBooksBySourceUriUseCase: GetBooksBySourceUriUseCase,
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

    private val activeLeases = ConcurrentHashMap.newKeySet<ExternalImportLease>()
    private var pendingLease: ExternalImportLease? = null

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
        val lease = pendingLease
        pendingLease = null
        _pendingSelection.value = null
        viewModelScope.launch {
            try {
                snapshots.withLock {
                    // The selection is now under the lock; drop our own lease so
                    // cleanup checks below can detect whether another pending
                    // import still needs the same snapshot.
                    lease?.release()
                    val existingBooks = getBooksBySourceUriUseCase(pending.sourceUri).getOrElse { throw it }
                    when (val decision = decidePendingSelection(existingBooks, pending.sourceUri, selected)) {
                        is PendingSelectionDecision.OpenExisting -> openExisting(decision.bookId)
                        is PendingSelectionDecision.AddBook -> {
                            if (snapshots.snapshot(pending.sourceUri) == null) {
                                _effects.send(ExternalPdfEffect.OpenError)
                                return@withLock
                            }
                            addAndOpen(pending.sourceUri, decision.book, decision.coverImage)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _effects.send(ExternalPdfEffect.OpenError)
            } finally {
                releaseImport(lease)
            }
        }
    }

    fun dismissPending() {
        val pending = _pendingSelection.value ?: return
        val lease = pendingLease
        pendingLease = null
        _pendingSelection.value = null
        viewModelScope.launch {
            try {
                snapshots.withLock {
                    lease?.release()
                    if (canDeleteSnapshot(pending.sourceUri)) {
                        snapshots.delete(pending.sourceUri)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Cleanup is best-effort; the snapshot will be treated as an orphan later.
            } finally {
                releaseImport(lease)
            }
        }
    }

    override fun onCleared() {
        pendingLease?.let(::releaseImport)
        pendingLease = null
        activeLeases.toList().forEach(::releaseImport)
        _pendingSelection.value = null
        super.onCleared()
    }

    private suspend fun open(uri: Uri) {
        val sourceUri = uri.toString()
        val existingBooks = getBooksBySourceUriUseCase(sourceUri).getOrElse { throw it }

        // A standalone external file is uniquely identified by its source URI.
        findExistingExternalBook(existingBooks, sourceUri, archiveEntry = null)?.let { existingBook ->
            openExisting(existingBook.id)
            return
        }

        val mimeType = runCatching { application.contentResolver.getType(uri) }.getOrNull()
        val metadata = queryMetadata(uri)
        val displayName = metadata.first?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }

        val existingSnapshot = snapshots.snapshot(sourceUri)
        var temporary: JavaFile? = null
        var committed: JavaFile? = null
        try {
            // Refresh a stale snapshot from the readable source. Reuse the
            // snapshot only when size matches or the source is unavailable
            // while existing library archive rows still depend on it.
            var sourceFile: JavaFile? = null
            var reuseSnapshot = false
            if (existingSnapshot != null &&
                snapshots.isUpToDate(sourceUri, metadata.second ?: -1L)
            ) {
                sourceFile = existingSnapshot
                reuseSnapshot = true
            } else {
                val prepared = try {
                    snapshots.prepare(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (existingSnapshot != null && existingBooks.isNotEmpty()) {
                        sourceFile = existingSnapshot
                        reuseSnapshot = true
                        null
                    } else {
                        throw e
                    }
                }
                if (prepared != null) {
                    sourceFile = prepared
                    temporary = prepared
                }
            }
            val inspectionFile = sourceFile ?: error("Unable to read file")
            val format = resolveFormat(inspectionFile, displayName, mimeType)
                ?: error("Unsupported book format")
            val snapshot = if (reuseSnapshot) {
                inspectionFile
            } else {
                snapshots.commit(
                    sourceUri,
                    inspectionFile,
                    format.storageExtension
                ).also {
                    committed = it
                    temporary = null
                }
            }
            val name = ensureExternalDisplayName(displayName, format)
            val bookPath = existingBooks.firstOrNull()?.filePath ?: externalBookPath("", name, format)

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

            when (val decision = decideExternalOpen(existingBooks, sourceUri, prepared)) {
                is ExternalOpenDecision.OpenExisting -> {
                    committed = null
                    openExisting(decision.bookId)
                }
                is ExternalOpenDecision.AddBook -> {
                    addAndOpen(sourceUri, decision.book, decision.coverImage)
                    committed = null
                }
                ExternalOpenDecision.ShowPicker -> {
                    val lease = retainImport(sourceUri)
                    val previousLease = pendingLease
                    pendingLease = lease
                    _pendingSelection.value = PendingExternalBooks(
                        sourceUri = sourceUri,
                        displayName = name,
                        books = prepared
                    )
                    releaseImport(previousLease)
                    committed = null
                }
            }
        } catch (e: Throwable) {
            temporary?.delete()
            committed?.let { file ->
                if (canDeleteSnapshot(sourceUri)) {
                    file.delete()
                }
            }
            throw e
        }
    }

    private suspend fun openExisting(bookId: Int) {
        HistoryScreen.insertHistoryChannel.trySend(bookId)
        _effects.send(ExternalPdfEffect.OpenBook(bookId))
    }

    private suspend fun addAndOpen(sourceUri: String, book: Book, coverImage: CoverImage?) {
        val addedBook = when (val outcome = addBookUseCase(book, coverImage)) {
            AddBookOutcome.Added -> {
                findExistingExternalBook(
                    getBooksBySourceUriUseCase(sourceUri).getOrElse { throw it },
                    sourceUri,
                    book.archiveEntry
                ) ?: error("Unable to add book")
            }
            is AddBookOutcome.Duplicate -> {
                // Keep the existing book's progress and notes; drop the redundant
                // copy only when no library row or active import needs this snapshot.
                if (canDeleteSnapshot(sourceUri)) {
                    snapshots.delete(sourceUri)
                }
                bookRepository.getBook(outcome.existingBookId).getOrThrow()
            }
            is AddBookOutcome.Failed -> error(outcome.reason ?: "Unable to add book")
        }
        LibraryScreen.refreshListChannel.trySend(0)
        HistoryScreen.insertHistoryChannel.trySend(addedBook.id)
        _effects.send(ExternalPdfEffect.OpenBook(addedBook.id))
    }

    /** Must be called while holding the snapshot lock. */
    private suspend fun canDeleteSnapshot(sourceUri: String): Boolean {
        val books = getBooksBySourceUriUseCase(sourceUri).getOrNull() ?: return false
        return books.isEmpty() && !snapshots.isImportActive(sourceUri)
    }

    private fun retainImport(sourceUri: String): ExternalImportLease =
        snapshots.retainImport(sourceUri).also { activeLeases.add(it) }

    private fun releaseImport(lease: ExternalImportLease?) {
        if (lease == null) return
        activeLeases.remove(lease)
        lease.release()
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
