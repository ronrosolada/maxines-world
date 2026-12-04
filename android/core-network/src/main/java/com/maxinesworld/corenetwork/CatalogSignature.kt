package com.maxinesworld.corenetwork

import com.google.crypto.tink.signature.Ed25519PublicKey
import com.google.crypto.tink.subtle.Ed25519Verify
import com.google.crypto.tink.util.Bytes
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Verifies Ed25519 signatures over catalog bytes.
 *
 * The public key is compiled into the app; the private key never leaves the
 * content host. A missing or malformed signature is a verification failure,
 * never an implicit pass.
 */
object CatalogSignature {

    const val SIGNATURE_SUFFIX = ".sig"

    fun verify(
        payload: ByteArray,
        signatureBase64: String,
        publicKeyBase64: String = BuildConfig.CATALOG_PUBLIC_KEY,
    ): Boolean {
        if (publicKeyBase64.isBlank() || signatureBase64.isBlank()) return false
        return try {
            val keyBytes = Base64.getDecoder().decode(publicKeyBase64.trim())
            val signature = Base64.getDecoder().decode(signatureBase64.trim())
            val key = Ed25519PublicKey.create(Bytes.copyFrom(keyBytes))
            Ed25519Verify.create(key).verify(signature, payload)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun verifyText(
        text: String,
        signatureBase64: String,
        publicKeyBase64: String = BuildConfig.CATALOG_PUBLIC_KEY,
    ): Boolean = verify(text.toByteArray(StandardCharsets.UTF_8), signatureBase64, publicKeyBase64)
}
