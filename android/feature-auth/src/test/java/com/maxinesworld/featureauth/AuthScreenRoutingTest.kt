package com.maxinesworld.featureauth

import org.junit.Assert.assertEquals
import org.junit.Test

/** M-AUTH1: the landing screen is decided once, from the resolved account. */
class AuthScreenRoutingTest {

    @Test
    fun `setup wins over empty children`() {
        assertEquals(AuthScreen.PIN_SETUP, initialScreen(requiresSetup = true, hasChildren = false))
    }

    @Test
    fun `setup wins over existing children`() {
        assertEquals(AuthScreen.PIN_SETUP, initialScreen(requiresSetup = true, hasChildren = true))
    }

    @Test
    fun `no children asks for a profile`() {
        assertEquals(AuthScreen.CREATE_PROFILE, initialScreen(requiresSetup = false, hasChildren = false))
    }

    @Test
    fun `a configured family lands on pin entry`() {
        assertEquals(AuthScreen.PIN_LOGIN, initialScreen(requiresSetup = false, hasChildren = true))
    }
}
