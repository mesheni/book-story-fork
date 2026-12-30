/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.security.MessageDigest

const val UPDATE_REPOSITORY = "mesheni/book-story-fork"
const val UPDATE_RELEASES_API =
    "https://api.github.com/repos/$UPDATE_REPOSITORY/releases/latest"
const val UPDATE_RELEASES_PAGE =
    "https://github.com/$UPDATE_REPOSITORY/releases"
const val UPDATE_CHECK_INTERVAL_MILLIS = 24L * 60 * 60 * 1000

private const val SHA256_PATTERN = "^[0-9a-fA-F]{64}$"
private val VERSION_REGEX = Regex("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+].*)?$")

data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"
}

fun parseAppVersion(raw: String?): AppVersion? {
    val match = VERSION_REGEX.matchEntire(raw?.trim().orEmpty()) ?: return null
    val major = match.groupValues[1].toIntOrNull() ?: return null
    val minor = match.groupValues[2].toIntOrNull() ?: return null
    val patch = match.groupValues[3].toIntOrNull() ?: return null
    return AppVersion(major, minor, patch)
}

data class UpdateAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String?
)

data class UpdateRelease(
    val tag: String,
    val version: AppVersion,
    val name: String,
    val notes: String,
    val htmlUrl: String,
    val asset: UpdateAsset
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val release: UpdateRelease) : UpdateStatus
    data class Failed(val reason: String? = null) : UpdateStatus
}

sealed interface UpdateDownloadOutcome {
    data class Ready(val file: File) : UpdateDownloadOutcome
    data class Invalid(val reason: UpdateApkInvalidReason) : UpdateDownloadOutcome
    data object HashMismatch : UpdateDownloadOutcome
    data object Failed : UpdateDownloadOutcome
}

fun parseSha256Digest(raw: String?): String? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val hex = if (value.startsWith("sha256:", ignoreCase = true)) {
        value.substring("sha256:".length)
    } else {
        return null
    }
    if (!Regex(SHA256_PATTERN).matches(hex)) return null
    return hex.lowercase()
}

fun isUpdateCheckDue(
    lastCheckMillis: Long,
    nowMillis: Long,
    intervalMillis: Long = UPDATE_CHECK_INTERVAL_MILLIS
): Boolean {
    if (lastCheckMillis <= 0L) return true
    if (nowMillis < lastCheckMillis) return true
    return nowMillis - lastCheckMillis >= intervalMillis
}

fun parseReleaseJson(json: String): UpdateRelease? {
    val root = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull()
        ?: return null
    if (root.booleanValue("draft") == true) return null
    if (root.booleanValue("prerelease") == true) return null

    val tag = root.stringValue("tag_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val version = parseAppVersion(tag) ?: return null
    val htmlUrl = root.stringValue("html_url")?.trim().orEmpty()
    val name = root.stringValue("name")?.trim()?.takeIf { it.isNotEmpty() } ?: tag
    val notes = root.stringValue("body").orEmpty()
    val assetsArray = root["assets"] as? JsonArray ?: return null
    val assets = assetsArray.mapNotNull { element ->
        val asset = element as? JsonObject ?: return@mapNotNull null
        val assetName = asset.stringValue("name")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@mapNotNull null
        val url = asset.stringValue("browser_download_url")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@mapNotNull null
        UpdateAsset(
            name = assetName,
            downloadUrl = url,
            size = (asset["size"] as? JsonPrimitive)?.longOrNull ?: 0L,
            sha256 = parseSha256Digest(asset.stringValue("digest"))
        )
    }
    val selectedAsset = selectApkAsset(assets, version) ?: return null
    return UpdateRelease(
        tag = tag,
        version = version,
        name = name,
        notes = notes,
        htmlUrl = htmlUrl.ifBlank { "$UPDATE_RELEASES_PAGE/tag/$tag" },
        asset = selectedAsset
    )
}

fun selectApkAsset(assets: List<UpdateAsset>, version: AppVersion): UpdateAsset? {
    val candidates = assets.filter {
        it.name.endsWith(".apk", ignoreCase = true) &&
                it.downloadUrl.startsWith("https://", ignoreCase = true)
    }
    if (candidates.isEmpty()) return null
    val versionText = version.toString()
    return candidates.firstOrNull { it.name.contains(versionText, ignoreCase = true) }
        ?: candidates.firstOrNull { it.name.contains("BookStory", ignoreCase = true) }
        ?: candidates.first()
}

private fun JsonObject.stringValue(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.booleanValue(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

fun computeSha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

fun verifyFileSha256(file: File, expectedHex: String?): Boolean {
    val expected = expectedHex?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    if (!Regex(SHA256_PATTERN).matches(expected)) return false
    val actual = runCatching { computeSha256Hex(file) }.getOrNull() ?: return false
    return actual.equals(expected, ignoreCase = true)
}

data class UpdateApkIdentity(
    val packageName: String,
    val versionCode: Long,
    val signerSha256: Set<String>
)

enum class UpdateApkInvalidReason {
    PACKAGE_MISMATCH,
    VERSION_NOT_NEWER,
    SIGNER_MISMATCH,
    UNREADABLE
}

sealed interface UpdateApkValidation {
    data object Valid : UpdateApkValidation
    data class Invalid(val reason: UpdateApkInvalidReason) : UpdateApkValidation
}

/**
 * Ensures the downloaded APK can be installed in place over the current app.
 * Anything else must never be offered for installation because Android would
 * require uninstalling the app (and losing user data).
 */
fun validateUpdateApk(
    downloaded: UpdateApkIdentity?,
    installed: UpdateApkIdentity?
): UpdateApkValidation {
    if (downloaded == null || installed == null) {
        return UpdateApkValidation.Invalid(UpdateApkInvalidReason.UNREADABLE)
    }
    if (downloaded.packageName != installed.packageName) {
        return UpdateApkValidation.Invalid(UpdateApkInvalidReason.PACKAGE_MISMATCH)
    }
    if (downloaded.versionCode <= installed.versionCode) {
        return UpdateApkValidation.Invalid(UpdateApkInvalidReason.VERSION_NOT_NEWER)
    }
    if (installed.signerSha256.isEmpty() ||
        downloaded.signerSha256.isEmpty() ||
        downloaded.signerSha256 != installed.signerSha256
    ) {
        return UpdateApkValidation.Invalid(UpdateApkInvalidReason.SIGNER_MISMATCH)
    }
    return UpdateApkValidation.Valid
}
