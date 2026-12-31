/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.home.HomeBlock
import ua.acclorite.book_story.domain.model.home.continueReadingBook
import ua.acclorite.book_story.domain.model.home.pickDailyQuote
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.displayProgress
import ua.acclorite.book_story.domain.model.library.displayProgressText
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.statistics.calculateDailyGoalProgress
import ua.acclorite.book_story.presentation.home.HomeState
import ua.acclorite.book_story.presentation.library.recentBooks
import ua.acclorite.book_story.ui.common.components.common.AsyncCoverImage
import ua.acclorite.book_story.ui.common.components.common.StyledText
import ua.acclorite.book_story.ui.library.RecentBooksRow
import ua.acclorite.book_story.ui.navigator.NavigatorIconButton
import java.time.LocalDate

@Composable
fun HomeContent(
    state: HomeState,
    blocks: List<HomeBlock>,
    goalMinutes: Int,
    openBook: (Book) -> Unit,
    openNote: (Note) -> Unit
) {
    val todayEpoch = LocalDate.now().toEpochDay()
    val continueBook = remember(state.books) { continueReadingBook(state.books) }
    val quote = remember(state.notes, todayEpoch) { pickDailyQuote(state.notes, todayEpoch) }
    val recent = remember(state.books) { recentBooks(state.books) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyledText(
                text = stringResource(id = R.string.home_screen),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall
            )
            NavigatorIconButton()
        }

        if (state.isLoading && state.books.isEmpty() && state.notes.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (blocks.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StyledText(
                    text = stringResource(id = R.string.home_blocks_empty),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(blocks, key = { it.id }) { block ->
                when (block) {
                    HomeBlock.CONTINUE_READING -> {
                        ContinueReadingBlock(continueBook, openBook)
                    }
                    HomeBlock.RECENT_BOOKS -> {
                        RecentBooksBlock(recent, openBook)
                    }
                    HomeBlock.DAILY_GOAL -> {
                        DailyGoalBlock(
                            summaryMillis = state.summary?.todayMillis,
                            goalMinutes = goalMinutes
                        )
                    }
                    HomeBlock.QUOTE -> {
                        QuoteBlock(
                            quote = quote,
                            books = state.books,
                            openNote = openNote
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingBlock(book: Book?, openBook: (Book) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StyledText(
            text = stringResource(id = R.string.home_continue_reading),
            style = MaterialTheme.typography.titleMedium
        )
        if (book == null) {
            HintText(stringResource(id = R.string.home_nothing_to_continue))
            return@Column
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { openBook(book) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (book.coverImage != null) {
                    AsyncCoverImage(
                        uri = book.coverImage,
                        modifier = Modifier.size(width = 56.dp, height = 80.dp),
                        contentDescription = null
                    )
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    StyledText(
                        text = book.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    StyledText(
                        text = book.author.asString(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(8.dp))
                    val progress = book.displayProgress()
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    StyledText(
                        text = book.displayProgressText(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                Spacer(Modifier.width(12.dp))
                FilledIconButton(onClick = { openBook(book) }) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(id = R.string.continue_reading_content_desc)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentBooksBlock(books: List<Book>, openBook: (Book) -> Unit) {
    Column {
        StyledText(
            text = stringResource(id = R.string.home_recent_books),
            style = MaterialTheme.typography.titleMedium
        )
        if (books.isEmpty()) {
            HintText(stringResource(id = R.string.home_no_recent_books))
        } else {
            RecentBooksRow(books = books, open = openBook)
        }
    }
}

@Composable
private fun DailyGoalBlock(summaryMillis: Long?, goalMinutes: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StyledText(
            text = stringResource(id = R.string.home_daily_goal),
            style = MaterialTheme.typography.titleMedium
        )
        if (goalMinutes <= 0) {
            HintText(stringResource(id = R.string.home_goal_disabled))
            return@Column
        }
        val progress = calculateDailyGoalProgress(summaryMillis ?: 0L, goalMinutes)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp)) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                StyledText(
                    text = stringResource(
                        id = R.string.home_goal_progress,
                        progress.readMinutes.toInt(),
                        progress.goalMinutes
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun QuoteBlock(quote: Note?, books: List<Book>, openNote: (Note) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StyledText(
            text = stringResource(id = R.string.home_quote_title),
            style = MaterialTheme.typography.titleMedium
        )
        if (quote == null) {
            HintText(stringResource(id = R.string.home_quote_empty))
            return@Column
        }
        val bookTitle = books.firstOrNull { it.id == quote.bookId }?.title
            ?: stringResource(id = R.string.home_quote_unknown_book)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { openNote(quote) },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp)) {
                StyledText(
                    text = "«${quote.selectedText.trim()}»",
                    style = MaterialTheme.typography.bodyLarge
                )
                if (quote.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    StyledText(
                        text = quote.note,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))
                StyledText(
                    text = bookTitle,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }
}

@Composable
private fun HintText(text: String) {
    StyledText(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}
