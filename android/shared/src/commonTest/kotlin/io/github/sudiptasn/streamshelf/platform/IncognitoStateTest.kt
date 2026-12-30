package io.github.sudiptasn.streamshelf.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IncognitoStateTest {
    @Test
    fun togglesAndReflectsStateInFlow() {
        IncognitoState.setEnabled(false)
        assertFalse(IncognitoState.isEnabled())
        assertFalse(IncognitoState.enabled.value)

        IncognitoState.toggle()
        assertTrue(IncognitoState.isEnabled())
        assertTrue(IncognitoState.enabled.value)

        IncognitoState.setEnabled(false)
        assertFalse(IncognitoState.isEnabled())
    }
}
