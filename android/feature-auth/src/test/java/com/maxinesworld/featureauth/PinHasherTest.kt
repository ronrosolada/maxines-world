package com.maxinesworld.featureauth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun `accepts only six digits`() {
        assertTrue(PinHasher.isAcceptablePin("123456"))
        assertFalse(PinHasher.isAcceptablePin("12345"))
        assertFalse(PinHasher.isAcceptablePin("1234567"))
        assertFalse(PinHasher.isAcceptablePin("12345a"))
        assertFalse(PinHasher.isAcceptablePin(""))
    }

    @Test
    fun `current hashes are versioned and salted`() {
        val saltA = PinHasher.createSalt()
        val saltB = PinHasher.createSalt()
        assertNotEquals(saltA, saltB)

        val hash = PinHasher.hash("246810", saltA)
        assertTrue(hash.startsWith("v2\$120000\$"))
        assertFalse(PinHasher.isLegacyHash(hash))
        assertNotEquals(hash, PinHasher.hash("246810", saltB))
    }

    @Test
    fun `verify accepts the right PIN and rejects the wrong one`() {
        val salt = PinHasher.createSalt()
        val stored = PinHasher.hash("246810", salt)

        assertTrue(PinHasher.verify("246810", stored, salt))
        assertFalse(PinHasher.verify("246811", stored, salt))
        assertFalse(PinHasher.verify("421988", stored, salt))
    }

    @Test
    fun `legacy hashes still verify so existing PINs survive the upgrade`() {
        val salt = PinHasher.createSalt()
        val legacy = PinHasher.legacyHash("135790", salt)

        assertTrue(PinHasher.isLegacyHash(legacy))
        assertTrue(PinHasher.verify("135790", legacy, salt))
        assertFalse(PinHasher.verify("135791", legacy, salt))
        assertFalse(PinHasher.isSharedLegacyPin(legacy, salt))
    }

    @Test
    fun `the shipped shared PIN is recognised and can never be a credential`() {
        val salt = PinHasher.createSalt()
        val shared = PinHasher.legacyHash(PinHasher.LEGACY_SHARED_PIN, salt)

        assertTrue(PinHasher.isSharedLegacyPin(shared, salt))
        assertFalse(PinHasher.isSharedLegacyPin(PinHasher.hash("421988", salt), salt))
    }

    @Test
    fun `different salts produce different legacy hashes for the same PIN`() {
        val pin = "246810"
        assertNotEquals(
            PinHasher.legacyHash(pin, PinHasher.createSalt()),
            PinHasher.legacyHash(pin, PinHasher.createSalt()),
        )
    }

    // M-AUTH4: the stored work factor is authoritative.

    @Test
    fun `verify honours the iteration count carried by the hash`() {
        val salt = PinHasher.createSalt()
        val stored = PinHasher.hash("246810", salt, iterations = 2_000)

        assertTrue(stored.startsWith("v2\$2000\$"))
        assertTrue(PinHasher.verify("246810", stored, salt))
        assertFalse(PinHasher.verify("246811", stored, salt))
    }

    @Test
    fun `verify rejects out-of-range or malformed work factors`() {
        val salt = PinHasher.createSalt()
        val digest = "a".repeat(64)

        assertFalse(PinHasher.verify("246810", "v2\$0\$$digest", salt))
        assertFalse(PinHasher.verify("246810", "v2\$99999999\$$digest", salt))
        assertFalse(PinHasher.verify("246810", "v2\$abc\$$digest", salt))
        assertFalse(PinHasher.verify("246810", "v2\$120000\$deadbeef", salt))
        assertFalse(PinHasher.verify("246810", "v2\$120000\$${"g".repeat(64)}", salt))
        assertFalse(PinHasher.verify("246810", "v2\$120000", salt))
    }

    @Test
    fun `hash refuses an out-of-range work factor`() {
        val salt = PinHasher.createSalt()
        try {
            PinHasher.hash("246810", salt, iterations = 10)
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }
}
