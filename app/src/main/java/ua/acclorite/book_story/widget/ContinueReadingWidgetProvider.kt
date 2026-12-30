/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ua.acclorite.book_story.R
import ua.acclorite.book_story.core.helpers.calculateProgress
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.presentation.main.MainActivity

class ContinueReadingWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_CONTINUE_READING = "ua.acclorite.book_story.action.CONTINUE_READING"
        const val EXTRA_BOOK_ID = "book_id"

        suspend fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, ContinueReadingWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                updateWidgets(appContext, manager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray
        ) {
            val entryPoint = EntryPointAccessors.fromApplication(
                context,
                WidgetEntryPoint::class.java
            )
            val book = runCatching { entryPoint.getLastReadBookUseCase()() }.getOrNull()
            widgetIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, buildRemoteViews(context, book))
            }
        }

        fun buildRemoteViews(context: Context, book: Book?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_continue_reading)
            val intent = if (book != null) {
                Intent(context, MainActivity::class.java).apply {
                    action = ACTION_CONTINUE_READING
                    putExtra(EXTRA_BOOK_ID, book.id)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            } else {
                Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_MAIN
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                book?.id ?: 0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            if (book == null) {
                views.setTextViewText(
                    R.id.widget_book_title,
                    context.getString(R.string.continue_reading_widget_no_book)
                )
                views.setTextViewText(R.id.widget_progress, "")
            } else {
                views.setTextViewText(R.id.widget_book_title, book.title)
                val progress = if (book.pdfOpenMode?.name == "NATIVE_PDF") {
                    book.pdfProgress
                } else {
                    book.progress
                }.coerceIn(0f, 1f)
                views.setTextViewText(
                    R.id.widget_progress,
                    context.getString(
                        R.string.continue_reading_widget_progress,
                        progress.calculateProgress(1)
                    )
                )
            }
            return views
        }
    }
}
