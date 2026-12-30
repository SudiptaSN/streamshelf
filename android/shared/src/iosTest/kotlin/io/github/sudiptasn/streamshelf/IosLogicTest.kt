package io.github.sudiptasn.streamshelf

import io.github.sudiptasn.streamshelf.platform.UserDefaultsStore
import io.github.sudiptasn.streamshelf.player.PlayerPrefs
import io.github.sudiptasn.streamshelf.player.SubtitleSize
import io.github.sudiptasn.streamshelf.player.endTolerance
import io.github.sudiptasn.streamshelf.player.failedAtTheEnd
import io.github.sudiptasn.streamshelf.player.languageCode
import io.github.sudiptasn.streamshelf.player.sanitizeHeaders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Logic of the iOS app that runs on the simulator (`:shared:iosSimulatorArm64Test`). */
class IosLogicTest {
    @Test
    fun addonLanguagesBecomeTwoLetterCodes() {
        assertEquals("en", languageCode("eng"))
        assertEquals("pl", languageCode("pol"))
        assertEquals("pt", languageCode("pt-br"))
        assertEquals("de", languageCode("German"))
        assertEquals("xx", languageCode("xx"))
    }

    @Test
    fun settingsAreKeptInUserDefaults() {
        val store = UserDefaultsStore("ios-logic-test")
        store.putString("a", "b")
        assertEquals("b", store.getString("a"))
        store.putString("a", null)
        assertNull(store.getString("a"))
        assertTrue(store.getBoolean("flag", true))
        store.putBoolean("flag", false)
        assertFalse(store.getBoolean("flag", true))

        val prefs = PlayerPrefs(store)
        prefs.subtitleStyle = prefs.subtitleStyle.copy(size = SubtitleSize.XL)
        assertEquals(SubtitleSize.XL, PlayerPrefs(UserDefaultsStore("ios-logic-test")).subtitleStyle.size)
    }

    @Test
    fun theEndRulesOfThePlayer() {
        val hour = 3_600_000L
        assertTrue(failedAtTheEnd(hour - 5_000, hour))
        assertFalse(failedAtTheEnd(hour / 2, hour))
        assertTrue(endTolerance(hour) > 0)
    }

    @Test
    fun headersVlcCannotSendAreTold() {
        val headers = sanitizeHeaders(mapOf("User-Agent" to "x", "Referer" to "https://a", "Cookie" to "c"))
        assertEquals(listOf("User-Agent", "Referer", "Cookie"), headers.map { it.first })
    }
}

/** The OSStatus values [io.github.sudiptasn.streamshelf.platform.SecretRules] names are Security's. */
class KeychainStatusTest {
    @Test
    fun theStatusCodesAreSecuritys() {
        assertEquals(platform.Security.errSecSuccess, io.github.sudiptasn.streamshelf.platform.SecretRules.OK)
        assertEquals(platform.Security.errSecItemNotFound, io.github.sudiptasn.streamshelf.platform.SecretRules.NOT_FOUND)
        assertEquals(platform.Security.errSecDuplicateItem, io.github.sudiptasn.streamshelf.platform.SecretRules.DUPLICATE)
    }
}
