/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

@file:Suppress("RemoveExplicitTypeArguments")

package ua.acclorite.book_story.data.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import ua.acclorite.book_story.data.backup.BackupValue
import ua.acclorite.book_story.data.backup.mergeBackupPreferences
import ua.acclorite.book_story.core.data.CoreData
import ua.acclorite.book_story.core.language.Language
import ua.acclorite.book_story.core.language.LanguageUtils
import ua.acclorite.book_story.core.log.logI
import ua.acclorite.book_story.data.local.data_store.DataStore
import ua.acclorite.book_story.data.settings.model.Setting
import ua.acclorite.book_story.domain.model.home.HomeBlock
import ua.acclorite.book_story.domain.model.home.normalizeHomeBlockOrder
import ua.acclorite.book_story.domain.model.library.LibraryGrouping
import ua.acclorite.book_story.domain.model.note.decodeNoteColorNames
import ua.acclorite.book_story.domain.model.note.encodeNoteColorNames
import ua.acclorite.book_story.domain.model.reader.ReaderProfile
import ua.acclorite.book_story.domain.model.reader.TouchZoneAction
import ua.acclorite.book_story.domain.model.speech.DEFAULT_TTS_SPEED
import ua.acclorite.book_story.domain.model.speech.normalizeTtsSpeed
import ua.acclorite.book_story.domain.model.statistics.DailyReadingGoalSettings
import ua.acclorite.book_story.domain.model.statistics.quantizeDailyGoalMinutes
import ua.acclorite.book_story.presentation.browse.model.BrowseLayout
import ua.acclorite.book_story.presentation.browse.model.BrowseSortOrder
import ua.acclorite.book_story.presentation.library.model.LibraryLayout
import ua.acclorite.book_story.presentation.library.model.LibrarySortOrder
import ua.acclorite.book_story.presentation.library.model.LibraryTitlePosition
import ua.acclorite.book_story.presentation.main.StartDestination
import ua.acclorite.book_story.presentation.reader.model.ReaderColorEffects
import ua.acclorite.book_story.presentation.reader.model.ReaderFontThickness
import ua.acclorite.book_story.presentation.reader.model.ReaderHorizontalGesture
import ua.acclorite.book_story.presentation.reader.model.ReaderProgressCount
import ua.acclorite.book_story.presentation.reader.model.ReaderScreenOrientation
import ua.acclorite.book_story.presentation.reader.model.ReaderTextAlignment
import ua.acclorite.book_story.ui.reader.data.ReaderData
import ua.acclorite.book_story.ui.reader.model.FontWithName
import ua.acclorite.book_story.ui.theme.model.DarkTheme
import ua.acclorite.book_story.ui.theme.model.HorizontalAlignment
import ua.acclorite.book_story.ui.theme.model.PureDark
import ua.acclorite.book_story.ui.theme.model.Theme
import ua.acclorite.book_story.ui.theme.model.ThemeContrast
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SettingsManager"

