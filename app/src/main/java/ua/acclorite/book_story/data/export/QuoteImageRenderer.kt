/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

data class QuoteImageData(
    val quote: String,
    val bookTitle: String,
    val author: String,
    val accentColor: Int
)

/** Renders a shareable 1080×1350 quote card (quote + book title + author). */
object QuoteImageRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    private const val MARGIN = 64f
    private const val CARD_INSET = 56f
    private const val TEXT_PADDING = 88f

    fun render(data: QuoteImageData): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val background = Color.rgb(247, 243, 234)
        val cardColor = Color.rgb(255, 253, 248)
        val textColor = Color.rgb(31, 29, 26)
        val secondaryColor = Color.rgb(92, 86, 78)

        canvas.drawColor(background)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardColor }
        canvas.drawRoundRect(
            RectF(
                CARD_INSET,
                CARD_INSET,
                WIDTH - CARD_INSET,
                HEIGHT - CARD_INSET
            ),
            44f,
            44f,
            cardPaint
        )

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = data.accentColor }
        canvas.drawRoundRect(
            RectF(CARD_INSET + 28f, CARD_INSET + 98f, CARD_INSET + 40f, HEIGHT - CARD_INSET - 98f),
            6f,
            6f,
            accentPaint
        )

        val contentLeft = CARD_INSET + TEXT_PADDING
        val contentWidth = (WIDTH - contentLeft - CARD_INSET - TEXT_PADDING).toInt().coerceAtLeast(200)

        // Decorative opening quote mark.
        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = data.accentColor
            alpha = 150
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 120f
        }
        canvas.drawText("“", contentLeft, CARD_INSET + 150f, markPaint)

        val quoteTop = CARD_INSET + 170f
        val quoteBottom = HEIGHT - CARD_INSET - 300f
        val quoteLayout = buildQuoteLayout(
            quote = data.quote.trim().ifEmpty { "…" },
            maxWidth = contentWidth,
            maxHeight = (quoteBottom - quoteTop).toInt().coerceAtLeast(120),
            textColor = textColor
        )
        canvas.save()
        canvas.translate(contentLeft, quoteTop)
        quoteLayout.draw(canvas)
        canvas.restore()

        val bottomAreaTop = (HEIGHT - CARD_INSET - 280f).coerceAtLeast(quoteTop + quoteLayout.height + 24f)
        val titleLayout = buildStaticLayout(
            text = data.bookTitle.trim(),
            textSize = 40f,
            color = textColor,
            bold = true,
            width = contentWidth,
            maxLines = 2
        )
        canvas.save()
        canvas.translate(contentLeft, bottomAreaTop)
        titleLayout.draw(canvas)
        canvas.restore()

        if (data.author.isNotBlank()) {
            val authorLayout = buildStaticLayout(
                text = data.author.trim(),
                textSize = 34f,
                color = secondaryColor,
                bold = false,
                width = contentWidth,
                maxLines = 2
            )
            canvas.save()
            canvas.translate(contentLeft, bottomAreaTop + titleLayout.height + 12f)
            authorLayout.draw(canvas)
            canvas.restore()
        }

        return bitmap
    }

    private fun buildQuoteLayout(
        quote: String,
        maxWidth: Int,
        maxHeight: Int,
        textColor: Int
    ): StaticLayout {
        var size = when {
            quote.length <= 120 -> 54f
            quote.length <= 260 -> 46f
            quote.length <= 500 -> 38f
            else -> 32f
        }
        var layout = buildQuoteStaticLayout(quote, size, textColor, maxWidth, maxLines = 16)
        while (layout.height > maxHeight && size > 22f) {
            size -= 2f
            layout = buildQuoteStaticLayout(quote, size, textColor, maxWidth, maxLines = 16)
        }
        return layout
    }

    private fun buildQuoteStaticLayout(
        quote: String,
        textSize: Float,
        color: Int,
        width: Int,
        maxLines: Int
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        return StaticLayout.Builder.obtain(quote, 0, quote.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.25f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun buildStaticLayout(
        text: String,
        textSize: Float,
        color: Int,
        bold: Boolean,
        width: Int,
        maxLines: Int
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            typeface = Typeface.create(
                Typeface.SANS_SERIF,
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.2f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    /** Writes the quote card PNG into the cache and returns its FileProvider URI. */
    fun saveToCache(context: Context, fileName: String, data: QuoteImageData): Uri {
        val directory = File(context.cacheDir, "quote-images").apply { mkdirs() }
        val file = File(directory, fileName)
        val bitmap = render(data)
        try {
            FileOutputStream(file).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
        } finally {
            bitmap.recycle()
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }
}
