/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.ui.about

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.acclorite.book_story.BuildConfig
import ua.acclorite.book_story.R
import ua.acclorite.book_story.core.data.LinkData
import ua.acclorite.book_story.data.update.UpdateStatus
import ua.acclorite.book_story.presentation.about.AboutEvent
import ua.acclorite.book_story.presentation.about.AboutState
import ua.acclorite.book_story.ui.common.components.common.LazyColumnWithScrollbar

@Composable
fun AboutLayout(
    state: AboutState,
    paddingValues: PaddingValues,
    listState: LazyListState,
    navigateToBrowserPage: (AboutEvent.OnNavigateToBrowserPage) -> Unit,
    navigateToLicenses: (AboutEvent.OnNavigateToLicenses) -> Unit,
    navigateToCredits: (AboutEvent.OnNavigateToCredits) -> Unit,
    checkUpdates: (AboutEvent.OnCheckUpdates) -> Unit,
    dismissUpdateDialog: (AboutEvent.OnDismissUpdateDialog) -> Unit,
    downloadUpdate: (AboutEvent.OnDownloadUpdate) -> Unit,
    installUpdate: (AboutEvent.OnInstallUpdate) -> Unit
) {
    val availableUpdate = state.updateStatus as? UpdateStatus.Available
    if (state.showUpdateDialog && availableUpdate != null) {
        AboutUpdateDialog(
            release = availableUpdate.release,
            state = state,
            onDownload = { downloadUpdate(AboutEvent.OnDownloadUpdate) },
            onInstall = { installUpdate(AboutEvent.OnInstallUpdate) },
            onOpenGitHub = {
                navigateToBrowserPage(
                    AboutEvent.OnNavigateToBrowserPage(
                        availableUpdate.release.htmlUrl.ifBlank { LinkData.RELEASES }
                    )
                )
            },
            onDismiss = { dismissUpdateDialog(AboutEvent.OnDismissUpdateDialog) }
        )
    }

    LazyColumnWithScrollbar(
        Modifier
            .fillMaxSize()
            .padding(top = paddingValues.calculateTopPadding()),
        state = listState
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(id = R.drawable.app_icon),
                    contentDescription = stringResource(id = R.string.app_icon_content_desc),
                    modifier = Modifier
                        .padding(14.dp)
                        .size(120.dp),
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(36.dp))
            HorizontalDivider(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        item {
            AboutItem(
                title = stringResource(id = R.string.app_version_option),
                description = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
            ) {
                navigateToBrowserPage(
                    AboutEvent.OnNavigateToBrowserPage(
                        page = LinkData.RELEASES
                    )
                )
            }
        }

        item {
            val updateDescription = when (val status = state.updateStatus) {
                UpdateStatus.Idle -> stringResource(R.string.update_check_idle)
                UpdateStatus.Checking -> stringResource(R.string.update_checking)
                UpdateStatus.UpToDate -> stringResource(R.string.update_up_to_date)
                is UpdateStatus.Available -> stringResource(R.string.update_available, status.release.tag)
                is UpdateStatus.Failed -> stringResource(R.string.update_check_failed)
            }
            AboutItem(
                title = stringResource(id = R.string.update_check_title),
                description = updateDescription,
                isOnClickEnabled = state.updateStatus !is UpdateStatus.Checking
            ) {
                // Always re-check GitHub; when a new release is found AboutModel
                // opens its dialog automatically.
                checkUpdates(AboutEvent.OnCheckUpdates)
            }
        }

        item {
            AboutItem(
                title = stringResource(id = R.string.report_bug_option),
                description = null
            ) {
                navigateToBrowserPage(
                    AboutEvent.OnNavigateToBrowserPage(
                        page = LinkData.ISSUES
                    )
                )
            }
        }


        item {
            AboutItem(
                title = stringResource(id = R.string.contributors_option),
                description = null
            ) {
                navigateToBrowserPage(
                    AboutEvent.OnNavigateToBrowserPage(
                        page = LinkData.CONTRIBUTORS
                    )
                )
            }
        }

        item {
            AboutItem(
                title = stringResource(id = R.string.licenses_option),
                description = null
            ) {
                navigateToLicenses(AboutEvent.OnNavigateToLicenses)
            }
        }

        item {
            AboutItem(
                title = stringResource(id = R.string.credits_option),
                description = null
            ) {
                navigateToCredits(AboutEvent.OnNavigateToCredits)
            }
        }

        item {
            AboutItem(
                title = stringResource(id = R.string.help_translate_option),
                description = null
            ) {
                navigateToBrowserPage(
                    AboutEvent.OnNavigateToBrowserPage(
                        page = LinkData.TRANSLATION
                    )
                )
            }
        }

        item {
            AboutItem(
                title = stringResource(id = R.string.support_development_option),
                description = null
            ) {
                navigateToBrowserPage(
                    AboutEvent.OnNavigateToBrowserPage(
                        page = LinkData.SUPPORT
                    )
                )
            }
        }

        item {
            AboutBadges(
                navigateToBrowserPage = navigateToBrowserPage
            )
        }
    }
}