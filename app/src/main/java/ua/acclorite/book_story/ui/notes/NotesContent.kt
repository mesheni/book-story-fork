/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.notes

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.R
import ua.acclorite.book_story.data.export.copyPendingExportTo
import ua.acclorite.book_story.data.export.createPendingExportFile
import ua.acclorite.book_story.data.export.deletePendingExportFile
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.note.Note
import ua.acclorite.book_story.domain.model.note.normalizeNoteTag
import ua.acclorite.book_story.domain.model.note.noteColorKey
import ua.acclorite.book_story.domain.use_case.note.NotesExportTemplate
import ua.acclorite.book_story.domain.use_case.note.filterLibraryNotes
import ua.acclorite.book_story.presentation.notes.NotesExportPayload
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesContent(
    notes: List<Note>,
    books: List<Book>,
    colorNames: Map<Int, String>,
    onUpdateColorNames: (Map<Int, String>) -> Unit,
    onSaveNote: suspend (Note) -> Result<Unit>,
    onDeleteNote: suspend (Int) -> Result<Unit>,
    onToggleFavorite: suspend (Note, Boolean) -> Result<Unit>,
    onCreateFlashcard: suspend (Note) -> Result<Long>,
    onCreateDictionary: suspend (Note) -> Result<Long>,
    onBuildExport: suspend (List<Note>, NotesExportTemplate) -> NotesExportPayload?,
    onShareExport: suspend (NotesExportPayload) -> Result<Uri>,
    onShareQuoteImage: suspend (Note) -> Result<Uri>,
    onOpenNote: (Note) -> Unit,
    onOpenStudy: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val actionError = stringResource(R.string.notes_action_error)
    val nothingToExport = stringResource(R.string.notes_export_empty)
    val flashcardCreated = stringResource(R.string.notes_card_created)
    val dictionaryCreated = stringResource(R.string.notes_dictionary_created)

    fun showFailure() {
        scope.launch { snackbarHostState.showSnackbar(actionError) }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedBookId by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedColorArgb by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Int>()) }
    var showBookMenu by remember { mutableStateOf(false) }
    var showColorMenu by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }
    var showColorNames by rememberSaveable { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var exportTemplate by remember { mutableStateOf(NotesExportTemplate.STANDARD) }
    // Path to the prepared export temp file; saved so the pending export can be
    // recovered if Android recreates the Activity while the picker is open.
    var pendingExportPath by rememberSaveable { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val path = pendingExportPath
        pendingExportPath = null
        if (uri == null) {
            if (path != null) {
                scope.launch(Dispatchers.IO) { deletePendingExportFile(File(path)) }
            }
            return@rememberLauncherForActivityResult
        }
        if (path.isNullOrBlank()) {
            scope.launch { snackbarHostState.showSnackbar(actionError) }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        copyPendingExportTo(file, output)
                    } ?: error("Unable to open output stream")
                }.also { deletePendingExportFile(File(path)) }.isSuccess
            }
            if (!written) snackbarHostState.showSnackbar(actionError)
        }
    }

    val existingBookIds = remember(books) { books.map { it.id }.toSet() }
    val allowedBookIds = if (books.isEmpty()) null else existingBookIds
    val booksById = remember(books) { books.associateBy { it.id } }
    val selectedColor = selectedColorArgb?.let { Color(it) }
    val filtered = remember(
        notes, books, query, selectedBookId, selectedColor, selectedTag, favoritesOnly
    ) {
        filterLibraryNotes(
            notes = notes,
            query = query,
            bookId = selectedBookId,
            color = selectedColor,
            tag = selectedTag,
            favoritesOnly = favoritesOnly,
            allowedBookIds = allowedBookIds
        )
    }
    val categoriesWithNotes = remember(books, notes) {
        val ids = notes.map { it.bookId }.toSet()
        books.filter { it.id in ids }.sortedBy { it.title.lowercase() }
    }
    val allTags = remember(notes) {
        notes.flatMap { it.tags }
            .distinctBy { normalizeNoteTag(it) }
            .sortedBy { it.lowercase() }
    }
    val notesToExport = if (selectedIds.isNotEmpty()) {
        filtered.filter { it.id in selectedIds }
    } else {
        filtered
    }

    fun shareFile(uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    fun launchShareExport() {
        val notesForExport = notesToExport
        val template = exportTemplate
        showExport = false
        scope.launch {
            val payload = onBuildExport(notesForExport, template)
            if (payload == null) {
                snackbarHostState.showSnackbar(nothingToExport)
                return@launch
            }
            onShareExport(payload)
                .onSuccess { uri -> shareFile(uri, "text/markdown") }
                .onFailure { showFailure() }
        }
    }

    fun launchSaveExport() {
        val notesForExport = notesToExport
        val template = exportTemplate
        showExport = false
        scope.launch {
            val payload = onBuildExport(notesForExport, template)
            if (payload == null) {
                snackbarHostState.showSnackbar(nothingToExport)
                return@launch
            }
            pendingExportPath?.let { oldPath ->
                withContext(Dispatchers.IO) { deletePendingExportFile(File(oldPath)) }
                pendingExportPath = null
            }
            val tempFile = withContext(Dispatchers.IO) {
                runCatching {
                    createPendingExportFile(File(context.cacheDir, "notes"), payload.content)
                }.getOrNull()
            }
            if (tempFile == null) {
                snackbarHostState.showSnackbar(actionError)
                return@launch
            }
            pendingExportPath = tempFile.absolutePath
            saveLauncher.launch(payload.fileName)
        }
    }

    if (showColorNames) {
        NoteColorNamesDialog(
            colorNames = colorNames,
            onSave = onUpdateColorNames,
            onDismiss = { showColorNames = false }
        )
    }
    if (showExport) {
        NotesExportDialog(
            noteCount = notesToExport.size,
            template = exportTemplate,
            onTemplateChange = { exportTemplate = it },
            onShare = { launchShareExport() },
            onSaveToFile = { launchSaveExport() },
            onDismiss = { showExport = false }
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
                    Column {
                        Text(
                            text = stringResource(R.string.library_notes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.notes_count, filtered.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        }
                    ) {
                        Icon(
                            imageVector = if (selectionMode) {
                                Icons.Default.CheckCircle
                            } else {
                                Icons.Outlined.CheckCircle
                            },
                            contentDescription = stringResource(R.string.notes_select_notes)
                        )
                    }
                    IconButton(onClick = { showColorNames = true }) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = stringResource(R.string.notes_color_names_title)
                        )
                    }
                    IconButton(onClick = onOpenStudy) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = stringResource(R.string.study_title)
                        )
                    }
                    IconButton(
                        enabled = filtered.isNotEmpty(),
                        onClick = { showExport = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.notes_export)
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
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.notes_search_hint)) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = stringResource(R.string.notes_clear_search)
                            )
                        }
                    }
                } else null
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = { Text(stringResource(R.string.notes_favorites)) },
                    leadingIcon = { Icon(Icons.Default.Star, contentDescription = null) }
                )

                Box {
                    val selectedBookTitle = selectedBookId?.let { booksById[it]?.title }
                    FilterChip(
                        selected = selectedBookId != null,
                        onClick = { showBookMenu = true },
                        label = {
                            Text(
                                text = selectedBookTitle
                                    ?: stringResource(R.string.library_notes_all_books),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                    )
                    DropdownMenu(
                        expanded = showBookMenu,
                        onDismissRequest = { showBookMenu = false },
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_notes_all_books)) },
                            onClick = {
                                selectedBookId = null
                                showBookMenu = false
                            }
                        )
                        categoriesWithNotes.forEach { book ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = book.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    selectedBookId = book.id
                                    showBookMenu = false
                                }
                            )
                        }
                    }
                }

                Box {
                    val colorArgb = selectedColorArgb
                    val selectedColorLabel = colorArgb?.let {
                        noteColorLabel(Color(it), colorNames)
                    }
                    FilterChip(
                        selected = colorArgb != null,
                        onClick = { showColorMenu = true },
                        label = {
                            Text(
                                text = selectedColorLabel
                                    ?: stringResource(R.string.library_notes_all_colors),
                                maxLines = 1
                            )
                        },
                        leadingIcon = if (colorArgb != null) {
                            {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorArgb))
                                )
                            }
                        } else null,
                        trailingIcon = {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                    )
                    DropdownMenu(
                        expanded = showColorMenu,
                        onDismissRequest = { showColorMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_notes_all_colors)) },
                            onClick = {
                                selectedColorArgb = null
                                showColorMenu = false
                            }
                        )
                        Note.COLORS.forEach { color ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                        Text(noteColorLabel(color, colorNames))
                                    }
                                },
                                onClick = {
                                    selectedColorArgb = noteColorKey(color)
                                    showColorMenu = false
                                }
                            )
                        }
                    }
                }

                if (allTags.isNotEmpty() || selectedTag != null) {
                    Box {
                        FilterChip(
                            selected = selectedTag != null,
                            onClick = { showTagMenu = true },
                            label = {
                                Text(
                                    text = selectedTag?.let { "#$it" }
                                        ?: stringResource(R.string.notes_all_tags),
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Star, contentDescription = null)
                            },
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                        )
                        DropdownMenu(
                            expanded = showTagMenu,
                            onDismissRequest = { showTagMenu = false },
                            modifier = Modifier.heightIn(max = 320.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.notes_all_tags)) },
                                onClick = {
                                    selectedTag = null
                                    showTagMenu = false
                                }
                            )
                            allTags.forEach { tag ->
                                DropdownMenuItem(
                                    text = { Text("#$tag") },
                                    onClick = {
                                        selectedTag = tag
                                        showTagMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectionMode) {
                    val allSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }
                    TextButton(
                        onClick = {
                            selectedIds = if (allSelected) {
                                emptySet()
                            } else {
                                filtered.map { it.id }.toSet()
                            }
                        }
                    ) {
                        Text(
                            stringResource(
                                if (allSelected) R.string.notes_clear_selection
                                else R.string.notes_select_all
                            )
                        )
                    }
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
                        text = stringResource(R.string.library_notes_empty),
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
                    items(filtered, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            book = booksById[note.bookId],
                            colorNames = colorNames,
                            selectionMode = selectionMode,
                            selected = note.id in selectedIds,
                            onToggleSelection = {
                                selectedIds = if (note.id in selectedIds) {
                                    selectedIds - note.id
                                } else {
                                    selectedIds + note.id
                                }
                            },
                            onOpen = { onOpenNote(note) },
                            onSave = { updated ->
                                scope.launch {
                                    onSaveNote(updated).onFailure { showFailure() }
                                }
                            },
                            onDelete = {
                                scope.launch {
                                    onDeleteNote(note.id).onFailure { showFailure() }
                                    selectedIds = selectedIds - note.id
                                }
                            },
                            onToggleFavorite = {
                                scope.launch {
                                    onToggleFavorite(note, !note.favorite).onFailure { showFailure() }
                                }
                            },
                            onCreateFlashcard = { edited ->
                                scope.launch {
                                    onCreateFlashcard(edited)
                                        .onSuccess { snackbarHostState.showSnackbar(flashcardCreated) }
                                        .onFailure { showFailure() }
                                }
                            },
                            onCreateDictionary = { edited ->
                                scope.launch {
                                    onCreateDictionary(edited)
                                        .onSuccess { snackbarHostState.showSnackbar(dictionaryCreated) }
                                        .onFailure { showFailure() }
                                }
                            },
                            onShareQuoteImage = { edited ->
                                scope.launch {
                                    onShareQuoteImage(edited)
                                        .onSuccess { uri -> shareFile(uri, "image/png") }
                                        .onFailure { showFailure() }
                                }
                            },
                            onTagClick = { tag -> selectedTag = tag }
                        )
                    }
                }
            }
        }
    }
}
