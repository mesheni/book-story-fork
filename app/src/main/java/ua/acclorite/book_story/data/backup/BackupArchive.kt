package ua.acclorite.book_story.data.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal const val MAX_BACKUP_METADATA_BYTES = 32L * 1024 * 1024
internal const val MAX_BACKUP_BOOK_BYTES = 512L * 1024 * 1024
internal const val MAX_BACKUP_COVER_BYTES = 16L * 1024 * 1024
internal const val MAX_BACKUP_TOTAL_BYTES = 4L * 1024 * 1024 * 1024
internal const val MAX_BACKUP_ENTRIES = 100_000
internal val BACKUP_BOOK_ENTRY = Regex("books/([1-9][0-9]*)")
internal val BACKUP_COVER_ENTRY = Regex("covers/([1-9][0-9]*)")

fun writeBackupBundle(
    output: OutputStream,
    metadata: ByteArray,
    bookIds: List<Long>,
    openBook: (Long) -> InputStream,
    coverIds: List<Long> = emptyList(),
    openCover: (Long) -> InputStream = { error("Missing cover $it") }
) {
    require(
        metadata.size <= MAX_BACKUP_METADATA_BYTES &&
                bookIds.size <= MAX_BACKUP_ENTRIES &&
                bookIds.all { it > 0 } &&
                bookIds.toSet().size == bookIds.size
    )
    require(
        coverIds.size <= MAX_BACKUP_ENTRIES &&
                coverIds.all { it > 0 } &&
                coverIds.toSet().size == coverIds.size &&
                coverIds.all { it in bookIds }
    ) { "Cover without book" }
    var totalBytes = metadata.size.toLong()
    ZipOutputStream(output).use { zip ->
        zip.putNextEntry(ZipEntry("metadata.json"))
        zip.write(metadata)
        zip.closeEntry()
        bookIds.forEach { id ->
            zip.putNextEntry(ZipEntry("books/$id"))
            openBook(id).use { input ->
                val buffer = ByteArray(8192)
                var size = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    totalBytes += count
                    require(size <= MAX_BACKUP_BOOK_BYTES && totalBytes <= MAX_BACKUP_TOTAL_BYTES) {
                        "Backup is too large"
                    }
                    zip.write(buffer, 0, count)
                }
                require(size > 0) { "Book file is empty" }
            }
            zip.closeEntry()
        }
        coverIds.forEach { id ->
            zip.putNextEntry(ZipEntry("covers/$id"))
            openCover(id).use { input ->
                val buffer = ByteArray(8192)
                var size = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    totalBytes += count
                    require(size <= MAX_BACKUP_COVER_BYTES && totalBytes <= MAX_BACKUP_TOTAL_BYTES) {
                        "Backup is too large"
                    }
                    zip.write(buffer, 0, count)
                }
                require(size > 0) { "Cover file is empty" }
            }
            zip.closeEntry()
        }
    }
}

/** Streams validated book and optional cover entries to caller-owned destinations, never using archive paths. */
fun readBackupBundle(
    input: InputStream,
    openBook: (Long) -> OutputStream,
    openCover: ((Long) -> OutputStream)? = null
): ByteArray {
    var metadata: ByteArray? = null
    val seenBooks = mutableSetOf<Long>()
    val seenCovers = mutableSetOf<Long>()
    var totalBytes = 0L
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            require(!entry.isDirectory) { "Directories are not allowed" }
            val metadataBuffer: ByteArrayOutputStream?
            val output: OutputStream?
            val limit: Long
            if (entry.name == "metadata.json") {
                require(metadata == null) { "Duplicate metadata" }
                metadataBuffer = ByteArrayOutputStream()
                output = metadataBuffer
                limit = MAX_BACKUP_METADATA_BYTES
            } else {
                val bookId = BACKUP_BOOK_ENTRY.matchEntire(entry.name)
                    ?.groupValues?.get(1)?.toLongOrNull()
                val coverId = BACKUP_COVER_ENTRY.matchEntire(entry.name)
                    ?.groupValues?.get(1)?.toLongOrNull()
                when {
                    bookId != null -> {
                        require(seenBooks.add(bookId) && seenBooks.size <= MAX_BACKUP_ENTRIES) {
                            "Invalid book entry"
                        }
                        metadataBuffer = null
                        output = openBook(bookId)
                        limit = MAX_BACKUP_BOOK_BYTES
                    }

                    coverId != null -> {
                        require(seenCovers.add(coverId) && seenCovers.size <= MAX_BACKUP_ENTRIES) {
                            "Invalid cover entry"
                        }
                        metadataBuffer = null
                        output = openCover?.invoke(coverId)
                        limit = MAX_BACKUP_COVER_BYTES
                    }

                    else -> throw IllegalArgumentException("Invalid backup entry")
                }
            }
            val buffer = ByteArray(8192)
            var entryBytes = 0L
            if (output != null) {
                output.use { target ->
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        entryBytes += count
                        totalBytes += count
                        require(entryBytes <= limit && totalBytes <= MAX_BACKUP_TOTAL_BYTES) {
                            "Backup is too large"
                        }
                        target.write(buffer, 0, count)
                    }
                }
            } else {
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    entryBytes += count
                    totalBytes += count
                    require(entryBytes <= limit && totalBytes <= MAX_BACKUP_TOTAL_BYTES) {
                        "Backup is too large"
                    }
                }
            }
            if (metadataBuffer != null) metadata = metadataBuffer.toByteArray()
            zip.closeEntry()
        }
    }
    return requireNotNull(metadata) { "Missing backup metadata" }
}

fun writeBackupMetadata(output: OutputStream, metadata: ByteArray) {
    require(metadata.size <= MAX_BACKUP_METADATA_BYTES) { "Backup metadata is too large" }
    ZipOutputStream(output).use { zip ->
        zip.putNextEntry(ZipEntry("metadata.json"))
        zip.write(metadata)
        zip.closeEntry()
    }
}

/** Reads the metadata-only backup format without extracting paths to disk. */
fun readBackupEntries(input: InputStream, maxMetadataBytes: Int = 32 * 1024 * 1024): Map<String, ByteArray> {
    require(maxMetadataBytes > 0)
    val result = mutableMapOf<String, ByteArray>()
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            require(!entry.isDirectory && entry.name == "metadata.json" && entry.name !in result) { "Invalid backup entry" }
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                require(output.size().toLong() + count <= maxMetadataBytes.toLong()) { "Backup metadata is too large" }
                output.write(buffer, 0, count)
            }
            result[entry.name] = output.toByteArray()
            zip.closeEntry()
        }
    }
    require("metadata.json" in result) { "Missing backup metadata" }
    return result
}
