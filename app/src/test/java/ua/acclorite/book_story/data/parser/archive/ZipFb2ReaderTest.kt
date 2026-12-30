/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.archive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ua.acclorite.book_story.data.parser.file.Fb2MetadataParser
import ua.acclorite.book_story.data.parser.file.Fb2ZipFileParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipFb2ReaderTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun fb2(title: String, author: String = "Достоевский", body: String = "Текст") = """
        <?xml version="1.0" encoding="UTF-8"?>
        <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
            <description>
                <title-info>
                    <book-title>$title</book-title>
                    <author><first-name>$author</first-name></author>
                </title-info>
            </description>
            <body><section><p>$body</p></section></body>
        </FictionBook>
    """.trimIndent()

    private fun zipFile(entries: List<Pair<String, ByteArray>>): File {
        val file = File.createTempFile("book", ".fb2.zip", temp.root)
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            entries.forEach { (name, bytes) ->
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().also { it.update(bytes) }.value
                }
                zip.putNextEntry(entry)
                if (!name.endsWith("/")) zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun readsSingleFb2Entry() {
        val content = fb2("Преступление и наказание").toByteArray()
        val file = zipFile(listOf("crime.fb2" to content))
        val entries = ZipFb2Reader.readFb2Entries(file)
        assertEquals(1, entries.size)
        assertEquals("crime.fb2", entries.single().name)
        assertTrue(entries.single().bytes.contentEquals(content))
    }

    @Test
    fun parsesAllBooksFromMultiBookArchive() {
        val file = zipFile(
            listOf(
                "folder/" to ByteArray(0),
                "readme.txt" to "not a book".toByteArray(),
                "crime.fb2" to fb2("Преступление и наказание").toByteArray(),
                "idiot.fb2" to fb2("Идиот", author = "Фёдор Достоевский").toByteArray()
            )
        )
        val books = Fb2ZipFileParser(Fb2MetadataParser()).parseArchive(file, "/storage/book.fb2.zip")
        assertEquals(listOf("Преступление и наказание", "Идиот"), books.map { it.title })
        assertEquals(listOf("crime.fb2", "idiot.fb2"), books.map { it.archiveEntry })
        assertTrue(books.all { it.filePath == "/storage/book.fb2.zip" })
        assertTrue(books.all { it.id == 0 })
        assertEquals("Достоевский", books[0].author.getAsString())
        assertEquals("Фёдор Достоевский", books[1].author.getAsString())
    }

    @Test
    fun rejectsCorruptArchive() {
        val file = zipFile(listOf("crime.fb2" to fb2("Преступление и наказание").toByteArray()))
        val bytes = file.readBytes()
        val truncated = temp.newFile("corrupt.fb2.zip").apply { writeBytes(bytes.copyOf(bytes.size / 2)) }
        assertThrows(Exception::class.java) { ZipFb2Reader.readFb2Entries(truncated) }
        assertThrows(Exception::class.java) {
            Fb2ZipFileParser(Fb2MetadataParser()).parseArchive(truncated, "/lib/corrupt.fb2.zip")
        }
    }

    @Test
    fun rejectsCorruptedPayloadByte() {
        val content = fb2("Преступление и наказание").toByteArray()
        val file = zipFile(listOf("crime.fb2" to content))
        val bytes = file.readBytes()
        val marker = "<body>".toByteArray()
        val index = (0..bytes.size - marker.size).first { start ->
            marker.indices.all { bytes[start + it] == marker[it] }
        }
        bytes[index + 1] = (bytes[index + 1].toInt() xor 1).toByte()
        file.writeBytes(bytes)
        assertThrows(Exception::class.java) { ZipFb2Reader.readFb2Entries(file) }
    }

    @Test
    fun streamingEntryReadVerifiesCrcAndPerEntryLimit() {
        val bytes = "hello".toByteArray()
        val crc = CRC32().also { it.update(bytes) }.value
        assertEquals("hello", String(readFb2EntryBytes(ByteArrayInputStream(bytes), crc, maxBytes = 16)))
        assertThrows(IllegalArgumentException::class.java) {
            readFb2EntryBytes(ByteArrayInputStream(bytes), crc + 1, maxBytes = 16)
        }
        assertThrows(IllegalArgumentException::class.java) {
            readFb2EntryBytes(ByteArrayInputStream(bytes), crc, maxBytes = 4)
        }
    }

    @Test
    fun streamingEntryReadStopsAtBudgetInsteadOfConsumingWholeEntry() {
        val payload = ByteArray(64 * 1024) { 'a'.code.toByte() }
        val crc = CRC32().also { it.update(payload) }.value
        var bytesRead = 0
        val counting = object : java.io.InputStream() {
            private var position = 0
            override fun read(): Int {
                if (position >= payload.size) return -1
                bytesRead++
                return payload[position++].toInt() and 0xFF
            }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= payload.size) return -1
                val count = minOf(length, payload.size - position)
                System.arraycopy(payload, position, buffer, offset, count)
                position += count
                bytesRead += count
                return count
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            readFb2EntryBytes(counting, crc, maxBytes = 1024)
        }
        // Only the current 8 KiB buffer chunk may be read before the budget check fails.
        assertTrue("Read $bytesRead bytes despite 1024 byte budget", bytesRead <= 8192)
        assertTrue("Entry was fully consumed", bytesRead < payload.size)
    }

    @Test
    fun rejectsArchiveWhenRemainingTotalBudgetCannotFitNextEntry() {
        val first = fb2("First").toByteArray()
        val second = fb2("Second").toByteArray()
        val file = zipFile(listOf("first.fb2" to first, "second.fb2" to second))

        // Exact total budget still succeeds.
        val exact = ZipFb2Reader.readFb2Entries(
            archive = file,
            maxEntries = 10,
            maxEntryBytes = 1024 * 1024,
            maxTotalBytes = (first.size + second.size).toLong()
        )
        assertEquals(listOf("first.fb2", "second.fb2"), exact.map { it.name })

        // One byte short: the second entry cannot fit in the remaining budget.
        assertThrows(IllegalArgumentException::class.java) {
            ZipFb2Reader.readFb2Entries(
                archive = file,
                maxEntries = 10,
                maxEntryBytes = 1024 * 1024,
                maxTotalBytes = (first.size + second.size - 1).toLong()
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ZipFb2Reader.readFb2Entries(
                archive = file,
                maxEntries = 10,
                maxEntryBytes = 1024 * 1024,
                maxTotalBytes = first.size.toLong() + second.size / 2L
            )
        }
    }

    @Test
    fun remainingTotalBudgetBoundsStreamingReadOfEntryWithUnknownSize() {
        val payload = ByteArray(64 * 1024) { 'b'.code.toByte() }
        val crc = CRC32().also { it.update(payload) }.value
        var bytesRead = 0
        val counting = object : java.io.InputStream() {
            private var position = 0
            override fun read(): Int {
                if (position >= payload.size) return -1
                bytesRead++
                return payload[position++].toInt() and 0xFF
            }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= payload.size) return -1
                val count = minOf(length, payload.size - position)
                System.arraycopy(payload, position, buffer, offset, count)
                position += count
                bytesRead += count
                return count
            }
        }

        assertThrows(IllegalArgumentException::class.java) {
            readFb2EntryWithinBudget(
                name = "unknown.fb2",
                declaredSize = -1L,
                expectedCrc = crc,
                maxEntryBytes = 1024 * 1024,
                remainingTotalBytes = 1024L
            ) { counting }
        }
        assertTrue("Read $bytesRead bytes despite 1024 byte remaining budget", bytesRead <= 8192)
        assertTrue("Entry was fully consumed", bytesRead < payload.size)
    }

    @Test
    fun rejectsArchiveWithoutFb2EntriesOrWithEmptyEntry() {
        val noBooks = zipFile(listOf("readme.txt" to "hello".toByteArray()))
        assertThrows(IllegalArgumentException::class.java) { ZipFb2Reader.readFb2Entries(noBooks) }

        val emptyBook = zipFile(listOf("empty.fb2" to ByteArray(0)))
        assertThrows(IllegalArgumentException::class.java) { ZipFb2Reader.readFb2Entries(emptyBook) }
    }

    @Test
    fun rejectsUnsafeEntryNames() {
        val traversal = zipFile(listOf("../evil.fb2" to fb2("Evil").toByteArray()))
        assertThrows(IllegalArgumentException::class.java) { ZipFb2Reader.readFb2Entries(traversal) }
        val absolute = zipFile(listOf("/evil.fb2" to fb2("Evil").toByteArray()))
        assertThrows(IllegalArgumentException::class.java) { ZipFb2Reader.readFb2Entries(absolute) }
    }

    @Test
    fun rejectsWholeArchiveWhenAnyEntryIsNotValidFb2() {
        val file = zipFile(
            listOf(
                "good.fb2" to fb2("Good book").toByteArray(),
                "broken.fb2" to "<html><body>not fb2</body></html>".toByteArray()
            )
        )
        assertThrows(IllegalArgumentException::class.java) {
            Fb2ZipFileParser(Fb2MetadataParser()).parseArchive(file, "/storage/book.fb2.zip")
        }
    }

    @Test
    fun metadataParserValidatesFictionBookRoot() {
        val parser = Fb2MetadataParser()
        assertEquals(
            null,
            parser.parse(
                ByteArrayInputStream("<html><body>no</body></html>".toByteArray()),
                fallbackTitle = "fallback",
                filePath = "/books/x.fb2"
            )
        )
        assertEquals(
            null,
            parser.parse(
                ByteArrayInputStream("not xml at all".toByteArray()),
                fallbackTitle = "fallback",
                filePath = "/books/x.fb2"
            )
        )
        val noTitle = parser.parse(
            ByteArrayInputStream("<FictionBook><body><section><p>Hi</p></section></body></FictionBook>".toByteArray()),
            fallbackTitle = "fallback",
            filePath = "/books/x.fb2"
        )
        assertEquals("fallback", noTitle?.title)
    }
}
