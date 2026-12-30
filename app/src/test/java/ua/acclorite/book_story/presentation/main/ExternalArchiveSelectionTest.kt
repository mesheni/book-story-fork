/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.library.Book

class ExternalArchiveSelectionTest {
    private val sourceUri = "content://provider/downloads/books.fb2.zip"

    private fun book(
        id: Int = 0,
        archiveEntry: String?,
        contentHash: String? = null,
        source: String = sourceUri
    ) = Book(
        id = id,
        title = archiveEntry ?: "Book",
        author = UIText.StringValue("Достоевский"),
        description = null,
        filePath = "books.fb2.zip",
        coverImage = null,
        sourceUri = source,
        scrollIndex = 0,
        scrollOffset = 0,
        progress = 0f,
        lastOpened = null,
        categories = emptyList(),
        contentHash = contentHash,
        archiveEntry = archiveEntry
    )

    @Test
    fun archiveRowsDoNotMatchStandaloneExternalLookup() {
        val archiveBooks = listOf(
            book(id = 1, archiveEntry = "crime.fb2", contentHash = "hash-1"),
            book(id = 2, archiveEntry = "idiot.fb2", contentHash = "hash-2")
        )

        assertNull(findExistingExternalBook(archiveBooks, sourceUri, archiveEntry = null))
        assertNotNull(findExistingExternalBook(archiveBooks, sourceUri, archiveEntry = "idiot.fb2"))
    }

    @Test
    fun reopeningMultiBookArchiveOffersPickerInsteadOfOpeningAlreadyAddedBook() {
        val existing = listOf(book(id = 1, archiveEntry = "crime.fb2", contentHash = "hash-1"))
        val prepared = listOf(
            book(archiveEntry = "crime.fb2", contentHash = "hash-1") to null,
            book(archiveEntry = "idiot.fb2", contentHash = "hash-2") to null
        )

        val decision = decideExternalOpen(existing, sourceUri, prepared)

        assertEquals(ExternalOpenDecision.ShowPicker, decision)
    }

    @Test
    fun selectingAnotherBookFromSameArchiveAddsItWhileExistingEntryOpens() {
        val existing = listOf(
            book(id = 1, archiveEntry = "crime.fb2", contentHash = "hash-1"),
            book(id = 2, archiveEntry = "idiot.fb2", contentHash = "hash-2")
        )
        val crime = book(archiveEntry = "crime.fb2", contentHash = "hash-1") to null
        val idiot = book(archiveEntry = "idiot.fb2", contentHash = "hash-2") to null
        val brothers = book(archiveEntry = "brothers.fb2", contentHash = "hash-3") to null

        val existingDecision = decidePendingSelection(existing, sourceUri, crime)
        val secondExistingDecision = decidePendingSelection(existing, sourceUri, idiot)
        val newDecision = decidePendingSelection(existing, sourceUri, brothers)

        assertEquals(PendingSelectionDecision.OpenExisting(1), existingDecision)
        assertEquals("Same source URI must not collapse different archive entries",
            PendingSelectionDecision.OpenExisting(2), secondExistingDecision)
        assertTrue(newDecision is PendingSelectionDecision.AddBook)
        assertEquals(
            "brothers.fb2",
            (newDecision as PendingSelectionDecision.AddBook).book.archiveEntry
        )
    }

    @Test
    fun standaloneAndSingleEntryArchiveReopenExistingRows() {
        val standalone = book(id = 5, archiveEntry = null, contentHash = "pdf")
        assertEquals(
            ExternalOpenDecision.OpenExisting(5),
            decideExternalOpen(listOf(standalone), sourceUri, listOf(standalone to null))
        )

        val singleArchive = book(id = 6, archiveEntry = "crime.fb2", contentHash = "h1")
        assertEquals(
            ExternalOpenDecision.OpenExisting(6),
            decideExternalOpen(
                listOf(singleArchive),
                sourceUri,
                listOf(book(archiveEntry = "crime.fb2", contentHash = "h1") to null)
            )
        )
        assertEquals(
            ExternalOpenDecision.AddBook(standalone, null),
            decideExternalOpen(emptyList(), sourceUri, listOf(standalone to null))
        )
    }
}
