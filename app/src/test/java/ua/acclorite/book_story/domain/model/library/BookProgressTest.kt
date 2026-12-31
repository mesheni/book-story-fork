/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class BookProgressTest {
    private lateinit var originalLocale: Locale

    @Before
    fun pinLocale() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }
    @Test
    fun nativePdfUsesPdfProgressAndOtherFormatsUseTextProgress() {
        val pdf = Book.default.copy(pdfOpenMode = PdfOpenMode.NATIVE_PDF, progress = 0.1f, pdfProgress = 0.5f)
        val epub = Book.default.copy(pdfOpenMode = null, progress = 0.25f, pdfProgress = 0.9f)
        val pdfText = Book.default.copy(pdfOpenMode = PdfOpenMode.TEXT, progress = 0.3f, pdfProgress = 0.9f)

        assertEquals(0.5f, pdf.displayProgress(), 0.0001f)
        assertEquals(50, pdf.displayProgressPercent())
        assertEquals(0.25f, epub.displayProgress(), 0.0001f)
        assertEquals(25, epub.displayProgressPercent())
        assertEquals(0.3f, pdfText.displayProgress(), 0.0001f)

        assertEquals(1f, Book.default.copy(progress = 2f).displayProgress(), 0.0001f)
        assertEquals(0f, Book.default.copy(progress = -1f).displayProgress(), 0.0001f)
    }

    @Test
    fun displayProgressTextFormatsModeAwareProgress() {
        val pdf = Book.default.copy(pdfOpenMode = PdfOpenMode.NATIVE_PDF, progress = 0.1f, pdfProgress = 0.5f)
        val epub = Book.default.copy(progress = 0.1234f, pdfProgress = 0.9f)
        val pdfText = Book.default.copy(pdfOpenMode = PdfOpenMode.TEXT, progress = 0.3f, pdfProgress = 0.9f)

        assertEquals("50%", pdf.displayProgressText())
        assertEquals("50%", pdf.displayProgressText(0))
        assertEquals("12.3%", epub.displayProgressText())
        assertEquals("12%", epub.displayProgressText(0))
        assertEquals("30%", pdfText.displayProgressText())
        assertEquals("100%", Book.default.copy(progress = 2f).displayProgressText())
        assertEquals("0%", Book.default.copy(progress = -1f).displayProgressText())
    }
}
