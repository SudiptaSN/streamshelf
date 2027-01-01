package io.github.sudiptasn.streamshelf.ui.settings

import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefs
import io.github.sudiptasn.streamshelf.ui.streams.SmartPrefsStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AioStreamsPresetTest {
    @Test
    fun buildsCleanPresetWithoutSportsAnimeRwindOrPersonalSecrets() {
        val json = AioStreamsPreset.buildConfigJson(includeHttpFallback = true, includeFamilyVariant = true)
        val low = json.lowercase()
        assertTrue("torrents-db" in low)
        assertTrue("meteor" in low)
        assertTrue("mediafusion" in low)
        assertTrue("hdhub" in low)
        assertTrue("opensubtitles-v3-plus" in low)
        assertTrue("tmdb-addon" in low)
        assertTrue("streaming-catalogs" in low)
        assertTrue("family" in low)
        assertTrue(""""instanceid":""" in low)
        assertTrue(""""includep2p":true""" in low)
        assertTrue(""""script":""" in low)
        assertFalse(""""description":"hindi""" in low)

        // Explicitly excluded from the preset + zero personal leakage.
        assertFalse("f1" in low)
        assertFalse("nuvio" in low)
        assertFalse("sport" in low)
        assertFalse("rwind" in low)
        assertFalse("anime-kitsu" in low)
        assertFalse("midnightignite" in low)
        assertFalse("e434e09e" in low)

        val noExtras = AioStreamsPreset.buildConfigJson(includeHttpFallback = false, includeFamilyVariant = false).lowercase()
        assertFalse("hdhub" in noExtras)
        assertTrue(""""variants": []""" in noExtras)
    }

    @Test
    fun normalizesInstanceUrlAndParsesResponses() {
        assertEquals(
            "https://example.org",
            AioStreamsPreset.normalizeInstanceUrl("https://example.org/stremio/configure/?foo=1"),
        )
        assertEquals(
            "https://example.org",
            AioStreamsPreset.normalizeInstanceUrl("https://example.org/stremio/"),
        )
        assertNull(AioStreamsPreset.normalizeInstanceUrl("ftp://bad.example"))

        val parsed = AioStreamsPreset.parseCreateUserResponse(
            "https://example.org",
            """{"success":true,"data":{"uuid":"abc-123","encryptedPassword":"enc"}}""",
        )
        assertNotNull(parsed)
        assertEquals("abc-123", parsed.uuid)
        assertEquals("https://example.org/stremio/abc-123/enc/manifest.json", parsed.manifestUrl)
        assertEquals("https://example.org/stremio/configure", parsed.configureUrl)

        assertEquals(
            "Signups disabled (HTTP 403)",
            AioStreamsPreset.parseErrorMessage("""{"error":"Signups disabled"}""", 403),
        )
        assertEquals(
            "line 1\nline \"2\" (HTTP 400)",
            AioStreamsPreset.parseErrorMessage("""{"error":{"message":"line 1\nline \"2\""}}""", 400),
        )
    }

    @Test
    fun smartPrefsStorePreservesCustomTypedIntegers() {
        val mem = HashMap<String, String>()
        val bools = HashMap<String, Boolean>()
        val store = object : KeyValueStore {
            override fun getString(key: String) = mem[key]
            override fun putString(key: String, value: String?) {
                if (value == null) mem.remove(key) else mem[key] = value
            }
            override fun getBoolean(key: String, default: Boolean) = bools[key] ?: default
            override fun putBoolean(key: String, value: Boolean) { bools[key] = value }
        }
        val prefs = SmartPrefsStore(store)
        prefs.save(SmartPrefs(episodeGb = 7, movieGb = 35, minPreferredSeeders = 42, maxHeight = 1080))
        val reloaded = prefs.load()
        assertEquals(7, reloaded.episodeGb)
        assertEquals(35, reloaded.movieGb)
        assertEquals(42, reloaded.minPreferredSeeders)
        assertFalse(reloaded.skipPacks)
        prefs.save(reloaded.copy(skipPacks = true))
        assertTrue(prefs.load().skipPacks)
    }

    @Test
    fun normalizesSubpathIpv6ShortUrlsAndUnescapesUnicodeJson() {
        assertEquals("http://x.y", AioStreamsPreset.normalizeInstanceUrl("http://x.y/"))
        assertEquals("https://[::1]:3000", AioStreamsPreset.normalizeInstanceUrl("https://[::1]:3000/"))
        assertEquals(
            "https://example.org/aio",
            AioStreamsPreset.normalizeInstanceUrl("https://example.org/aio/stremio/abc-123/enc-cfg/manifest.json"),
        )
        assertEquals("Bad <input> \u0026 more", AioStreamsPreset.unescapeJson("Bad \\u003cinput\\u003e \\u0026 more"))
        assertNull(validateIntInput("99999999999999999999", 1, 1000).first)
        assertTrue(validateIntInput("99999999999999999999", 1, 1000).second?.contains("maximum") == true)
    }
}
