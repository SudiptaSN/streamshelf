package io.github.sudiptasn.streamshelf.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerTest {
    @Test
    fun comparesVersionsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(UpdateChecker.isNewerVersion("1.2", "1.1.9"))
        assertTrue(UpdateChecker.isNewerVersion("v2.0.0-plus", "1.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("invalid", "1.0.0"))
    }

    @Test
    fun parsesGitHubLatestReleaseAndPrefersApkAsset() {
        val json = """
            {
              "tag_name": "v1.0.2",
              "name": "StreamShelf v1.0.2",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/SudiptaSN/streamshelf/releases/tag/v1.0.2",
              "body": "Line 1\nLine \"2\"\n\u2022 Bullet",
              "assets": [
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/SudiptaSN/streamshelf/releases/download/v1.0.2/SHA256SUMS.txt"
                },
                {
                  "name": "StreamShelf-1.0.2-armeabi-v7a.apk",
                  "size": 29000000,
                  "browser_download_url": "https://github.com/SudiptaSN/streamshelf/releases/download/v1.0.2/StreamShelf-1.0.2-armeabi-v7a.apk"
                },
                {
                  "name": "StreamShelf-1.0.2-arm64-v8a.apk",
                  "size": 33109106,
                  "digest": "sha256:c93890717f6845a0b89b4053d4fe59d9e2ab8d8508b1bd4a4a7f2f7e90fc4dad",
                  "browser_download_url": "https://github.com/SudiptaSN/streamshelf/releases/download/v1.0.2/StreamShelf-1.0.2-arm64-v8a.apk"
                }
              ]
            }
        """.trimIndent()
        val info = UpdateChecker.parseLatestReleaseJson(json)
        assertNotNull(info)
        assertEquals("v1.0.2", info.tagName)
        assertEquals("1.0.2", info.version)
        assertTrue(info.notes.contains("Line \"2\""))
        assertTrue(info.notes.contains("• Bullet"))
        assertEquals("StreamShelf-1.0.2-arm64-v8a.apk", info.apkName)
        assertEquals(33109106L, info.apkSizeBytes)
        assertEquals("c93890717f6845a0b89b4053d4fe59d9e2ab8d8508b1bd4a4a7f2f7e90fc4dad", info.apkSha256)
        assertEquals(
            "https://github.com/SudiptaSN/streamshelf/releases/download/v1.0.2/StreamShelf-1.0.2-arm64-v8a.apk",
            info.apkUrl,
        )
    }

    @Test
    fun ignoresDraftsAndPrereleases() {
        assertNull(UpdateChecker.parseLatestReleaseJson("""{"tag_name":"v1.1.0","draft":true,"prerelease":false}"""))
        assertNull(UpdateChecker.parseLatestReleaseJson("""{"tag_name":"v1.1.0","draft":false,"prerelease":true}"""))
        assertNull(UpdateChecker.parseLatestReleaseJson("not-json"))
    }

    @Test
    fun respectsDontShowAgainForAutomaticChecksOnly() {
        val info = UpdateInfo(
            tagName = "v1.0.2",
            version = "1.0.2",
            title = "StreamShelf v1.0.2",
            notes = "Fixes",
            htmlUrl = "https://github.com/SudiptaSN/streamshelf/releases/tag/v1.0.2",
        )
        assertFalse(UpdateChecker.shouldShowPrompt(info, "1.0.1", ignoredVersion = "v1.0.2", manual = false))
        assertTrue(UpdateChecker.shouldShowPrompt(info, "1.0.1", ignoredVersion = "v1.0.2", manual = true))
        assertTrue(UpdateChecker.shouldShowPrompt(info, "1.0.1", ignoredVersion = "v1.0.1", manual = false))
        assertFalse(UpdateChecker.shouldShowPrompt(info, "1.0.2", ignoredVersion = "", manual = true))
    }
}
