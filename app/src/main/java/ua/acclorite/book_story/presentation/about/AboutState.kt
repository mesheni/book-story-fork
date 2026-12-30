/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.about

import ua.acclorite.book_story.data.update.UpdateStatus

data class AboutState(
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
    val showUpdateDialog: Boolean = false,
    val downloadProgress: Float? = null,
    val downloadedApkPath: String? = null,
    val errorMessageRes: Int? = null
)
