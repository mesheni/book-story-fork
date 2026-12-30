/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.library

import android.net.Uri
import android.os.Parcelable
import androidx.compose.runtime.Immutable
import kotlinx.parcelize.Parcelize
import ua.acclorite.book_story.core.ui.UIText

@Parcelize
@Immutable
data class Book(
    val id: Int = 0,

    val title: String,
    val author: UIText,
    val description: String?,

    val filePath: String,
    val coverImage: Uri?,

    /** Original URI is required for standalone documents opened through another app. */
    val sourceUri: String? = null,

    /** Null means that the user has not selected a PDF opening mode yet. */
    val pdfOpenMode: PdfOpenMode? = null,
    val pdfPage: Int = 0,
    val pdfProgress: Float = 0f,

    val scrollIndex: Int,
    val scrollOffset: Int,
    val progress: Float,

    val lastOpened: Long?,
    val categories: List<Int>,

    /** SHA-256 of the book's content used to tell exact duplicates from other editions. */
    val contentHash: String? = null,

    /** Entry name inside an FB2.ZIP archive, null for regular files. */
    val archiveEntry: String? = null,

    /** Book series name parsed from metadata or edited by the user. */
    val series: String? = null,

    /** Volume number inside the series parsed from metadata. */
    val seriesIndex: Float? = null,

    /** User override for the volume order inside the series. */
    val manualSeriesOrder: Int? = null,

    /** Free-form user tags. */
    val tags: List<String> = emptyList(),

    /** Estimated remaining reading time in minutes, when known. */
    val estimatedMinutesLeft: Int? = null
) : Parcelable {
    companion object {
        val default = Book(
            id = -1,
            title = "",
            author = UIText.StringValue(""),
            description = null,
            filePath = "",
            coverImage = null,
            sourceUri = null,
            pdfOpenMode = null,
            pdfPage = 0,
            pdfProgress = 0f,
            scrollIndex = 0,
            scrollOffset = 0,
            progress = 0f,
            lastOpened = null,
            categories = emptyList(),
            contentHash = null,
            archiveEntry = null
        )
    }
}