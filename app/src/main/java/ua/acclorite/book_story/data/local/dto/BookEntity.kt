/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.dto

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import ua.acclorite.book_story.data.converter.CategoryConverter
import ua.acclorite.book_story.data.converter.StringListConverter

@Entity(indices = [Index("contentHash")])
@TypeConverters(CategoryConverter::class, StringListConverter::class)
data class BookEntity(
    @PrimaryKey(true) val id: Int = 0,
    val title: String,
    val author: String,
    val description: String?,
    val filePath: String,
    val scrollIndex: Int,
    val scrollOffset: Int,
    val progress: Float,
    val image: String? = null,
    @ColumnInfo(defaultValue = "[]") val categories: List<Int>,
    @ColumnInfo(defaultValue = "NULL") val sourceUri: String? = null,
    @ColumnInfo(defaultValue = "NULL") val pdfOpenMode: String? = null,
    @ColumnInfo(defaultValue = "0") val pdfPage: Int = 0,
    @ColumnInfo(defaultValue = "0.0") val pdfProgress: Float = 0f,
    @ColumnInfo(defaultValue = "NULL") val contentHash: String? = null,
    @ColumnInfo(defaultValue = "NULL") val archiveEntry: String? = null,
    @ColumnInfo(defaultValue = "NULL") val series: String? = null,
    @ColumnInfo(defaultValue = "NULL") val seriesIndex: Float? = null,
    @ColumnInfo(defaultValue = "NULL") val manualSeriesOrder: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val tags: List<String>? = null,
    @ColumnInfo(defaultValue = "NULL") val estimatedMinutesLeft: Int? = null
)