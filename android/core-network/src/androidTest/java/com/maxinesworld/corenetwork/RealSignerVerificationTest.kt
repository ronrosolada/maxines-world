package com.maxinesworld.corenetwork

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.MessageDigest

/**
 * S1 with real certificates: the digest pipeline is exercised against the certificate the
 * installed APK is actually signed with, not a stubbed byte array.
 */
@RunWith(AndroidJUnit4::class)
class RealSignerVerificationTest {

    @Test
    fun installedCertificateIsTrustedAndATamperedOneIsNot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val certificates = installedCertificates(context)
        assertTrue("the installed APK must expose at least one signer", certificates.isNotEmpty())

        val realDigest = sha256Hex(certificates.first())
        assertTrue(
            "a package signed with its own real certificate must be trusted",
            isTrustedCandidate(
                candidatePackage = context.packageName,
                candidateDigests = setOf(realDigest),
                installedPackage = context.packageName,
                installedDigests = setOf(realDigest),
            ),
        )

        val tampered = certificates.first().copyOf().also { bytes ->
            val index = bytes.size / 2
            bytes[index] = (bytes[index].toInt() xor 0x01).toByte()
        }
        assertFalse(
            "one flipped bit in the certificate must break trust",
            isTrustedCandidate(
                candidatePackage = context.packageName,
                candidateDigests = setOf(sha256Hex(tampered)),
                installedPackage = context.packageName,
                installedDigests = setOf(realDigest),
            ),
        )
    }

    @Suppress("DEPRECATION")
    private fun installedCertificates(context: Context): List<ByteArray> {
        val info = if (Build.VERSION.SDK_INT >= 28) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES,
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { it.toByteArray() }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
