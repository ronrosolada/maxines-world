package com.maxinesworld.featureauth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented proof that the shipped default PIN is gone and that the credential behaves:
 * fresh installs require setup, the old shared PIN never authenticates, legacy credentials
 * upgrade in place, and concurrent failures are serialized.
 */
@RunWith(AndroidJUnit4::class)
class ParentAuthManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var authManager: ParentAuthManager

    @Before
    fun setUp() = runBlocking {
        authManager = ParentAuthManager(context)
        authManager.clearAll()
    }

    @Test
    fun freshInstallRequiresSetup() = runBlocking {
        assertTrue(authManager.requiresSetup())
        assertFalse(authManager.hasPin())
        assertFalse("The old shared PIN must never authenticate", authManager.verifyPin("421988"))
    }

    @Test
    fun setPinCreatesTheCredential() = runBlocking {
        authManager.setPin("246810", "Ron")

        assertTrue(authManager.hasPin())
        assertFalse(authManager.requiresSetup())
        assertTrue(authManager.verifyPin("246810"))
        assertFalse(authManager.verifyPin("246811"))
        assertFalse(authManager.verifyPin("421988"))
        assertFalse("Five-digit PINs are not accepted", authManager.verifyPin("24681"))
        assertEquals("Ron", authManager.displayName.first())
    }

    @Test
    fun setPinRejectsAnythingButSixDigits() = runBlocking {
        listOf("1234", "1234567", "12a456", "").forEach { candidate ->
            try {
                authManager.setPin(candidate, "Ron")
                fail("Expected '$candidate' to be rejected")
            } catch (expected: IllegalArgumentException) {
                assertFalse(authManager.hasPin())
            }
        }
    }

    @Test
    fun legacySharedPinIsTreatedAsUnconfigured() = runBlocking {
        val salt = PinHasher.createSalt()
        context.authDataStore.edit {
            it[ParentAuthManager.KEY_PIN_SALT] = salt
            it[ParentAuthManager.KEY_PIN_HASH] = PinHasher.legacyHash(PinHasher.LEGACY_SHARED_PIN, salt)
        }

        assertFalse("A stored shared PIN is not a credential", authManager.hasPin())
        assertTrue(authManager.requiresSetup())
        assertFalse(authManager.verifyPin(PinHasher.LEGACY_SHARED_PIN))
    }

    @Test
    fun legacyCaregiverPinStillWorksAndUpgradesToV2() = runBlocking {
        val salt = PinHasher.createSalt()
        context.authDataStore.edit {
            it[ParentAuthManager.KEY_PIN_SALT] = salt
            it[ParentAuthManager.KEY_PIN_HASH] = PinHasher.legacyHash("135790", salt)
        }

        assertTrue(authManager.hasPin())
        assertTrue(authManager.verifyPin("135790"))

        val upgraded = context.authDataStore.data.first()[ParentAuthManager.KEY_PIN_HASH]!!
        assertFalse("The credential must be re-hashed after the first successful login", PinHasher.isLegacyHash(upgraded))
        assertTrue(authManager.verifyPin("135790"))
        assertFalse(authManager.verifyPin("135791"))
    }

    @Test
    fun concurrentFailuresAreSerialized() = runBlocking {
        val jobs = (1..5).map {
            async(kotlinx.coroutines.Dispatchers.Default) { authManager.recordFailedAttempt() }
        }
        jobs.awaitAll()

        assertEquals(5, authManager.getFailedAttempts())
        assertTrue("Fifth attempt must lock", authManager.getLockRemainingMillis() > 0L)
    }

    @Test
    fun successfulSetPinClearsLockout() = runBlocking {
        repeat(5) { authManager.recordFailedAttempt() }
        assertTrue(authManager.getLockRemainingMillis() > 0L)

        authManager.setPin("246810", "Ron")

        assertEquals(0, authManager.getFailedAttempts())
        assertEquals(0L, authManager.getLockRemainingMillis())
        assertEquals(0L, authManager.getLockedUntilEpochMillis())
    }

    @Test
    fun attemptCounterPersistsBeforeAnyVerification() = runBlocking {
        assertEquals(0, authManager.getFailedAttempts())

        val attempts = authManager.recordAttemptBeforeVerification()

        assertEquals(1, attempts)
        assertEquals(1, authManager.getFailedAttempts())
        authManager.resetFailedAttempts()
    }

    @Test
    fun resetFailedAttemptsClearsTheLockout() = runBlocking {
        repeat(5) { authManager.recordFailedAttempt() }
        authManager.resetFailedAttempts()

        assertEquals(0, authManager.getFailedAttempts())
        assertEquals(0L, authManager.getLockRemainingMillis())
    }
}
