/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

@file:Suppress("UnusedVariable", "unused")

package ua.acclorite.book_story.presentation.main

import android.annotation.SuppressLint
import android.database.CursorWindow
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.animation.togetherWith
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ua.acclorite.book_story.R
import ua.acclorite.book_story.data.settings.SettingsManager
import ua.acclorite.book_story.domain.use_case.history.GetLastReadBookUseCase
import ua.acclorite.book_story.presentation.browse.BrowseModel
import ua.acclorite.book_story.presentation.browse.BrowseScreen
import ua.acclorite.book_story.presentation.history.HistoryModel
import ua.acclorite.book_story.presentation.history.HistoryScreen
import ua.acclorite.book_story.presentation.home.HomeScreen
import ua.acclorite.book_story.presentation.library.LibraryModel
import ua.acclorite.book_story.presentation.library.LibraryScreen
import ua.acclorite.book_story.presentation.navigator.AppNavigation
import ua.acclorite.book_story.presentation.navigator.NavigatorItem
import ua.acclorite.book_story.presentation.navigator.Screen
import ua.acclorite.book_story.presentation.navigator.StackEvent
import ua.acclorite.book_story.presentation.settings.SettingsModel
import ua.acclorite.book_story.presentation.start.StartScreen
import ua.acclorite.book_story.ui.common.components.navigation_bar.NavigationBar
import ua.acclorite.book_story.ui.common.components.navigation_rail.NavigationRail
import ua.acclorite.book_story.ui.common.helpers.ProvideSettings
import ua.acclorite.book_story.ui.main.MainActivityKeyboardManager
import ua.acclorite.book_story.ui.main.ExternalPdfEffects
import ua.acclorite.book_story.ui.navigator.Navigator
import ua.acclorite.book_story.ui.navigator.NavigatorTabs
import ua.acclorite.book_story.ui.settings.SettingsEffects
import ua.acclorite.book_story.ui.theme.BookStoryTheme
import ua.acclorite.book_story.ui.theme.Transitions
import ua.acclorite.book_story.widget.ContinueReadingWidgetProvider
import java.lang.reflect.Field
import javax.inject.Inject


