/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ActivityCalendarCard(
    state: StatisticsState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (LocalDate) -> Unit
) {
    val locale = Locale.getDefault()
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("dd.MM.yyyy", locale) }
    val weekdayLabels = remember(locale) {
        DayOfWeek.values().map { it.getDisplayName(TextStyle.SHORT, locale) }
    }
    val statsByDay = remember(state.calendarDays) {
        state.calendarDays.associateBy { it.dayEpoch }
    }
    val maxDuration = (state.calendarDays.maxOfOrNull { it.durationMillis } ?: 0L).coerceAtLeast(1L)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.calendar_previous_month)
                    )
                }
                Text(
                    text = state.calendarMonth.format(monthFormatter)
                        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() },
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = onNextMonth) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = stringResource(R.string.calendar_next_month)
                    )
                }
            }

            Row(Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { label ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            val firstDay = state.calendarMonth.atDay(1)
            val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday = 1
            val dates: List<LocalDate?> = List(leadingEmpty) { null } +
                    (1..state.calendarMonth.lengthOfMonth()).map { day -> state.calendarMonth.atDay(day) }
            val trailingEmpty = (7 - dates.size % 7) % 7
            (dates + List(trailingEmpty) { null }).chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val duration = statsByDay[date.toEpochDay()]?.durationMillis ?: 0L
                            val intensity = if (duration > 0L) {
                                (duration.toFloat() / maxDuration).coerceIn(0f, 1f)
                            } else 0f
                            val selected = state.selectedDay == date
                            val background = if (intensity > 0f) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f + 0.5f * intensity)
                            } else {
                                Color.Transparent
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(background)
                                    .then(
                                        if (selected) {
                                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        } else Modifier
                                    )
                                    .clickable { onSelectDay(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            state.selectedDay?.let { selectedDate ->
                Spacer(Modifier.height(8.dp))
                Text(selectedDate.format(dateFormatter), style = MaterialTheme.typography.titleSmall)
                val details = state.selectedDayDetails
                if (details == null || details.totalMillis <= 0L) {
                    Text(stringResource(R.string.calendar_no_reading), style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        stringResource(
                            R.string.calendar_day_summary,
                            formatDuration(details.totalMillis),
                            details.sessionCount
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    details.books.forEach { book ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                            Text(formatDuration(book.durationMillis), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
