package io.github.sudiptasn.streamshelf.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class MemoryBackupPlatform(
    override val appVersion: String = "0.7.8.0-plus",
    private val clockMs: Long = 1_798_500_000_000L,
) : AppPlatform {
    val stores = LinkedHashMap<String, LinkedHashMap<String, BackupPrefValue>>()

    override val isDebug: Boolean = false
    override val name: String = "Test"
    override fun isOnline(): Boolean = true
    override val networkKey = kotlinx.coroutines.flow.MutableStateFlow(0L)
    override fun observeOnline() = kotlinx.coroutines.flow.emptyFlow<Boolean>()
    override fun ensureDownloadsRunning() {}
    override fun cancelFinishedNotifications(downloadIds: List<String>) {}
    override fun play(request: io.github.sudiptasn.streamshelf.player.PlayRequest) {}
    override val openDownloadsRequest = kotlinx.coroutines.flow.MutableStateFlow(false)
    override fun downloadsShown() {}
    override val imageCacheDir: String = "/tmp"
    override val downloadsLocationText: String? = null
    override fun settings(name: String): KeyValueStore = error("unused")
    override fun nowMillis(): Long = clockMs

    override fun readSettingsGroup(group: String): Map<String, BackupPrefValue> =
        stores[group]?.toMap().orEmpty()

    override fun writeSettingsGroup(group: String, entries: Map<String, BackupPrefValue>, replace: Boolean): Int {
        val map = stores.getOrPut(group) { LinkedHashMap() }
        if (replace) map.clear()
        map.putAll(entries)
        return entries.size
    }
}

class AppBackupTest {
    @Test
    fun roundTripsAllPrefTypesSpecialCharsAndAddons() {
        val src = MemoryBackupPlatform()
        src.stores["player"] = linkedMapOf(
            "font_size_sp" to BackupPrefValue("i", "22"),
            "autoplay_next" to BackupPrefValue("b", "true"),
            "speed" to BackupPrefValue("f", "1.25"),
            "last_seek_ms" to BackupPrefValue("l", "9876543210"),
            "label" to BackupPrefValue("s", "Quote \"\\\n\r\t\u0007 café 🎬"),
            "tags" to BackupPrefValue("ss", setValues = listOf("en", "hi", "bn")),
        )
        src.stores["ignored_runtime"] = linkedMapOf("job_id" to BackupPrefValue("i", "42"))
        src.stores["theme"] = linkedMapOf("palette_id" to BackupPrefValue("s", "rosey_amoled"))

        val bundle = AppBackup.exportBackup(
            includeAddons = true,
            addonUrls = listOf("https://addon.example.com/manifest.json", "invalid-scheme://bad", "https://addon.example.com/manifest.json"),
            platform = src,
        )
        assertEquals(listOf("https://addon.example.com/manifest.json"), bundle.addons)
        assertTrue("ignored_runtime" !in bundle.groups)

        val json = AppBackup.encodeBackup(bundle)
        val decoded = AppBackup.decodeBackup(json)
        assertEquals(bundle, decoded)

        val dst = MemoryBackupPlatform()
        val (groupsRestored, prefsRestored, skippedSaf) = AppBackup.applySettingsFromBackup(decoded, dst)
        assertEquals(2, groupsRestored)
        assertEquals(7, prefsRestored)
        assertEquals(0, skippedSaf)
        assertEquals("Quote \"\\\n\r\t\u0007 café 🎬", dst.stores["player"]?.get("label")?.value)
        assertEquals(listOf("en", "hi", "bn"), dst.stores["player"]?.get("tags")?.setValues)
    }

    @Test
    fun stripsPackageScopedSafUrisWhileKeepingPlainPaths() {
        val platform = MemoryBackupPlatform()
        platform.stores["library"] = linkedMapOf(
            "folder" to BackupPrefValue("s", "content://com.android.externalstorage.documents/tree/primary%3AMovies"),
            "before" to BackupPrefValue(
                "ss",
                setValues = listOf(
                    "content://com.android.externalstorage.documents/tree/primary%3AOld",
                    "/storage/emulated/0/Movies",
                ),
            ),
            "sort" to BackupPrefValue("s", "Title"),
        )
        platform.stores["local_library"] = linkedMapOf(
            "folders" to BackupPrefValue(
                "s",
                "content://com.android.externalstorage.documents/tree/primary%3ADownload\n/storage/emulated/0/Shows\n",
            ),
            "auto_scan" to BackupPrefValue("b", "true"),
        )

        val bundle = AppBackup.exportBackup(includeAddons = false, addonUrls = emptyList(), platform = platform)
        val summary = AppBackup.summarizeBackup(bundle)
        assertEquals(3, summary.safUriCount)
        assertEquals(0, summary.addonCount)

        val dst = MemoryBackupPlatform()
        val (_, _, skipped) = AppBackup.applySettingsFromBackup(bundle, dst)
        assertEquals(3, skipped)
        assertEquals(null, dst.stores["library"]?.get("folder"))
        assertEquals(listOf("/storage/emulated/0/Movies"), dst.stores["library"]?.get("before")?.setValues)
        assertEquals("Title", dst.stores["library"]?.get("sort")?.value)
        assertEquals("/storage/emulated/0/Shows", dst.stores["local_library"]?.get("folders")?.value)
    }

    @Test
    fun rejectsCorruptOrUnsupportedBackups() {
        assertFailsWith<IllegalArgumentException> { AppBackup.decodeBackup("not json") }
        assertFailsWith<IllegalArgumentException> {
            AppBackup.decodeBackup("""{"format":"other-app","version":1,"prefs":{}}""")
        }
        assertFailsWith<IllegalArgumentException> {
            AppBackup.decodeBackup("""{"format":"streamshelf-backup","version":99,"prefs":{}}""")
        }
        assertFailsWith<IllegalArgumentException> {
            AppBackup.decodeBackup("""{"format":"streamshelf-backup","version":1,"prefs":{}} trailing""")
        }
    }

    @Test
    fun acceptsLegacyVeloDlBackupFormat() {
        val raw = """
            {
              "format": "velodl-backup",
              "version": 1,
              "appVersion": "0.7.8.0-plus",
              "exportedAtMs": 123,
              "prefs": {
                "theme": { "amoled_black": { "t": "b", "v": "true" } }
              },
              "addons": []
            }
        """.trimIndent()
        val decoded = AppBackup.decodeBackup(raw)
        assertEquals("velodl-backup", decoded.format)
        assertEquals(setOf("theme"), decoded.groups.keys)
    }

    @Test
    fun unknownGroupsAreIgnoredOnDecode() {
        val raw = """
            {
              "format": "streamshelf-backup",
              "version": 1,
              "appVersion": "0.7.8.0-plus",
              "exportedAtMs": 123,
              "prefs": {
                "streamshelf.work": { "job": { "t": "i", "v": "1" } },
                "theme": { "amoled_black": { "t": "b", "v": "true" } }
              },
              "addons": []
            }
        """.trimIndent()
        val decoded = AppBackup.decodeBackup(raw)
        assertEquals(setOf("theme"), decoded.groups.keys)
    }
}
