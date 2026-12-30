/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.about

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.net.toUri
import kotlinx.coroutines.flow.SharedFlow
import ua.acclorite.book_story.R
import ua.acclorite.book_story.presentation.about.AboutEffect
import ua.acclorite.book_story.presentation.credits.CreditsScreen
import ua.acclorite.book_story.presentation.licenses.LicensesScreen
import ua.acclorite.book_story.ui.common.helpers.LocalActivity
import ua.acclorite.book_story.ui.common.helpers.launchActivity
import ua.acclorite.book_story.ui.common.helpers.showToast
import ua.acclorite.book_story.ui.navigator.LocalNavigator

@Composable
fun AboutEffects(effects: SharedFlow<AboutEffect>) {
    val navigator = LocalNavigator.current
    val activity = LocalActivity.current

    LaunchedEffect(effects, activity, navigator) {
        effects.collect { effect ->
            when (effect) {
                is AboutEffect.OnNavigateToBrowserPage -> {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        effect.page.toUri()
                    )

                    intent.launchActivity(activity) {
                        activity.getString(R.string.error_no_browser)
                            .showToast(context = activity, longToast = false)
                    }
                }

                is AboutEffect.OnNavigateToLicenses -> {
                    navigator.push(LicensesScreen)
                }

                is AboutEffect.OnNavigateToCredits -> {
                    navigator.push(CreditsScreen)
                }

                is AboutEffect.OnNavigateBack -> {
                    navigator.pop()
                }

                is AboutEffect.OnShowToast -> {
                    activity.getString(effect.messageRes)
                        .showToast(context = activity, longToast = false)
                }

                is AboutEffect.OnRequestInstallPermission -> {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${activity.packageName}".toUri()
                    )
                    intent.launchActivity(activity) {
                        activity.getString(R.string.update_error_settings)
                            .showToast(context = activity, longToast = false)
                    }
                }

                is AboutEffect.OnInstallApk -> {
                    val uri = effect.uri.toUri()
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        clipData = android.content.ClipData.newRawUri("", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    // The app's own VIEW filter accepts */*; resolve to the system
                    // installer explicitly so the APK never routes back into the app.
                    val candidates = runCatching {
                        activity.packageManager.queryIntentActivities(
                            intent,
                            PackageManager.MATCH_DEFAULT_ONLY
                        )
                    }.getOrDefault(emptyList())
                    val preferredPackages = setOf(
                        "com.google.android.packageinstaller",
                        "com.android.packageinstaller"
                    )
                    val resolved = candidates.firstOrNull {
                        it.activityInfo.packageName in preferredPackages
                    } ?: candidates.firstOrNull {
                        it.activityInfo.packageName != activity.packageName
                    }
                    if (resolved == null) {
                        activity.getString(R.string.update_error_no_installer)
                            .showToast(context = activity, longToast = false)
                    } else {
                        val installerPackage = resolved.activityInfo.packageName
                        intent.component = ComponentName(installerPackage, resolved.activityInfo.name)
                        runCatching {
                            activity.grantUriPermission(
                                installerPackage,
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        try {
                            activity.startActivity(intent)
                        } catch (_: Exception) {
                            activity.getString(R.string.update_error_no_installer)
                                .showToast(context = activity, longToast = false)
                        }
                    }
                }
            }
        }
    }
}