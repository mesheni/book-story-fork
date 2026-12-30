/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */
package ua.acclorite.book_story.data.service

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

private const val SNAPSHOT_DIRECTORY = "external-pdfs"
private const val IMPORT_TEMP_DIRECTORY = "external-import"

internal fun externalSnapshotBase(sourceUri: String): String =
    MessageDigest.getInstance("SHA-256").digest(sourceUri.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

internal fun externalSnapshotName(sourceUri: String, extension: String): String {
    val normalized = extension.trim().trimStart('.').lowercase()
    require(
        normalized.isNotEmpty() &&
                !normalized.startsWith('.') &&
                !normalized.contains("..") &&
                normalized.all { it.isLetterOrDigit() || it == '.' }
    ) { "Invalid snapshot extension" }
    return "${externalSnapshotBase(sourceUri)}.$normalized"
}

internal fun externalPdfSnapshotName(sourceUri: String): String =
    externalSnapshotName(sourceUri, "pdf")

/**
 * Moves [source] over [destination] via a same-directory staging file and an
 * atomic rename where the filesystem supports it. If anything fails, the
 * previous [destination] stays intact and temporary files are removed.
 */
internal fun moveFileAtomically(source: File, destination: File) {
    val parent = destination.parentFile ?: error("Destination has no parent directory")
    check(parent.isDirectory || parent.mkdirs()) { "Unable to create book storage" }
    val staging = File(parent, ".${destination.name}.${System.nanoTime()}.tmp")
    try {
        if (!source.renameTo(staging)) {
            source.copyTo(staging, overwrite = true)
        }
        try {
            Files.move(
                staging.toPath(),
                destination.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                staging.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    } finally {
        source.delete()
        staging.delete()
    }
}

/**
 * Private durable copies of books opened through another app. Kept under the
 * historical `external-pdfs` directory so existing 1.8 snapshots remain valid,
 * but book files of any supported format may be stored as `<sha256>.<ext>`.
 */
@Singleton
class ExternalPdfSnapshotStore @Inject constructor(private val application: Application) {
    private val mutex = Mutex()
    private val activeImports = ImportLeaseRegistry()

    private val directory: File
        get() = File(application.filesDir, SNAPSHOT_DIRECTORY)

    private val tempDirectory: File
        get() = File(application.cacheDir, IMPORT_TEMP_DIRECTORY)

    fun snapshot(sourceUri: String): File? {
        val base = externalSnapshotBase(sourceUri)
        return directory
            .listFiles { file ->
                file.isFile && file.length() > 0L && file.name.startsWith("$base.")
            }
            ?.firstOrNull()
    }

    /**
     * Whether an existing snapshot already matches the source of [sourceSize] bytes
     * (unknown size, <= 0, never matches so the file is re-copied).
     */
    fun isUpToDate(sourceUri: String, sourceSize: Long): Boolean =
        sourceSize > 0L && snapshot(sourceUri)?.length() == sourceSize

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }

    /**
     * Copies the source to a temporary cache file so its format can be inspected
     * while the temporary grant is still valid. The caller must commit or delete it.
     */
    suspend fun prepare(uri: Uri): File = withContext(Dispatchers.IO) {
        val parent = tempDirectory
        check(parent.isDirectory || parent.mkdirs()) { "Unable to create import storage" }
        val temporary = File.createTempFile("import-", ".tmp", parent)
        try {
            val input = application.contentResolver.openInputStream(uri) ?: error("Unable to read file")
            input.use { source ->
                temporary.outputStream().buffered().use { target ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        target.write(buffer, 0, count)
                    }
                }
            }
            coroutineContext.ensureActive()
            check(temporary.length() > 0L) { "Empty file" }
            temporary
        } catch (e: Throwable) {
            temporary.delete()
            throw e
        }
    }

    /**
     * Moves a prepared temp file into durable storage. Call inside [withLock].
     */
    suspend fun commit(sourceUri: String, temporary: File, extension: String): File =
        withContext(Dispatchers.IO) {
            val parent = directory
            check(parent.isDirectory || parent.mkdirs()) { "Unable to create book storage" }
            val destination = File(parent, externalSnapshotName(sourceUri, extension))
            moveFileAtomically(temporary, destination)
            destination
        }

    /** Call inside [withLock] so deletion and concurrent imports cannot race. */
    fun delete(sourceUri: String) {
        val base = externalSnapshotBase(sourceUri)
        directory.listFiles { file -> file.isFile && file.name.startsWith("$base.") }
            ?.forEach { it.delete() }
    }

    /**
     * Marks the snapshot for [sourceUri] as needed by an in-flight import or
     * pending multi-book selection, so storage cleanup will not delete it
     * before its DB row exists. Release the returned lease when the import ends.
     */
    internal fun retainImport(sourceUri: String): ExternalImportLease =
        activeImports.retain(externalSnapshotBase(sourceUri))

    internal fun activeSnapshotBases(): Set<String> = activeImports.activeBases()

    internal fun isImportActive(sourceUri: String): Boolean =
        activeImports.isActive(externalSnapshotBase(sourceUri))
}

internal class ImportLeaseRegistry {
    private val counts = mutableMapOf<String, Int>()

    fun retain(base: String): ExternalImportLease {
        synchronized(counts) {
            counts[base] = (counts[base] ?: 0) + 1
        }
        return ExternalImportLease { release(base) }
    }

    private fun release(base: String) {
        synchronized(counts) {
            val count = counts[base] ?: return
            if (count <= 1) counts.remove(base) else counts[base] = count - 1
        }
    }

    fun activeBases(): Set<String> = synchronized(counts) { counts.keys.toSet() }

    fun isActive(base: String): Boolean = synchronized(counts) { counts.containsKey(base) }
}

class ExternalImportLease internal constructor(
    private val onRelease: () -> Unit
) {
    private val released = AtomicBoolean(false)

    fun release() {
        if (released.compareAndSet(false, true)) onRelease()
    }
}
