package io.github.sudiptasn.streamshelf.player

import io.github.sudiptasn.streamshelf.platform.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

class SubtitleFontSizeTest {
    private class MemoryStore : KeyValueStore {
        private val map = HashMap<String, Any>()
        override fun getString(key: String): String? = map[key] as? String
        override fun putString(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
        override fun getBoolean(key: String, default: Boolean): Boolean = map[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    }

    @Test
    fun legacyPresetMigratesToSpAndExactSpRoundTrips() {
        val store = MemoryStore()
        store.putString("subtitle_size", "L")
        val prefs = PlayerPrefs(store)
        assertEquals(26, prefs.subtitleStyle.fontSizeSp)
        assertEquals(SubtitleSize.L, prefs.subtitleStyle.size)

        prefs.subtitleStyle = prefs.subtitleStyle.copy(fontSizeSp = 23)
        assertEquals(23, prefs.subtitleStyle.fontSizeSp)
        assertEquals(SubtitleSize.M, prefs.subtitleStyle.size)

        // Clamping guards.
        prefs.subtitleStyle = prefs.subtitleStyle.copy(fontSizeSp = 99)
        assertEquals(SubtitleStyle.MAX_FONT_SP, prefs.subtitleStyle.fontSizeSp)
        prefs.subtitleStyle = prefs.subtitleStyle.copy(fontSizeSp = 0)
        assertEquals(SubtitleStyle.MIN_FONT_SP, prefs.subtitleStyle.fontSizeSp)
    }
}
