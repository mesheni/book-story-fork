/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.reader

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.speech.SleepTimerState
import ua.acclorite.book_story.domain.model.speech.SpeechError
import ua.acclorite.book_story.domain.model.speech.SpeechPlaybackState
import ua.acclorite.book_story.domain.model.speech.TTS_SLEEP_TIMER_OPTIONS_MINUTES
import ua.acclorite.book_story.domain.model.speech.TTS_SPEED_OPTIONS
import ua.acclorite.book_story.domain.model.speech.formatSleepTimerRemaining
import ua.acclorite.book_story.domain.model.speech.formatTtsSpeed
import ua.acclorite.book_story.domain.service.SpeechVoice
import ua.acclorite.book_story.ui.common.helpers.LocalSettings
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TtsBottomSheet(
    book: Book,
    speechState: SpeechPlaybackState,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNextChapter: () -> Unit,
    onPreviousChapter: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetVoice: (String) -> Unit,
    onSetSleepTimer: (SleepTimerState) -> Unit,
    onRefreshEngine: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showVoiceDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshEngine()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun startOrToggle(isPlaying: Boolean) {
        if (
            !isPlaying &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onPlayPause()
    }

    val isActiveThisBook = speechState.bookId == book.id && speechState.error == null
    val isPlayingThisBook = isActiveThisBook && speechState.isPlaying
    val isActiveOtherBook = speechState.bookId != null &&
            speechState.bookId != book.id &&
            speechState.error == null
    val selectedSpeed = settings.ttsSpeed.value
    val selectedVoice = settings.ttsVoice.value
    val voices = speechState.voices
    val selectedVoiceLabel = if (selectedVoice.isBlank()) {
        stringResource(R.string.tts_voice_system)
    } else {
        voices.firstOrNull { it.name == selectedVoice }?.displayName ?: selectedVoice
    }
    val selectedVoiceRequiresNetwork =
        voices.firstOrNull { it.name == selectedVoice }?.requiresNetwork == true
    val noOfflineVoices = voices.isNotEmpty() && voices.none { !it.requiresNetwork }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.tts_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.tts_close)
                    )
                }
            }

            if (isActiveOtherBook) {
                Text(
                    text = stringResource(R.string.tts_now_playing, speechState.bookTitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            speechState.error?.let { error ->
                val showSettings = error == SpeechError.NO_ENGINE || error == SpeechError.NO_VOICES
                val message = when (error) {
                    SpeechError.NO_ENGINE -> R.string.tts_error_no_engine
                    SpeechError.NO_VOICES -> R.string.tts_error_no_voices
                    SpeechError.NO_TEXT -> R.string.tts_error_no_text
                    SpeechError.NO_PDF_TEXT -> R.string.tts_error_no_pdf_text
                    SpeechError.SPEAK_FAILED -> R.string.tts_error_speak_failed
                    SpeechError.AUDIO_FOCUS_DENIED -> R.string.tts_error_audio_focus
                }
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (showSettings) {
                            TextButton(onClick = { openTtsSettings(context) }) {
                                Text(stringResource(R.string.tts_open_tts_settings))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPreviousChapter,
                    enabled = isActiveThisBook && speechState.hasChapters
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = stringResource(R.string.tts_previous_chapter)
                    )
                }
                Spacer(Modifier.width(12.dp))
                FilledIconButton(
                    onClick = { startOrToggle(isPlayingThisBook) },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = if (isPlayingThisBook) Icons.Default.Pause
                        else Icons.Default.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlayingThisBook) R.string.tts_pause else R.string.tts_play
                        ),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                IconButton(
                    onClick = onNextChapter,
                    enabled = isActiveThisBook && speechState.hasChapters
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.tts_next_chapter)
                    )
                }
                if (speechState.bookId != null && speechState.error == null) {
                    Spacer(Modifier.width(12.dp))
                    IconButton(onClick = onStop) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.tts_stop)
                        )
                    }
                }
            }

            if (isActiveThisBook && speechState.isPreparing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.tts_preparing),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Text(
                text = stringResource(R.string.tts_speed),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TTS_SPEED_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = abs(selectedSpeed - option) < 0.01f,
                        onClick = { onSetSpeed(option) },
                        label = { Text(formatTtsSpeed(option)) }
                    )
                }
            }

            Text(
                text = stringResource(R.string.tts_voice),
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedButton(
                onClick = { showVoiceDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.RecordVoiceOver,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = selectedVoiceLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (selectedVoiceRequiresNetwork || noOfflineVoices) {
                Text(
                    text = stringResource(R.string.tts_offline_voice_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { openTtsSettings(context) }) {
                    Text(stringResource(R.string.tts_open_tts_settings))
                }
            }

            Text(
                text = stringResource(R.string.tts_sleep_timer),
                style = MaterialTheme.typography.titleMedium
            )
            val sleepTimer = speechState.sleepTimer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = sleepTimer is SleepTimerState.Off,
                    onClick = { onSetSleepTimer(SleepTimerState.Off) },
                    label = { Text(stringResource(R.string.tts_sleep_timer_off)) }
                )
                TTS_SLEEP_TIMER_OPTIONS_MINUTES.forEach { minutes ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onSetSleepTimer(SleepTimerState.Timed(minutes * 60_000L))
                        },
                        label = {
                            Text(
                                stringResource(R.string.tts_sleep_timer_minutes, minutes)
                            )
                        }
                    )
                }
                if (speechState.hasChapters) {
                    FilterChip(
                        selected = sleepTimer is SleepTimerState.EndOfChapter,
                        onClick = { onSetSleepTimer(SleepTimerState.EndOfChapter) },
                        label = {
                            Text(stringResource(R.string.tts_sleep_timer_end_of_chapter))
                        }
                    )
                }
            }
            if (sleepTimer is SleepTimerState.Timed) {
                Text(
                    text = stringResource(
                        R.string.tts_sleep_timer_remaining,
                        formatSleepTimerRemaining(sleepTimer.remainingMillis)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceDialog = false },
            title = { Text(stringResource(R.string.tts_voice_dialog_title)) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    item {
                        VoiceRow(
                            selected = selectedVoice.isBlank(),
                            title = stringResource(R.string.tts_voice_system),
                            subtitle = null,
                            onClick = {
                                onSetVoice("")
                                showVoiceDialog = false
                            }
                        )
                    }
                    items(voices, key = { it.name }) { voice ->
                        VoiceRow(
                            selected = selectedVoice == voice.name,
                            title = voice.displayName,
                            subtitle = if (voice.requiresNetwork) {
                                stringResource(R.string.tts_voice_network)
                            } else null,
                            onClick = {
                                onSetVoice(voice.name)
                                showVoiceDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoiceDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun VoiceRow(
    selected: Boolean,
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun openTtsSettings(context: Context) {
    val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        val fallback = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
