/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.update

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateApkInspector @Inject constructor(
    private val application: Application
) {
    private val packageManager: PackageManager
        get() = application.packageManager

    fun installedIdentity(): UpdateApkIdentity? {
        val info = runCatching {
            packageManager.getPackageInfo(application.packageName, packageInfoFlags)
        }.getOrNull()
        return info?.toIdentity()
    }

    fun archiveIdentity(file: File): UpdateApkIdentity? {
        val info = runCatching {
            packageManager.getPackageArchiveInfo(file.absolutePath, packageInfoFlags)
        }.getOrNull()
        return info?.toIdentity()
    }

    fun canRequestPackageInstalls(): Boolean =
        packageManager.canRequestPackageInstalls()

    fun contentUri(file: File): String? = runCatching {
        FileProvider.getUriForFile(
            application,
            "${application.packageName}.fileprovider",
            file
        ).toString()
    }.getOrNull()

    private fun PackageInfo.toIdentity(): UpdateApkIdentity {
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            longVersionCode
        } else {
            @Suppress("DEPRECATION")
            versionCode.toLong()
        }
        val signerBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.apkContentsSigners?.map { it.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            signatures?.map { it.toByteArray() }.orEmpty()
        }
        return UpdateApkIdentity(
            packageName = packageName,
            versionCode = versionCode,
            signerSha256 = signerBytes.map(::sha256Hex).toSet()
        )
    }

    private val packageInfoFlags: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
