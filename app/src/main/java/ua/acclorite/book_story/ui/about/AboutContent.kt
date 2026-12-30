/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.about

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import ua.acclorite.book_story.presentation.about.AboutEvent
import ua.acclorite.book_story.presentation.about.AboutState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutContent(
    state: AboutState,
    scrollBehavior: TopAppBarScrollBehavior,
    listState: LazyListState,
    navigateToBrowserPage: (AboutEvent.OnNavigateToBrowserPage) -> Unit,
    navigateToLicenses: (AboutEvent.OnNavigateToLicenses) -> Unit,
    navigateToCredits: (AboutEvent.OnNavigateToCredits) -> Unit,
    checkUpdates: (AboutEvent.OnCheckUpdates) -> Unit,
    dismissUpdateDialog: (AboutEvent.OnDismissUpdateDialog) -> Unit,
    downloadUpdate: (AboutEvent.OnDownloadUpdate) -> Unit,
    installUpdate: (AboutEvent.OnInstallUpdate) -> Unit,
    navigateBack: (AboutEvent.OnNavigateBack) -> Unit
) {
    AboutScaffold(
        state = state,
        scrollBehavior = scrollBehavior,
        listState = listState,
        navigateToBrowserPage = navigateToBrowserPage,
        navigateToLicenses = navigateToLicenses,
        navigateToCredits = navigateToCredits,
        checkUpdates = checkUpdates,
        dismissUpdateDialog = dismissUpdateDialog,
        downloadUpdate = downloadUpdate,
        installUpdate = installUpdate,
        navigateBack = navigateBack
    )
}