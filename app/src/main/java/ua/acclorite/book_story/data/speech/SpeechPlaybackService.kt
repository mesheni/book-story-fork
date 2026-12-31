/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import ua.acclorite.book_story.R
import ua.acclorite.book_story.domain.model.speech.SpeechPlaybackState
import ua.acclorite.book_story.presentation.main.MainActivity
import ua.acclorite.book_story.widget.ContinueReadingWidgetProvider
import javax.inject.Inject

/**
 * Foreground media host for text-to-speech: keeps playback alive with the
 * screen off and exposes notification and lock-screen/headset controls.
 */
@AndroidEntryPoint
class SpeechPlaybackService : Service() {

    @Inject
    lateinit var controller: SpeechPlaybackController

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var mediaSession: MediaSession
    private lateinit var notificationManager: NotificationManager
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var noisyReceiver: BroadcastReceiver? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var stateJob: Job? = null
    private var startedForeground = false
    private var resumeOnFocusGain = false
    private var lastPlaying = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        audioManager = getSystemService(AudioManager::class.java)
        createNotificationChannel()
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BookStory:TtsPlayback")
            .apply { setReferenceCounted(false) }
        val playbackController = controller
        mediaSession = MediaSession(this, "BookStoryTts").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    playbackController.resume()
                }

                override fun onPause() {
                    resumeOnFocusGain = false
                    playbackController.pause()
                }

                override fun onStop() {
                    resumeOnFocusGain = false
                    playbackController.stop()
                }

                override fun onSkipToNext() {
                    if (playbackController.state.value.hasChapters) playbackController.nextChapter()
                }

                override fun onSkipToPrevious() {
                    if (playbackController.state.value.hasChapters) playbackController.previousChapter()
                }
            })
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            isActive = true
        }
        registerNoisyReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startedForeground) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(controller.state.value),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else 0
            )
            startedForeground = true
        }
        when (intent?.action) {
            ACTION_TOGGLE -> controller.toggle()
            ACTION_PAUSE -> {
                resumeOnFocusGain = false
                controller.pause()
            }
            ACTION_RESUME -> controller.resume()
            ACTION_STOP -> {
                resumeOnFocusGain = false
                controller.stop()
            }
            ACTION_NEXT_CHAPTER -> controller.nextChapter()
            ACTION_PREVIOUS_CHAPTER -> controller.previousChapter()
            ACTION_START, null -> Unit
        }
        if (stateJob == null) {
            stateJob = serviceScope.launch {
                controller.state.collect { state -> onStateChanged(state) }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateJob?.cancel()
        stateJob = null
        noisyReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        noisyReceiver = null
        abandonAudioFocus()
        releaseWakeLock()
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
        if (startedForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            startedForeground = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun onStateChanged(state: SpeechPlaybackState) {
        updateMediaSession(state)
        if (state.isPlaying && !lastPlaying) {
            requestAudioFocus(state)
        } else if (!state.isPlaying && lastPlaying && !resumeOnFocusGain) {
            // Keep the focus request alive across a transient loss so the
            // system later delivers AUDIOFOCUS_GAIN and playback can resume.
            abandonAudioFocus()
        }
        lastPlaying = state.isPlaying
        if (state.isPlaying) acquireWakeLock() else releaseWakeLock()
        if (startedForeground) {
            if (state.bookId == null && !state.isPlaying) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                startedForeground = false
                stopSelf()
            } else {
                runCatching { notificationManager.notify(NOTIFICATION_ID, buildNotification(state)) }
            }
        }
    }

    private fun updateMediaSession(state: SpeechPlaybackState) {
        val playbackState = when {
            state.isPlaying -> PlaybackState.STATE_PLAYING
            state.bookId != null && state.error == null -> PlaybackState.STATE_PAUSED
            else -> PlaybackState.STATE_STOPPED
        }
        var actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP
        if (state.hasChapters) {
            actions = actions or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS
        }
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(playbackState, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
        if (state.bookId != null) {
            mediaSession.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, state.bookTitle)
                    .putString(
                        MediaMetadata.METADATA_KEY_ARTIST,
                        state.chapterTitle ?: state.bookAuthor
                    )
                    .build()
            )
        }
    }

    private fun buildNotification(state: SpeechPlaybackState): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                action = ContinueReadingWidgetProvider.ACTION_CONTINUE_READING
                putExtra(ContinueReadingWidgetProvider.EXTRA_BOOK_ID, state.bookId ?: -1)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tts_notification)
            .setContentTitle(state.bookTitle.ifBlank { getString(R.string.app_name) })
            .setContentText(state.chapterTitle ?: state.bookAuthor)
            .setContentIntent(contentIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)

        val actions = mutableListOf<Notification.Action>()
        val compactIndices = mutableListOf<Int>()
        fun addAction(iconRes: Int, title: String, action: String) {
            val pendingIntent = serviceAction(action)
            actions += Notification.Action.Builder(
                Icon.createWithResource(this, iconRes),
                title,
                pendingIntent
            ).build()
            compactIndices += actions.lastIndex
        }

        if (state.hasChapters) {
            addAction(
                android.R.drawable.ic_media_previous,
                getString(R.string.tts_previous_chapter),
                ACTION_PREVIOUS_CHAPTER
            )
        }
        addAction(
            if (state.isPlaying) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play,
            getString(if (state.isPlaying) R.string.tts_pause else R.string.tts_play),
            ACTION_TOGGLE
        )
        if (state.hasChapters) {
            addAction(
                android.R.drawable.ic_media_next,
                getString(R.string.tts_next_chapter),
                ACTION_NEXT_CHAPTER
            )
        }
        addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            getString(R.string.tts_stop),
            ACTION_STOP
        )
        builder.setActions(*actions.toTypedArray())
        builder.setStyle(
            Notification.MediaStyle()
                .setMediaSession(mediaSession.sessionToken)
                .setShowActionsInCompactView(*compactIndices.take(3).toIntArray())
        )
        builder.setColorized(false)
        return builder.build()
    }

    private fun serviceAction(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, SpeechPlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.tts_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.tts_notification_channel_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun registerNoisyReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != AudioManager.ACTION_AUDIO_BECOMING_NOISY) return
                if (controller.state.value.isPlaying) {
                    resumeOnFocusGain = false
                    controller.pause()
                }
            }
        }
        noisyReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun requestAudioFocus(state: SpeechPlaybackState) {
        val manager = audioManager ?: return
        if (audioFocusRequest == null) {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(true)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { change ->
                    serviceScope.launch { onAudioFocusChange(change) }
                }
                .build()
        }
        val result = runCatching {
            manager.requestAudioFocus(audioFocusRequest!!)
        }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            resumeOnFocusGain = false
            if (state.isPlaying) controller.pause()
        }
    }

    private fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                if (controller.state.value.isPlaying) controller.pause()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (controller.state.value.isPlaying) {
                    resumeOnFocusGain = true
                    controller.pause()
                }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    val state = controller.state.value
                    if (state.bookId != null && !state.isPlaying) controller.resume()
                }
            }
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        audioFocusRequest?.let { request -> runCatching { manager.abandonAudioFocusRequest(request) } }
    }

    private fun acquireWakeLock() {
        runCatching {
            val lock = wakeLock ?: return
            if (!lock.isHeld) lock.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
    }

    companion object {
        const val ACTION_START = "ua.acclorite.book_story.action.TTS_START"
        const val ACTION_TOGGLE = "ua.acclorite.book_story.action.TTS_TOGGLE"
        const val ACTION_PAUSE = "ua.acclorite.book_story.action.TTS_PAUSE"
        const val ACTION_RESUME = "ua.acclorite.book_story.action.TTS_RESUME"
        const val ACTION_STOP = "ua.acclorite.book_story.action.TTS_STOP"
        const val ACTION_NEXT_CHAPTER = "ua.acclorite.book_story.action.TTS_NEXT_CHAPTER"
        const val ACTION_PREVIOUS_CHAPTER = "ua.acclorite.book_story.action.TTS_PREVIOUS_CHAPTER"

        private const val CHANNEL_ID = "tts_playback"
        private const val NOTIFICATION_ID = 2001
        private const val WAKE_LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L
    }
}
