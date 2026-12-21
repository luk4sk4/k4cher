package com.supernova.launcher.k4cher.campo.centralita

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

// Vectors made with the Python `cryptography` package the Centralita uses,
// from a fixed P-256 key: the fingerprint is the Centralita's own function
// over the same SPKI, and the signature verifies here.
class SigningTest {

    private val spki = Base64.getDecoder().decode(
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEn62Erq4Iu+9/AQAU2CzvagneKwz4cbXODE8dE6WaWTQHy0V2nxBw4sJHD+Wxv+Yx" +
            "M8CwzcZOpL83kajsKgf9Tw=="
    )
    private val body = """{"grade":"good"}""".toByteArray()
    private val bodyHash = "fe83d7bf01c340d1519108d6515cd77548bbf546bfc72b45f861bc116711fbc2"
    private val pythonSignature =
        "MEUCIQCN61Lpl6xbGS9ROALduQzmcxdhvcntkS1wFwJU3jtvswIgJ5iz1Dtkk9be9zkMoQWKQXGQp6L76V06J6OFH1MweKQ"

    @Test
    fun `the fingerprint is the Centralita's, in four groups`() {
        assertEquals("2A22 \u00B7 A91F \u00B7 D74A \u00B7 C9B9", Signing.fingerprint(spki))
    }

    @Test
    fun `the fingerprint sets on two lines, or shortens to its ends`() {
        val fingerprint = "2A22 \u00B7 A91F \u00B7 D74A \u00B7 C9B9"
        assertEquals("2A22 \u00B7 A91F\nD74A \u00B7 C9B9", Signing.fingerprintLines(fingerprint))
        assertEquals("2A22\u2026C9B9", Signing.fingerprintShort(fingerprint))
        assertEquals("odd", Signing.fingerprintShort("odd"))
    }

    @Test
    fun `the canonical text is five lines with the body's hash`() {
        val text = Signing.canonical("post", "/api/k4cher/card/abc/answer?x=1", 1_766_300_000_000L, NONCE, body)
        assertEquals("POST\n/api/k4cher/card/abc/answer?x=1\n1766300000000\n$NONCE\n$bodyHash", text)
    }

    @Test
    fun `an empty body hashes as the empty string`() {
        val text = Signing.canonical("GET", "/api/k4cher/today", 1L, NONCE, ByteArray(0))
        assertTrue(text.endsWith("\ne3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"))
    }

    @Test
    fun `a signature made by the Centralita's library verifies against the same text`() {
        val text = Signing.canonical("POST", "/api/k4cher/card/abc/answer?x=1", 1_766_300_000_000L, NONCE, body)
        assertTrue(verify(publicKey(spki), text, pythonSignature))
    }

    @Test
    fun `headers carry a signature over the request that verifies`() {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair()
        val request = Signing.Request("PATCH", "/api/k4cher/tasks/t1", body)
        val nonce = ByteArray(Signing.NONCE_BYTES) { it.toByte() }
        val headers = Signing.headers("dev1", pair.private, request, 42L, nonce)

        assertEquals("dev1", headers[Signing.HEADER_DEVICE])
        assertEquals("42", headers[Signing.HEADER_TIME])
        val nonceText = headers.getValue(Signing.HEADER_NONCE)
        assertEquals(Signing.NONCE_BYTES, Base64.getUrlDecoder().decode(nonceText).size)
        assertFalse(nonceText.contains('='))
        val signature = headers.getValue(Signing.HEADER_SIGNATURE)
        assertFalse(signature.contains('=') || signature.contains('+') || signature.contains('/'))
        val text = Signing.canonical("PATCH", "/api/k4cher/tasks/t1", 42L, nonceText, body)
        assertTrue(verify(pair.public, text, signature))
        assertFalse(verify(pair.public, text.replace("t1", "t2"), signature))
    }

    private fun publicKey(der: ByteArray): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))

    private fun verify(key: PublicKey, text: String, signature: String): Boolean =
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(text.toByteArray())
            verify(Base64.getUrlDecoder().decode(signature))
        }

    private companion object {
        const val NONCE = "AAAAAAAAAAAAAAAAAAAAAA"
    }
}
