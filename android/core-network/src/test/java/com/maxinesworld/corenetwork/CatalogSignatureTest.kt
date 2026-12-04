package com.maxinesworld.corenetwork

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSignatureTest {

    private val payload = "maxines-world catalog test vector"
    private val signature =
        "Gy9zKzvxzggKaxgXZ3b9URgy1PacFP0KEGs7vA6sAI6k5dZyciQh0xl0GN7PqUrOtobD1A7do+GsabtjqYskBQ=="
    private val publicKey = "GRInTAQ0rt7iKWMnYSk1yW3mv/qbfYBRFFdaOyRlBnY="

    @Test
    fun acceptsAValidSignature() {
        assertTrue(CatalogSignature.verifyText(payload, signature, publicKey))
    }

    @Test
    fun rejectsTamperedPayload() {
        assertFalse(CatalogSignature.verifyText("$payload ", signature, publicKey))
    }

    @Test
    fun rejectsATamperedSignature() {
        val tampered = signature.dropLast(4) + "AAAA"
        assertFalse(CatalogSignature.verifyText(payload, tampered, publicKey))
    }

    @Test
    fun rejectsAnotherKey() {
        val otherKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        assertFalse(CatalogSignature.verifyText(payload, signature, otherKey))
    }

    @Test
    fun rejectsEmptyInputs() {
        assertFalse(CatalogSignature.verifyText(payload, "", publicKey))
        assertFalse(CatalogSignature.verifyText(payload, signature, ""))
    }
}
