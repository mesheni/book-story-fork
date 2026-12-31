/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveValidatorTest {
    private val metadata = encodeBackupMetadata(
        BackupSnapshot(
            tables = mapOf("BookEntity" to listOf(mapOf("id" to BackupValue.Integer(1)))),
            preferences = mapOf("reading_statistics_enabled" to BackupValue.Flag(true))
        )
    ).toByteArray(Charsets.UTF_8)

    private fun validBundle(ids: List<Long> = listOf(1), covers: List<Long> = emptyList()): ByteArray {
        val output = ByteArrayOutputStream()
        writeBackupBundle(
            output,
            metadata,
            ids,
            openBook = { id -> ByteArrayInputStream("book-$id-content".toByteArray()) },
            coverIds = covers,
            openCover = { id -> ByteArrayInputStream("cover-$id-content".toByteArray()) }
        )
        return output.toByteArray()
    }

    private fun storedZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().also { it.update(bytes) }.value
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    @Test
    fun acceptsValidBundleAndCallsSnapshotValidator(): Unit = runBlocking {
        var validated: BackupSnapshot? = null
        val snapshot = validateBackupBundle(
            input = ByteArrayInputStream(validBundle()),
            expectedBookIds = setOf(1),
            validateSnapshot = { validated = it }
        )
        assertEquals(1, snapshot.tables.getValue("BookEntity").size)
        assertTrue(validated === snapshot)
    }

    @Test
    fun rejectsMissingOrExtraBookEntries(): Unit = runBlocking {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(
                    input = ByteArrayInputStream(validBundle(ids = listOf(1))),
                    expectedBookIds = setOf(1, 2),
                    validateSnapshot = {}
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(
                    input = ByteArrayInputStream(validBundle(ids = listOf(1, 2))),
                    expectedBookIds = setOf(1),
                    validateSnapshot = {}
                )
            }
        }
    }

    @Test
    fun rejectsCorruptedBookBytes(): Unit = runBlocking {
        val bytes = storedZip(
            listOf(
                "metadata.json" to metadata,
                "books/1" to "BOOKDATA".toByteArray()
            )
        )
        val marker = "BOOKDATA".toByteArray()
        val index = (0..bytes.size - marker.size).first { start ->
            marker.indices.all { bytes[start + it] == marker[it] }
        }
        bytes[index] = (bytes[index].toInt() xor 0xFF).toByte()

        assertThrows(Exception::class.java) {
            runBlocking {
                validateBackupBundle(
                    input = ByteArrayInputStream(bytes),
                    expectedBookIds = setOf(1),
                    validateSnapshot = {}
                )
            }
        }
    }

    @Test
    fun rejectsUnknownEntriesAndMissingMetadata(): Unit = runBlocking {
        val unknown = storedZip(listOf("metadata.json" to metadata, "evil.txt" to "x".toByteArray()))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(ByteArrayInputStream(unknown), null, {})
            }
        }

        val nullExpected = storedZip(listOf("metadata.json" to metadata, "books/2" to "x".toByteArray()))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(ByteArrayInputStream(nullExpected), null, {})
            }
        }

        val noMetadata = storedZip(listOf("books/1" to "x".toByteArray()))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(ByteArrayInputStream(noMetadata), null, {})
            }
        }
    }

    @Test
    fun acceptsCoversForBooksInMetadata(): Unit = runBlocking {
        val snapshot = validateBackupBundle(
            input = ByteArrayInputStream(validBundle(covers = listOf(1))),
            expectedBookIds = setOf(1),
            validateSnapshot = {}
        )
        assertEquals(1, snapshot.tables.getValue("BookEntity").size)
    }

    @Test
    fun rejectsCoversMissingFromMetadataAndCorruptedCoverBytes(): Unit = runBlocking {
        val missingMetadataCover = storedZip(
            listOf(
                "metadata.json" to metadata,
                "books/1" to "BOOK".toByteArray(),
                "covers/2" to "COVER".toByteArray()
            )
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(ByteArrayInputStream(missingMetadataCover), null, {})
            }
        }

        val bytes = storedZip(
            listOf(
                "metadata.json" to metadata,
                "books/1" to "BOOK".toByteArray(),
                "covers/1" to "COVER".toByteArray()
            )
        )
        val marker = "COVER".toByteArray()
        val index = (0..bytes.size - marker.size).first { start ->
            marker.indices.all { bytes[start + it] == marker[it] }
        }
        bytes[index] = (bytes[index].toInt() xor 0xFF).toByte()

        assertThrows(Exception::class.java) {
            runBlocking {
                validateBackupBundle(ByteArrayInputStream(bytes), setOf(1), {})
            }
        }
    }

    @Test
    fun rejectsMissingOrUnexpectedCoversWhenExactSetExpected(): Unit = runBlocking {
        val snapshot = validateBackupBundle(
            input = ByteArrayInputStream(validBundle(covers = listOf(1))),
            expectedBookIds = setOf(1),
            validateSnapshot = {},
            expectedCoverIds = setOf(1)
        )
        assertEquals(1, snapshot.tables.getValue("BookEntity").size)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(
                    input = ByteArrayInputStream(validBundle(covers = emptyList())),
                    expectedBookIds = setOf(1),
                    validateSnapshot = {},
                    expectedCoverIds = setOf(1)
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                validateBackupBundle(
                    input = ByteArrayInputStream(validBundle(covers = listOf(1))),
                    expectedBookIds = setOf(1),
                    validateSnapshot = {},
                    expectedCoverIds = emptySet()
                )
            }
        }
    }

    @Test
    fun propagatesSnapshotValidatorFailure(): Unit = runBlocking {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                validateBackupBundle(
                    input = ByteArrayInputStream(validBundle()),
                    expectedBookIds = setOf(1),
                    validateSnapshot = { error("bad schema") }
                )
            }
        }
    }
}