@SuppressLint("DiscouragedPrivateApi")
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settings: SettingsManager
    @Inject
    lateinit var getLastReadBookUseCase: GetLastReadBookUseCase
    private val settingsModel: SettingsModel by viewModels()
    private val externalPdfModel: ExternalPdfModel by viewModels()
    private val resolvedStartScreen = MutableStateFlow<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition {
            !settings.initialized.value || !settingsModel.initialized.value || resolvedStartScreen.value == null
        }

        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            extractExternalUri(intent)?.let(externalPdfModel::openUri)
            extractWidgetBookId(intent)?.let(AppNavigation::openBook)
        }
        lifecycleScope.launch {
            settings.initialized.first { it }
            if (savedInstanceState != null) {
                // Navigator state is restored by its ViewModel; only a non-null
                // initial screen is needed to compose the restored stack.
                resolvedStartScreen.value = LibraryScreen
                return@launch
            }
            val showGuide = settings.showStartScreen.lastValue
            val destination = settings.startDestination.lastValue
            val lastBookId = if (!showGuide && destination == StartDestination.LAST_BOOK) {
                getLastReadBookUseCase()?.id
            } else null
            resolvedStartScreen.value = when (
                val target = resolveStartTarget(showGuide, destination, lastBookId)
            ) {
                StartTarget.Guide -> StartScreen
                StartTarget.Home -> HomeScreen
                is StartTarget.Book -> {
                    AppNavigation.openBook(target.bookId)
                    LibraryScreen
                }
                StartTarget.Library -> LibraryScreen
            }
        }

        // Bigger Cursor size for Room
        try {
            val field: Field = CursorWindow::class.java.getDeclaredField("sCursorWindowSize")
            field.isAccessible = true
            field.set(null, 100 * 1024 * 1024)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Edge to edge
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            // Initializing Screen Models
            val libraryModel = hiltViewModel<LibraryModel>()
            val historyModel = hiltViewModel<HistoryModel>()
            val browseModel = hiltViewModel<BrowseModel>()

            SettingsEffects(
                effects = settingsModel.effects
            )

            ProvideSettings(settings) {
                val tabs = persistentListOf(
                    NavigatorItem(
                        screen = HomeScreen,
                        title = R.string.home_screen,
                        tooltip = R.string.home_content_desc,
                        selectedIcon = R.drawable.home_screen_filled,
                        unselectedIcon = R.drawable.home_screen_outlined
                    ),
                    NavigatorItem(
                        screen = LibraryScreen,
                        title = R.string.library_screen,
                        tooltip = R.string.library_content_desc,
                        selectedIcon = R.drawable.library_screen_filled,
                        unselectedIcon = R.drawable.library_screen_outlined
                    ),
                    NavigatorItem(
                        screen = HistoryScreen,
                        title = R.string.history_screen,
                        tooltip = R.string.history_content_desc,
                        selectedIcon = R.drawable.history_screen_filled,
                        unselectedIcon = R.drawable.history_screen_outlined
                    ),
                    NavigatorItem(
                        screen = BrowseScreen,
                        title = R.string.browse_screen,
                        tooltip = R.string.browse_content_desc,
                        selectedIcon = R.drawable.browse_screen_filled,
                        unselectedIcon = R.drawable.browse_screen_outlined
                    )
                )

                MainActivityKeyboardManager()

                val initialScreen = resolvedStartScreen.collectAsStateWithLifecycle().value
                val settingsModelInitialized =
                    settingsModel.initialized.collectAsStateWithLifecycle().value
                if (
                    settings.initialized.collectAsStateWithLifecycle().value &&
                    settingsModelInitialized &&
                    initialScreen != null
                ) {
                    BookStoryTheme(
                        theme = settings.theme.value,
                        isDark = settings.darkTheme.value.isDark(),
                        isPureDark = settings.pureDark.value.isPureDark(this),
                        themeContrast = settings.themeContrast.value
                    ) {
                        Navigator(
                            initialScreen = initialScreen,
                            transitionSpec = { lastEvent ->
                                when (lastEvent) {
                                    StackEvent.DEFAULT -> {
                                        Transitions.SlidingTransitionIn
                                            .togetherWith(Transitions.SlidingTransitionOut)
                                    }

                                    StackEvent.POP -> {
                                        Transitions.BackSlidingTransitionIn
                                            .togetherWith(Transitions.BackSlidingTransitionOut)
                                    }
                                }
                            },
                            contentKey = {
                                when (it) {
                                    HomeScreen, LibraryScreen, HistoryScreen, BrowseScreen -> "tabs"
                                    else -> it
                                }
                            },
                            backHandlerEnabled = { it != StartScreen }
                        ) { screen ->
                            val pendingExternalBooks by externalPdfModel.pendingSelection.collectAsStateWithLifecycle()
                            ExternalPdfEffects(
                                effects = externalPdfModel.effects,
                                pendingSelection = pendingExternalBooks,
                                onSelectPending = externalPdfModel::selectPending,
                                onDismissPending = externalPdfModel::dismissPending
                            )

                            when (screen) {
                                HomeScreen, LibraryScreen, HistoryScreen, BrowseScreen -> {
                                    NavigatorTabs(
                                        currentTab = screen,
                                        transitionSpec = {
                                            Transitions.FadeTransitionIn
                                                .togetherWith(Transitions.FadeTransitionOut)
                                        },
                                        navigationBar = {
                                            NavigationBar(
                                                tabs = tabs,
                                                showLabels = settings.showNavigationLabels.value
                                            )
                                        },
                                        navigationRail = {
                                            NavigationRail(
                                                tabs = tabs,
                                                showLabels = settings.showNavigationLabels.value
                                            )
                                        }
                                    ) { tab ->
                                        tab.Content()
                                    }
                                }

                                else -> {
                                    screen.Content()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractWidgetBookId(intent)?.let(AppNavigation::openBook)
        extractExternalUri(intent)?.let(externalPdfModel::openUri)
    }

    override fun onResume() {
        super.onResume()
        updateContinueReadingWidget()
    }

    override fun onStop() {
        super.onStop()
        updateContinueReadingWidget()
    }

    private fun updateContinueReadingWidget() {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { ContinueReadingWidgetProvider.updateAll(applicationContext) }
        }
    }

    private fun extractWidgetBookId(intent: Intent?): Int? {
        if (intent?.action != ContinueReadingWidgetProvider.ACTION_CONTINUE_READING) return null
        return intent.getIntExtra(ContinueReadingWidgetProvider.EXTRA_BOOK_ID, -1)
            .takeIf { it >= 0 }
    }

    private fun extractExternalUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        if (uri.scheme != "content" && uri.scheme != "file") return null

        // A temporary grant is enough: ExternalPdfModel snapshots the content
        // immediately. Persistable grants are taken when the sender allows it.
        if (uri.scheme == "content" && intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    intent.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                )
            }
        }
        return uri
    }

}