@Suppress("UNCHECKED_CAST")
@Singleton
class SettingsManager @Inject constructor(
    private val dataStore: DataStore
) : DailyReadingGoalSettings {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val settingsWriteMutex = Mutex()
    private val restoreValidators = mutableMapOf<String, (Any) -> Unit>()
    private val restoreAppliers = mutableMapOf<String, (Any) -> Unit>()

    private val settingsCount = AtomicInteger(0)
    private val initializedSettingsCount = AtomicInteger(0)

    private val _initialized = MutableStateFlow(false)
    val initialized = _initialized.asStateFlow()


    /* ------ Settings --------------------------- */
    /* ------ General ---------------------------- */
    val language = setting<Language, String>(
        key = stringPreferencesKey("language"),
        default = LanguageUtils.findLanguage(
            languages = CoreData.languages,
            locale = Locale.getDefault(),
            defaultLanguage = CoreData.defaultLanguage
        ),
        serialize = { it.locale.toLanguageTag() },
        deserialize = { languageTag ->
            val locale = Locale.forLanguageTag(languageTag)
            LanguageUtils.findLanguage(
                languages = CoreData.languages,
                locale = locale,
                defaultLanguage = CoreData.defaultLanguage
            )
        }
    )
    val theme = setting<Theme, String>(
        key = stringPreferencesKey("theme"), default = Theme.entries().first(),
        serialize = { it.name }, deserialize = { Theme.valueOf(it) }
    )
    val darkTheme = setting<DarkTheme, String>(
        key = stringPreferencesKey("dark_theme"), default = DarkTheme.FOLLOW_SYSTEM,
        serialize = { it.name }, deserialize = { DarkTheme.valueOf(it) }
    )
    val pureDark = setting<PureDark, String>(
        key = stringPreferencesKey("pure_dark"), default = PureDark.OFF,
        serialize = { it.name }, deserialize = { PureDark.valueOf(it) }
    )
    val absoluteDark = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("absolute_dark"), default = false
    )
    val themeContrast = setting<ThemeContrast, String>(
        key = stringPreferencesKey("theme_contrast"), default = ThemeContrast.STANDARD,
        serialize = { it.name }, deserialize = { ThemeContrast.valueOf(it) }
    )
    val showStartScreen = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("guide"), default = true
    )
    val startDestination = setting<StartDestination, String>(
        key = stringPreferencesKey("start_destination"),
        default = StartDestination.LIBRARY,
        serialize = { it.name },
        deserialize = {
            runCatching { StartDestination.valueOf(it) }.getOrDefault(StartDestination.LIBRARY)
        }
    )
    val homeBlockOrder = setting<List<String>, String>(
        key = stringPreferencesKey("home_block_order"),
        default = HomeBlock.entries.map { it.id },
        serialize = { it.joinToString(",") },
        deserialize = { raw ->
            normalizeHomeBlockOrder(raw.split(',').map { it.trim() }.filter { it.isNotEmpty() })
                .map { it.id }
        }
    )
    val homeHiddenBlocks = setting<List<String>, Set<String>>(
        key = stringSetPreferencesKey("home_hidden_blocks"),
        default = emptyList(),
        serialize = { it.toSet() },
        deserialize = { values ->
            values.filter { value -> HomeBlock.entries.any { it.id == value } }
        }
    )
    val doublePressExit = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("double_press_exit"), default = false
    )
    val readingStatisticsEnabled = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("reading_statistics_enabled"), default = true
    )
    val dailyReadingGoalMinutes = setting<Int, Int>(
        key = intPreferencesKey("daily_reading_goal_minutes"), default = 0,
        serialize = { quantizeDailyGoalMinutes(it) },
        deserialize = { quantizeDailyGoalMinutes(it) }
    )
    val backupAutoEnabled = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("backup_auto_enabled"), default = false
    )
    val backupFolderUri = setting<String, String>(
        key = stringPreferencesKey("backup_folder_uri"), default = ""
    )
    val backupIntervalHours = setting<Int, Int>(
        key = intPreferencesKey("backup_interval_hours"), default = 24,
        serialize = { it.coerceIn(1, 720) }, deserialize = { it.coerceIn(1, 720) }
    )
    val backupKeepCount = setting<Int, Int>(
        key = intPreferencesKey("backup_keep_count"), default = 3,
        serialize = { it.coerceIn(1, 50) }, deserialize = { it.coerceIn(1, 50) }
    )
    val backupIncludeBooks = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("backup_include_books"), default = false
    )
    val showNavigationLabels = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("show_navigation_labels"), default = true
    )
    val updateLastCheckMillis = setting<Long, Long>(
        key = longPreferencesKey("update_last_check_millis"), default = 0L
    )

    /* ------ Reader ----------------------------- */
    val fontFamily = setting<FontWithName, String>(
        key = stringPreferencesKey("font"), default = ReaderData.fonts[0],
        serialize = { it.id }, deserialize = { id ->
            ReaderData.fonts.find { it.id == id } ?: ReaderData.fonts[0]
        }
    )
    val fontThickness = setting<ReaderFontThickness, String>(
        key = stringPreferencesKey("font_thickness"), default = ReaderFontThickness.NORMAL,
        serialize = { it.name }, deserialize = { ReaderFontThickness.valueOf(it) }
    )
    val italic = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("font_style"), default = false
    )
    val fontSize = setting<Int, Int>(
        key = intPreferencesKey("font_size"), default = 16
    )
    val lineHeight = setting<Int, Int>(
        key = intPreferencesKey("line_height"), default = 4
    )
    val paragraphHeight = setting<Int, Int>(
        key = intPreferencesKey("paragraph_height"), default = 8
    )
    val paragraphIndentation = setting<Int, Int>(
        key = intPreferencesKey("paragraph_indentation_int"), default = 0
    )
    val sidePadding = setting<Int, Int>(
        key = intPreferencesKey("side_padding"), default = 6
    )
    val verticalPadding = setting<Int, Int>(
        key = intPreferencesKey("vertical_padding"), default = 0
    )
    val doubleClickTranslation = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("double_click_translation"), default = false
    )
    val fastColorPresetChange = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("fast_color_preset_change"), default = true
    )
    val textAlignment = setting<ReaderTextAlignment, String>(
        key = stringPreferencesKey("text_alignment"), default = ReaderTextAlignment.JUSTIFY,
        serialize = { it.name }, deserialize = { ReaderTextAlignment.valueOf(it) }
    )
    val letterSpacing = setting<Int, Int>(
        key = intPreferencesKey("letter_spacing"), default = 0
    )
    val cutoutPadding = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("cutout_padding"), default = false
    )
    val fullscreen = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("fullscreen"), default = true
    )
    val keepScreenOn = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("keep_screen_on"), default = true
    )
    val hideBarsOnFastScroll = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("hide_bars_on_fast_scroll"), default = false
    )
    val perceptionExpander = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("perception_expander"), default = false
    )
    val perceptionExpanderPadding = setting<Int, Int>(
        key = intPreferencesKey("perception_expander_padding"), default = 5
    )
    val perceptionExpanderThickness = setting<Int, Int>(
        key = intPreferencesKey("perception_expander_thickness"), default = 4
    )
    val horizontalLimiter = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("horizontal_limiter"), default = false
    )
    val horizontalLimiterHeight = setting<Int, Int>(
        key = intPreferencesKey("horizontal_limiter_height"), default = 6
    )
    val horizontalLimiterVerticalOffset = setting<Float, Double>(
        key = doublePreferencesKey("horizontal_limiter_vertical_offset"), default = 0.5f,
        serialize = { it.toDouble() }, deserialize = { it.toFloat() }
    )
    val horizontalLimiterRuler = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("horizontal_limiter_ruler"), default = true
    )
    val horizontalLimiterRulerThickness = setting<Int, Int>(
        key = intPreferencesKey("horizontal_limiter_ruler_thickness"), default = 4
    )
    val horizontalLimiterDimming = setting<Float, Double>(
        key = doublePreferencesKey("horizontal_limiter_dimming"), default = 0.0f,
        serialize = { it.toDouble() }, deserialize = { it.toFloat() }
    )
    val screenOrientation = setting<ReaderScreenOrientation, String>(
        key = stringPreferencesKey("screen_orientation"), default = ReaderScreenOrientation.DEFAULT,
        serialize = { it.name }, deserialize = { ReaderScreenOrientation.valueOf(it) }
    )
    val customScreenBrightness = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("custom_screen_brightness"), default = false
    )
    val screenBrightness = setting<Float, Double>(
        key = doublePreferencesKey("screen_brightness"), default = 0.5f,
        serialize = { it.toDouble() }, deserialize = { it.toFloat() }
    )
    val horizontalGesture = setting<ReaderHorizontalGesture, String>(
        key = stringPreferencesKey("horizontal_gesture"), default = ReaderHorizontalGesture.OFF,
        serialize = { it.name }, deserialize = { ReaderHorizontalGesture.valueOf(it) }
    )
    val horizontalGestureScroll = setting<Float, Double>(
        key = doublePreferencesKey("horizontal_gesture_scroll"), default = 0.7f,
        serialize = { it.toDouble() }, deserialize = { it.toFloat() }
    )
    val horizontalGestureSensitivity = setting<Float, Double>(
        key = doublePreferencesKey("horizontal_gesture_sensitivity"), default = 0.6f,
        serialize = { it.toDouble() }, deserialize = { it.toFloat() }
    )
    val horizontalGestureAlphaAnim = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("horizontal_gesture_alpha_anim_bool"), default = true
    )
    val horizontalGesturePullAnim = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("horizontal_gesture_pull_anim"), default = true
    )
    val horizontalGestureDisableScrolling = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("horizontal_gesture_disable_scrolling"), default = false
    )
    val readerProfile = setting<ReaderProfile, String>(
        key = stringPreferencesKey("reader_profile"),
        default = ReaderProfile.STANDARD,
        serialize = { it.name },
        deserialize = {
            runCatching { ReaderProfile.valueOf(it) }.getOrDefault(ReaderProfile.STANDARD)
        }
    )
    val readerTouchZonesEnabled = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("reader_touch_zones_enabled"), default = false
    )
    val touchZoneLeft = setting<TouchZoneAction, String>(
        key = stringPreferencesKey("touch_zone_left"),
        default = TouchZoneAction.PREVIOUS,
        serialize = { it.name },
        deserialize = {
            runCatching { TouchZoneAction.valueOf(it) }.getOrDefault(TouchZoneAction.PREVIOUS)
        }
    )
    val touchZoneCenter = setting<TouchZoneAction, String>(
        key = stringPreferencesKey("touch_zone_center"),
        default = TouchZoneAction.MENU,
        serialize = { it.name },
        deserialize = {
            runCatching { TouchZoneAction.valueOf(it) }.getOrDefault(TouchZoneAction.MENU)
        }
    )
    val touchZoneRight = setting<TouchZoneAction, String>(
        key = stringPreferencesKey("touch_zone_right"),
        default = TouchZoneAction.NEXT,
        serialize = { it.name },
        deserialize = {
            runCatching { TouchZoneAction.valueOf(it) }.getOrDefault(TouchZoneAction.NEXT)
        }
    )
    val bottomBarPadding = setting<Int, Int>(
        key = intPreferencesKey("bottom_bar_padding"), default = 0
    )
    val highlightedReading = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("highlighted_reading"), default = false
    )
    val highlightedReadingThickness = setting<Int, Int>(
        key = intPreferencesKey("highlighted_reading_thickness"), default = 2
    )
    val chapterTitleAlignment = setting<ReaderTextAlignment, String>(
        key = stringPreferencesKey("chapter_title_alignment"),
        default = ReaderTextAlignment.JUSTIFY,
        serialize = { it.name }, deserialize = { ReaderTextAlignment.valueOf(it) }
    )
    val images = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("images"), default = true
    )
    val imagesCaptions = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("images_captions"), default = true
    )
    val imagesCornersRoundness = setting<Int, Int>(
        key = intPreferencesKey("images_corners_roundness"), default = 8
    )
    val imagesAlignment = setting<HorizontalAlignment, String>(
        key = stringPreferencesKey("images_alignment"), default = HorizontalAlignment.START,
        serialize = { it.name }, deserialize = { HorizontalAlignment.valueOf(it) }
    )
    val imagesWidth = setting<Float, Double>(
        key = doublePreferencesKey("images_width"), default = 0.8f,
        serialize = { it.toDouble() }, deserialize = { it.toFloat() }
    )
    val imagesColorEffects = setting<ReaderColorEffects, String>(
        key = stringPreferencesKey("images_color_effects"), default = ReaderColorEffects.OFF,
        serialize = { it.name }, deserialize = { ReaderColorEffects.valueOf(it) }
    )
    val progressBar = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("progress_bar"), default = false
    )
    val showReadingTime = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("show_reading_time"), default = true
    )
    val readingWordsPerMinute = setting<Int, Int>(
        key = intPreferencesKey("reading_words_per_minute"), default = 200
    )
    val autoReadingPace = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("auto_reading_pace"), default = true
    )
    val learnedReadingPace = setting<Int, Int>(
        key = intPreferencesKey("learned_reading_pace"), default = 0
    )
    val progressBarPadding = setting<Int, Int>(
        key = intPreferencesKey("progress_bar_padding"), default = 4
    )
    val progressBarAlignment = setting<HorizontalAlignment, String>(
        key = stringPreferencesKey("progress_bar_alignment"), default = HorizontalAlignment.CENTER,
        serialize = { it.name }, deserialize = { HorizontalAlignment.valueOf(it) }
    )
    val progressBarFontSize = setting<Int, Int>(
        key = intPreferencesKey("progress_bar_font_size"), default = 8
    )
    val progressCount = setting<ReaderProgressCount, String>(
        key = stringPreferencesKey("progress_count"), default = ReaderProgressCount.PERCENTAGE,
        serialize = { it.name }, deserialize = { ReaderProgressCount.valueOf(it) }
    )
    val ttsSpeed = setting<Float, Double>(
        key = doublePreferencesKey("tts_speed"), default = DEFAULT_TTS_SPEED,
        serialize = { normalizeTtsSpeed(it).toDouble() },
        deserialize = { normalizeTtsSpeed(it.toFloat()) }
    )
    val ttsVoice = setting<String, String>(
        key = stringPreferencesKey("tts_voice"), default = ""
    )

    /* ------ Library ---------------------------- */
    val libraryLayout = setting<LibraryLayout, String>(
        key = stringPreferencesKey("library_layout"), default = LibraryLayout.GRID,
        serialize = { it.name }, deserialize = { LibraryLayout.valueOf(it) }
    )
    val libraryAutoGridSize = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_auto_grid_size"), default = true
    )
    val libraryGridSize = setting<Int, Int>(
        key = intPreferencesKey("library_grid_size"), default = 0
    )
    val libraryTitlePosition = setting<LibraryTitlePosition, String>(
        key = stringPreferencesKey("library_title_position"), default = LibraryTitlePosition.BELOW,
        serialize = { it.name }, deserialize = { LibraryTitlePosition.valueOf(it) }
    )
    val libraryShowReadButton = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_show_read_button"), default = true
    )
    val libraryShowProgress = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_show_progress"), default = true
    )
    val libraryShowBookCount = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_show_book_count"), default = true
    )
    val libraryShowCategoryTabs = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_show_category_tabs"), default = true
    )
    val noteColorNames = setting<Map<Int, String>, String>(
        key = stringPreferencesKey("note_color_names"),
        default = emptyMap(),
        serialize = { encodeNoteColorNames(it) },
        deserialize = { decodeNoteColorNames(it) }
    )
    val libraryShowDefaultTab = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_show_default_tab"), default = false
    )
    val librarySortOrder = setting<LibrarySortOrder, String>(
        key = stringPreferencesKey("library_sort_order"), default = LibrarySortOrder.LAST_READ,
        serialize = { it.name }, deserialize = { LibrarySortOrder.valueOf(it) }
    )
    val librarySortOrderDescending = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_sort_order_descending"), default = true
    )
    val libraryPerCategorySort = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("library_per_category_sort"), default = false
    )
    val libraryGrouping = setting<LibraryGrouping, String>(
        key = stringPreferencesKey("library_grouping"),
        default = LibraryGrouping.NONE,
        serialize = { it.name },
        deserialize = {
            runCatching { LibraryGrouping.valueOf(it) }.getOrDefault(LibraryGrouping.NONE)
        }
    )

    /* ------ Browse ----------------------------- */
    val browseLayout = setting<BrowseLayout, String>(
        key = stringPreferencesKey("browse_layout"), default = BrowseLayout.LIST,
        serialize = { it.name }, deserialize = { BrowseLayout.valueOf(it) }
    )
    val browseAutoGridSize = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("browse_auto_grid_size"), default = true
    )
    val browseGridSize = setting<Int, Int>(
        key = intPreferencesKey("browse_grid_size"), default = 0
    )
    val browseSortOrder = setting<BrowseSortOrder, String>(
        key = stringPreferencesKey("browse_sort_order"), default = BrowseSortOrder.LAST_MODIFIED,
        serialize = { it.name }, deserialize = { BrowseSortOrder.valueOf(it) }
    )
    val browseSortOrderDescending = setting<Boolean, Boolean>(
        key = booleanPreferencesKey("browse_sort_order_descending"), default = true
    )
    val browseIncludedFilterItems = setting<List<String>, Set<String>>(
        key = stringSetPreferencesKey("browse_included_filter_items"), default = emptyList(),
        serialize = { it.toSet() }, deserialize = { it.toList() }
    )
    val browsePinnedPaths = setting<List<String>, Set<String>>(
        key = stringSetPreferencesKey("browse_pinned_paths"), default = emptyList(),
        serialize = { it.toSet() }, deserialize = { it.toList() }
    )
    /* - - - - - - - - - - - - - - - - - - - - - - */

    suspend fun validateRestorePreferences(backup: Map<String, BackupValue>) {
        initialized.first { it }
        settingsWriteMutex.withLock {
            val merged = mergeBackupPreferences(dataStore.snapshot(), backup)
            backup.keys.forEach { key ->
                val validate = restoreValidators[key] ?: error("Unknown setting $key")
                validate(merged.getValue(key))
            }
        }
    }

    suspend fun restorePreferences(backup: Map<String, BackupValue>) {
        initialized.first { it }
        settingsWriteMutex.withLock {
            val merged = mergeBackupPreferences(dataStore.snapshot(), backup)
            backup.keys.forEach { key ->
                val validate = restoreValidators[key] ?: error("Unknown setting $key")
                validate(merged.getValue(key))
            }
            dataStore.replaceAll(merged)
            backup.keys.forEach { key -> restoreAppliers.getValue(key)(merged.getValue(key)) }
        }
    }

    fun resetReaderGestures() {
        horizontalGesture.update(ReaderHorizontalGesture.OFF)
        horizontalGestureScroll.update(0.7f)
        horizontalGestureSensitivity.update(0.6f)
        horizontalGestureAlphaAnim.update(true)
        horizontalGesturePullAnim.update(true)
        horizontalGestureDisableScrolling.update(false)
        doubleClickTranslation.update(false)
        fastColorPresetChange.update(true)
        readerTouchZonesEnabled.update(false)
        touchZoneLeft.update(TouchZoneAction.PREVIOUS)
        touchZoneCenter.update(TouchZoneAction.MENU)
        touchZoneRight.update(TouchZoneAction.NEXT)
    }

    override fun updateGoalMinutes(minutes: Int) {
        dailyReadingGoalMinutes.update(quantizeDailyGoalMinutes(minutes))
    }

    /**
     * Goal changes must never call this: enabling a goal does not consent to
     * statistics collection. Kept on the interface for that invariant's test.
     */
    override fun setStatisticsEnabled(enabled: Boolean) {
        readingStatisticsEnabled.update(enabled)
    }

    private fun <T, P> setting(
        key: Preferences.Key<P>,
        default: T,
        serialize: (T) -> P = { it as P },
        deserialize: (P) -> T = { it as T }
    ): Setting<T, P> {
        settingsCount.incrementAndGet()

        return Setting<T, P>(
            key = key,
            default = default,
            setSetting = {
                scope.launch {
                    logI(TAG, "Updating setting: [${key.name}].")
                    settingsWriteMutex.withLock { dataStore.putData(key, it) }
                }
            },
            serialize = serialize,
            deserialize = deserialize
        ).also { setting ->
            restoreValidators[key.name] = { value -> setting.validateRestored(value as P) }
            restoreAppliers[key.name] = { value -> setting.applyRestored(value as P) }
            scope.launch {
                setting.init(dataStore.getNullableData<P>(key))
                logI(TAG, "Successfully initialized setting: [${key.name}].")
                initializeSetting()
            }
        }
    }

    private fun initializeSetting() {
        if (initializedSettingsCount.incrementAndGet() == settingsCount.get()) {
            logI(TAG, "Successfully initialized all $settingsCount settings.")
            _initialized.update { true }
        }
    }
}
