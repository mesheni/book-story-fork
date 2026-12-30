/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdateModelsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val validSha = "a".repeat(64)

    @Test
    fun parsesAndComparesVersions() {
        assertEquals(AppVersion(1, 9, 2), parseAppVersion("v1.9.2"))
        assertEquals(AppVersion(1, 9, 2), parseAppVersion(" 1.9.2 "))
        assertEquals(AppVersion(2, 0, 0), parseAppVersion("V2.0.0"))
        assertEquals(AppVersion(1, 9, 2), parseAppVersion("v1.9.2-beta.1"))
        assertNull(parseAppVersion(null))
        assertNull(parseAppVersion(""))
        assertNull(parseAppVersion("1.9"))
        assertNull(parseAppVersion("v1.9.2.3"))
        assertNull(parseAppVersion("v1.x.2"))

        assertTrue(AppVersion(1, 10, 0) > AppVersion(1, 9, 9))
        assertTrue(AppVersion(1, 9, 2) > AppVersion(1, 9, 1))
        assertEquals(0, AppVersion(1, 9, 1).compareTo(AppVersion(1, 9, 1)))
    }

    @Test
    fun throttlesAutomaticCheckToOncePerDay() {
        val day = 24L * 60 * 60 * 1000
        val now = 1_800_000_000_000L
        assertTrue(isUpdateCheckDue(0L, now))
        assertTrue(isUpdateCheckDue(now - day - 1, now))
        assertFalse(isUpdateCheckDue(now - day + 1, now))
        assertTrue(isUpdateCheckDue(now + 5, now))
    }

    @Test
    fun parsesSha256DigestStrictly() {
        assertEquals(validSha, parseSha256Digest("sha256:${validSha.uppercase()}"))
        assertNull(parseSha256Digest("sha256:1234"))
        assertNull(parseSha256Digest("md5:${validSha}"))
        assertNull(parseSha256Digest("sha256:${"z".repeat(64)}"))
        assertNull(parseSha256Digest(null))
    }

    @Test
    fun parsesStableReleaseJsonAndSelectsMatchingApk() {
        val json = """
            {
              "tag_name": "v1.9.2",
              "name": "BookStory 1.9.2",
              "body": "Notes and fixes",
              "html_url": "https://github.com/mesheni/book-story-fork/releases/tag/v1.9.2",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://example.com/checksums.txt",
                  "size": 10
                },
                {
                  "name": "BookStory-1.8.0-ru.apk",
                  "browser_download_url": "https://example.com/BookStory-1.8.0-ru.apk",
                  "size": 100
                },
                {
                  "name": "BookStory-1.9.2-ru.apk",
                  "browser_download_url": "https://example.com/BookStory-1.9.2-ru.apk",
                  "size": 123,
                  "digest": "sha256:${validSha.uppercase()}"
                }
              ]
            }
        """.trimIndent()

        val release = parseReleaseJson(json)
        assertNotNull(release)
        assertEquals("v1.9.2", release!!.tag)
        assertEquals(AppVersion(1, 9, 2), release.version)
        assertEquals("BookStory 1.9.2", release.name)
        assertEquals("Notes and fixes", release.notes)
        assertEquals("https://github.com/mesheni/book-story-fork/releases/tag/v1.9.2", release.htmlUrl)
        assertEquals("BookStory-1.9.2-ru.apk", release.asset.name)
        assertEquals("https://example.com/BookStory-1.9.2-ru.apk", release.asset.downloadUrl)
        assertEquals(123L, release.asset.size)
        assertEquals(validSha, release.asset.sha256)
    }

    @Test
    fun rejectsDraftPrereleaseMalformedAndApklessReleases() {
        val base = """
            {
              "tag_name": "v1.9.2",
              "name": "Release",
              "body": "",
              "html_url": "https://github.com/mesheni/book-story-fork/releases/tag/v1.9.2",
              "draft": DRAFT,
              "prerelease": PRE,
              "assets": ASSETS
            }
        """
        val asset = """[{"name":"BookStory-1.9.2-ru.apk","browser_download_url":"https://example.com/app.apk","size":10}]"""
        assertNull(parseReleaseJson(base.replace("DRAFT", "true").replace("PRE", "false").replace("ASSETS", asset)))
        assertNull(parseReleaseJson(base.replace("DRAFT", "false").replace("PRE", "true").replace("ASSETS", asset)))
        assertNull(parseReleaseJson(base.replace("DRAFT", "false").replace("PRE", "false").replace("ASSETS", "[]")))
        assertNull(parseReleaseJson(base.replace("DRAFT", "false").replace("PRE", "false").replace("ASSETS", """[{"name":"x.txt","browser_download_url":"https://example.com/x.txt"}]""")))
        assertNull(parseReleaseJson("not json"))
    }

    @Test
    fun computesAndVerifiesFileSha256() {
        val file = File(temp.root, "hello.bin").apply { writeText("hello") }
        val expected = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
        assertEquals(expected, computeSha256Hex(file))
        assertTrue(verifyFileSha256(file, expected))
        assertTrue(verifyFileSha256(file, expected.uppercase()))
        assertFalse(verifyFileSha256(file, "0".repeat(64)))
        assertFalse(verifyFileSha256(File(temp.root, "missing"), expected))
    }

    @Test
    fun acceptsOnlySamePackageNewerVersionAndSameSigner() {
        val installed = UpdateApkIdentity(
            packageName = "ua.acclorite.book_story",
            versionCode = 16,
            signerSha256 = setOf(validSha)
        )
        val valid = installed.copy(versionCode = 17)
        assertEquals(UpdateApkValidation.Valid, validateUpdateApk(valid, installed))

        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.PACKAGE_MISMATCH),
            validateUpdateApk(valid.copy(packageName = "ua.acclorite.book_story.debug"), installed)
        )
        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.VERSION_NOT_NEWER),
            validateUpdateApk(valid.copy(versionCode = 16), installed)
        )
        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.VERSION_NOT_NEWER),
            validateUpdateApk(valid.copy(versionCode = 15), installed)
        )
        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.SIGNER_MISMATCH),
            validateUpdateApk(valid.copy(signerSha256 = setOf("b".repeat(64))), installed)
        )
        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.SIGNER_MISMATCH),
            validateUpdateApk(valid.copy(signerSha256 = emptySet()), installed)
        )
        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.UNREADABLE),
            validateUpdateApk(null, installed)
        )
        assertEquals(
            UpdateApkValidation.Invalid(UpdateApkInvalidReason.UNREADABLE),
            validateUpdateApk(valid, null)
        )
    }
}
