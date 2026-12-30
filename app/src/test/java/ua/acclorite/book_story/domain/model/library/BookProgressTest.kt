/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import org.junit.Assert.assertEquals
import org.junit.Test

class BookProgressTest {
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
}
