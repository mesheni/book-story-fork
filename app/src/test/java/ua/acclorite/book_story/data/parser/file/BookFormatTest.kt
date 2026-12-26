/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.file

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.presentation.main.externalBookPath
import ua.acclorite.book_story.presentation.main.externalPdfBookPath

class BookFormatTest {
    private val zipMagic = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val pdfMagic = "%PDF-1.7\n".toByteArray()

    @Test
    fun detectsKnownExtensionsCaseInsensitively() {
        assertEquals(BookFormat.PDF, resolveBookFormat("/x/DOCUMENT.PDF", null, null))
        assertEquals(BookFormat.EPUB, resolveBookFormat("book.epub", "application/octet-stream", null))
        assertEquals(BookFormat.FB2, resolveBookFormat("book.FB2", null, null))
        assertEquals(BookFormat.FB2_ZIP, resolveBookFormat("book.fb2.zip", null, null))
        assertEquals(BookFormat.TXT, resolveBookFormat("book.txt", null, null))
        assertEquals(BookFormat.MARKDOWN, resolveBookFormat("book.md", null, null))
        assertEquals(BookFormat.MARKDOWN, resolveBookFormat("book.markdown", null, null))
        assertEquals(BookFormat.HTML, resolveBookFormat("book.html", null, null))
        assertEquals(BookFormat.HTML, resolveBookFormat("book.htm", null, null))
        assertNull(resolveBookFormat("book.docx", null, null))
    }

    @Test
    fun usesMimeWhenNameHasNoExtension() {
        assertEquals(BookFormat.EPUB, resolveBookFormat("document", "application/epub+zip", null))
        assertEquals(BookFormat.FB2, resolveBookFormat("document", "application/x-fictionbook+xml", null))
        assertEquals(BookFormat.MARKDOWN, resolveBookFormat("document", "text/markdown", null))
        assertEquals(BookFormat.TXT, resolveBookFormat("document", "text/plain", null))
        assertEquals(BookFormat.HTML, resolveBookFormat("document", "text/html", null))
    }

    @Test
    fun sniffsMagicBytesWhenNameAndMimeAreImprecise() {
        assertEquals(BookFormat.PDF, resolveBookFormat("unknown_1234", "application/octet-stream", pdfMagic))
        assertEquals(BookFormat.PDF, resolveBookFormat("document", "text/plain", pdfMagic))
        assertEquals(
            BookFormat.FB2,
            resolveBookFormat("document", "application/octet-stream", "<?xml version=\"1.0\"?><FictionBook><body/></FictionBook>".toByteArray())
        )
        assertEquals(
            BookFormat.HTML,
            resolveBookFormat("document", null, "<!DOCTYPE html><html><body>x</body></html>".toByteArray())
        )
        assertEquals(BookFormat.TXT, resolveBookFormat("document", "application/octet-stream", "Просто текст".toByteArray()))
        assertNull(resolveBookFormat("document", "application/octet-stream", ByteArray(64) { 0 }))
    }

    @Test
    fun zipMagicIsResolvedByEntries() {
        assertEquals(
            BookFormat.EPUB,
            resolveBookFormat("archive.zip", "application/zip", zipMagic, listOf("META-INF/container.xml", "OEBPS/content.opf"))
        )
        assertEquals(
            BookFormat.FB2_ZIP,
            resolveBookFormat("archive.zip", "application/zip", zipMagic, listOf("book.fb2"))
        )
        assertEquals(
            BookFormat.FB2_ZIP,
            resolveBookFormat("book.fb2.zip", "application/octet-stream", zipMagic, listOf("book.fb2"))
        )
        assertEquals(
            BookFormat.EPUB,
            resolveBookFormat("book.epub", "application/zip", zipMagic, listOf("content.opf"))
        )
        assertNull(resolveBookFormat("archive.zip", "application/zip", zipMagic, listOf("readme.txt")))
    }

    @Test
    fun extensionWinsOverWeakMimeButNotMagic() {
        assertEquals(BookFormat.MARKDOWN, resolveBookFormat("notes.md", "text/plain", "plain".toByteArray()))
        assertEquals(BookFormat.PDF, resolveBookFormat("document", "text/plain", pdfMagic))
    }

    @Test
    fun supportedExtensionListIncludesEveryOpenableFormat() {
        val extensions = ua.acclorite.book_story.core.data.ExtensionsData.fileExtensions
        assertTrue(extensions.containsAll(listOf(".epub", ".pdf", ".fb2", ".fb2.zip", ".txt", ".html", ".htm", ".md", ".markdown")))
    }

    @Test
    fun buildsGenericExternalBookPathWithCorrectExtension() {
        assertEquals("/books/document.PDF", externalPdfBookPath("/books/document.PDF", "ignored"))
        assertEquals("document.pdf", externalPdfBookPath("", "document.pdf"))
        assertEquals("untitled.pdf", externalPdfBookPath("", "untitled"))

        assertEquals("book.epub", externalBookPath("", "book.epub", BookFormat.EPUB))
        assertEquals("/x/book.epub", externalBookPath("/x/book.epub", "book.epub", BookFormat.EPUB))
        assertEquals("book.epub", externalBookPath("", "book", BookFormat.EPUB))
        assertEquals("book.fb2.zip", externalBookPath("", "book", BookFormat.FB2_ZIP))
        assertEquals("/x/book.fb2.zip", externalBookPath("/x/book.fb2.zip", "book.fb2.zip", BookFormat.FB2_ZIP))
        assertEquals("book.zip", externalBookPath("", "book.zip", BookFormat.FB2_ZIP))
        assertEquals("notes.txt", externalBookPath("", "notes", BookFormat.TXT))
        assertEquals("notes.md", externalBookPath("", "notes", BookFormat.MARKDOWN))
        assertEquals("page.htm", externalBookPath("", "page.htm", BookFormat.HTML))
        assertEquals("/dir/page.html", externalBookPath("/dir/page.html", "page", BookFormat.HTML))
    }
}
