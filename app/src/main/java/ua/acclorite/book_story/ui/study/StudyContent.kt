/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.study

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.StudyCardKind
import ua.acclorite.book_story.presentation.study.StudyExportPayload

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyContent(
    cards: List<StudyCard>,
    books: List<Book>,
    onSaveCard: suspend (StudyCard) -> Result<*>,
    onDeleteCard: suspend (Int) -> Result<Unit>,
    onReviewCard: suspend (StudyCard, Boolean) -> Result<Unit>,
    onBuildAnkiExport: suspend (List<StudyCard>) -> StudyExportPayload?,
    onShareAnkiExport: suspend (StudyExportPayload) -> Result<Uri>,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val actionError = stringResource(R.string.notes_action_error)
    val nothingToExport = stringResource(R.string.notes_export_empty)

    var selectedKindName by rememberSaveable { mutableStateOf(StudyCardKind.FLASHCARD.name) }
    val selectedKind = runCatching { StudyCardKind.valueOf(selectedKindName) }
        .getOrDefault(StudyCardKind.FLASHCARD)
    var showEditor by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<StudyCard?>(null) }
    var reviewQueue by remember { mutableStateOf<List<StudyCard>?>(null) }

    val booksById = remember(books) { books.associateBy { it.id } }
    val bookTitles = remember(books) { books.associate { it.id to it.title } }
    val filtered = remember(cards, selectedKind) { cards.filter { it.kind == selectedKind } }

    fun showFailure() {
        scope.launch { snackbarHostState.showSnackbar(actionError) }
    }

    fun shareFile(uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    if (showEditor) {
        StudyCardEditorDialog(
            card = editingCard,
            books = books,
            initialKind = selectedKind,
            onSave = { card ->
                scope.launch {
                    onSaveCard(card).onFailure { showFailure() }
                    showEditor = false
                    editingCard = null
                }
            },
            onDelete = editingCard?.let { existing ->
                {
                    scope.launch {
                        onDeleteCard(existing.id).onFailure { showFailure() }
                        showEditor = false
                        editingCard = null
                    }
                }
            },
            onDismiss = {
                showEditor = false
                editingCard = null
            }
        )
    }

    reviewQueue?.let { queue ->
        StudyReviewDialog(
            cards = queue,
            bookTitles = bookTitles,
            onReview = { card, known ->
                scope.launch { onReviewCard(card, known).onFailure { showFailure() } }
            },
            onDismiss = { reviewQueue = null }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.go_back_content_desc)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.study_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(
                        enabled = filtered.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                val payload = onBuildAnkiExport(filtered)
                                if (payload == null) {
                                    snackbarHostState.showSnackbar(nothingToExport)
                                    return@launch
                                }
                                onShareAnkiExport(payload)
                                    .onSuccess { uri -> shareFile(uri, "text/plain") }
                                    .onFailure { showFailure() }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.study_export_anki)
                        )
                    }
                    IconButton(
                        onClick = {
                            editingCard = null
                            showEditor = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.study_add_card)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudyCardKind.entries.forEach { kind ->
                    FilterChip(
                        selected = selectedKind == kind,
                        onClick = { selectedKindName = kind.name },
                        label = {
                            Text(
                                stringResource(
                                    if (kind == StudyCardKind.FLASHCARD) {
                                        R.string.study_kind_flashcard
                                    } else {
                                        R.string.study_kind_dictionary
                                    }
                                )
                            )
                        }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (selectedKind == StudyCardKind.FLASHCARD) {
                                R.string.study_empty_flashcards
                            } else {
                                R.string.study_empty_dictionary
                            }
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { card ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingCard = card
                                    showEditor = true
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = card.bookId?.let { booksById[it]?.title }.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (card.kind == StudyCardKind.FLASHCARD) {
                                        IconButton(
                                            onClick = {
                                                val queue = filtered.filter {
                                                    it.kind == StudyCardKind.FLASHCARD
                                                }
                                                val startIndex = queue.indexOfFirst { it.id == card.id }
                                                    .coerceAtLeast(0)
                                                reviewQueue = queue.drop(startIndex) + queue.take(startIndex)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = stringResource(R.string.study_review),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            editingCard = card
                                            showEditor = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.edit),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = card.front,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (card.back.isNotBlank()) {
                                    Text(
                                        text = card.back,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (card.context.isNotBlank()) {
                                    Text(
                                        text = card.context,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (card.tags.isNotEmpty()) {
                                    Text(
                                        text = card.tags.joinToString(" ") { "#$it" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
