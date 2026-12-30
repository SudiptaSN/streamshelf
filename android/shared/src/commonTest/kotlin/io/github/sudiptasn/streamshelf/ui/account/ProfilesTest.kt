package io.github.sudiptasn.streamshelf.ui.account

import io.github.sudiptasn.streamshelf.bridge.Profile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfilesTest {

    private fun profile(id: String, name: String, main: Boolean = false, open: Boolean = false, needsPin: Boolean = false) = Profile(
        id = id,
        name = name,
        picture = null,
        avatar = 0,
        main = main,
        needsPin = needsPin,
        managesAddons = main,
        locked = false,
        `open` = open,
    )

    @Test
    fun stateFlagsReflectOpenAndMainProfiles() {
        val empty = ProfilesState()
        assertNull(empty.open)
        assertFalse(empty.several)
        assertTrue(empty.mayEdit)

        val single = ProfilesState(all = listOf(profile("1", "Main", main = true, open = true)))
        assertEquals("1", single.open?.id)
        assertFalse(single.several)
        assertTrue(single.mayEdit)

        val asMain = ProfilesState(all = listOf(profile("1", "Main", main = true, open = true), profile("2", "Kids")))
        assertTrue(asMain.several)
        assertTrue(asMain.mayEdit)

        val asKids = ProfilesState(all = listOf(profile("1", "Main", main = true), profile("2", "Kids", open = true, needsPin = true)))
        assertTrue(asKids.several)
        assertFalse(asKids.mayEdit)
        assertEquals("2", asKids.open?.id)
    }
}
