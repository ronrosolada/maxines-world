package com.maxinesworld.featureauth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentSessionTest {

    @Test
    fun `a fresh session is not authorized`() {
        assertFalse(ParentSession().isAuthorized())
    }

    @Test
    fun `begin grants authorization for the TTL only`() {
        val session = ParentSession()
        session.begin(nowEpochMillis = 1_000L, ttlMillis = 5_000L)

        assertTrue(session.isAuthorized(nowEpochMillis = 1_000L))
        assertTrue(session.isAuthorized(nowEpochMillis = 5_999L))
        assertFalse("Expiry is exclusive", session.isAuthorized(nowEpochMillis = 6_000L))
        assertFalse(session.isAuthorized(nowEpochMillis = 60_000L))
    }

    @Test
    fun `revoke ends the session immediately`() {
        val session = ParentSession()
        session.begin(nowEpochMillis = 1_000L, ttlMillis = 600_000L)
        assertTrue(session.isAuthorized(nowEpochMillis = 2_000L))

        session.revoke()

        assertFalse(session.isAuthorized(nowEpochMillis = 2_000L))
        assertFalse(session.isAuthorized(nowEpochMillis = 1_500L))
    }

    @Test
    fun `a zero TTL never authorizes`() {
        val session = ParentSession()
        session.begin(nowEpochMillis = 1_000L, ttlMillis = 0L)

        assertFalse(session.isAuthorized(nowEpochMillis = 1_000L))
    }
}
