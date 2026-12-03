package com.maxinesworld.featureauth

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Credential encoding for the parent PIN.
 *
 * Current format (`v2`): `v2$<iterations>$<hash-hex>` derived with PBKDF2-HMAC-SHA256 over a
 * 16-byte per-install salt. The `v2` prefix and the iteration count travel with the hash so the
 * work factor can be raised later without a migration flag day.
 *
 * Legacy format (`v1`, read-only): double SHA-256 over `salt-hex || pin`, hex. A v1 credential is
 * upgraded to v2 in place after the first successful verification.
 *
 * [LEGACY_SHARED_PIN] is a **marker, never a credential**. Installs that still carry its hash were
 * never configured by a caregiver, so they are treated as unconfigured and forced through setup.
 */
object PinHasher {

    /** The PIN that older builds shipped as a fixed default. Never accepted as a PIN. */
    const val LEGACY_SHARED_PIN = "421988"

    const val PIN_LENGTH = 6

    private const val VERSION = "v2"
    private const val ITERATIONS = 120_000
    private const val MIN_ITERATIONS = 1_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val V2_PREFIX = "$VERSION\$"

    fun createSalt(random: SecureRandom = SecureRandom()): String =
        ByteArray(SALT_BYTES).also(random::nextBytes).toHex()

    fun isAcceptablePin(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    fun hash(pin: String, saltHex: String, iterations: Int = ITERATIONS): String {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iteration count out of range" }
        val spec = PBEKeySpec(pin.toCharArray(), saltHex.hexToBytes(), iterations, KEY_BITS)
        val derived = try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return "$V2_PREFIX$iterations\$${derived.toHex()}"
    }

    /**
     * Verifies [pin] against [stored], accepting both the current and the legacy encoding.
     *
     * The iteration count travels in the hash, so verification must honour the stored value:
     * re-deriving with today's constant makes any credential written under a different work
     * factor unverifiable. A stored count outside [MIN_ITERATIONS]..[MAX_ITERATIONS], a digest of
     * the wrong length, or malformed hex is rejected outright — never re-parsed as legacy.
     */
    fun verify(pin: String, stored: String, saltHex: String): Boolean {
        if (stored.isEmpty()) return false
        if (isLegacyHash(stored)) {
            return MessageDigest.isEqual(legacyHash(pin, saltHex).toByteArray(), stored.lowercase().toByteArray())
        }
        val iterations = parseV2Iterations(stored) ?: return false
        val candidate = runCatching { hash(pin, saltHex, iterations) }.getOrNull() ?: return false
        return MessageDigest.isEqual(candidate.toByteArray(), stored.lowercase().toByteArray())
    }

    /** Returns the work factor carried by a well-formed v2 credential, or null. */
    private fun parseV2Iterations(stored: String): Int? {
        val parts = stored.split('$')
        if (parts.size != 3 || parts[0] != VERSION) return null
        val iterations = parts[1].toIntOrNull() ?: return null
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null
        val digest = parts[2]
        val expectedLength = KEY_BITS / 8 * 2
        if (digest.length != expectedLength || digest.any { it.digitToIntOrNull(16) == null }) return null
        return iterations
    }

    fun isLegacyHash(stored: String): Boolean = !stored.startsWith(V2_PREFIX)

    /**
     * v1 encoding, kept only to verify and migrate credentials written by older builds.
     * Must stay byte-identical to the old `ParentAuthManager.hashPin`.
     */
    fun legacyHash(pin: String, saltHex: String): String {
        val first = MessageDigest.getInstance("SHA-256").run {
            update(saltHex.toByteArray(Charsets.UTF_8))
            update(pin.toByteArray(Charsets.UTF_8))
            digest()
        }
        return MessageDigest.getInstance("SHA-256").digest(first).toHex()
    }

    /** True when [stored] is the hash of the shipped shared PIN — i.e. never caregiver-chosen. */
    fun isSharedLegacyPin(stored: String, saltHex: String): Boolean {
        if (!isLegacyHash(stored)) return false
        return MessageDigest.isEqual(
            legacyHash(LEGACY_SHARED_PIN, saltHex).toByteArray(),
            stored.lowercase().toByteArray(),
        )
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray =
        ByteArray(length / 2) { index -> substring(index * 2, index * 2 + 2).toInt(16).toByte() }
}
