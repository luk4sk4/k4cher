package com.supernova.launcher.k4cher.campo.centralita

import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.util.Base64

// k4cher CAMPO: the Centralita's device authentication, as the contract
// spells it (diseno/centralita-api.md). Plain JVM crypto with the key handed
// in, so the exact bytes are tested off the device; DeviceKey keeps the real
// key in the Android Keystore.
object Signing {

    const val HEADER_DEVICE = "X-K4-Device"
    const val HEADER_TIME = "X-K4-Time"
    const val HEADER_NONCE = "X-K4-Nonce"
    const val HEADER_SIGNATURE = "X-K4-Signature"
    const val NONCE_BYTES = 16

    private const val FINGERPRINT_BYTES = 8
    private const val GROUP = 4
    private const val GROUPS = 4
    private const val SEPARATOR = " \u00B7 "
    private const val ALGORITHM = "SHA256withECDSA"
    private const val HEX = "0123456789abcdef"
    private const val NIBBLE = 4
    private const val LOW = 0x0F

    // The first 8 bytes of sha256(SPKI DER), upper-case hex in groups of four:
    // "4F2A · 9C71 · B03E · 77D5". Telegram shows the same.
    fun fingerprint(spki: ByteArray): String =
        hex(sha256(spki).copyOf(FINGERPRINT_BYTES)).uppercase(java.util.Locale.ROOT)
            .chunked(GROUP).joinToString(SEPARATOR)

    // Set large on the pairing screen: two groups a line.
    fun fingerprintLines(fingerprint: String): String {
        val groups = fingerprint.split(SEPARATOR)
        if (groups.size != GROUPS) return fingerprint
        return groups.chunked(2).joinToString("\n") { it.joinToString(SEPARATOR) }
    }

    // "4F2A…77D5".
    fun fingerprintShort(fingerprint: String): String {
        val groups = fingerprint.split(SEPARATOR)
        return if (groups.size != GROUPS) fingerprint else groups.first() + "\u2026" + groups.last()
    }

    // The text signed: METHOD, the path with its query exactly as sent, the
    // time in ms, the nonce, and the body's sha256 in lower-case hex (that of
    // "" for no body), one per line.
    fun canonical(method: String, target: String, time: Long, nonce: String, body: ByteArray): String =
        listOf(method.uppercase(java.util.Locale.ROOT), target, time.toString(), nonce, hex(sha256(body)))
            .joinToString("\n")

    // SHA256withECDSA in DER, base64url without padding.
    fun sign(key: PrivateKey, text: String): String {
        val signature = Signature.getInstance(ALGORITHM)
        signature.initSign(key)
        signature.update(text.toByteArray(Charsets.UTF_8))
        return base64Url(signature.sign())
    }

    // The four headers of a signed request.
    fun headers(
        deviceId: String,
        key: PrivateKey,
        request: Request,
        time: Long,
        nonce: ByteArray
    ): Map<String, String> {
        val nonceText = base64Url(nonce)
        val text = canonical(request.method, request.target, time, nonceText, request.body)
        return mapOf(
            HEADER_DEVICE to deviceId,
            HEADER_TIME to time.toString(),
            HEADER_NONCE to nonceText,
            HEADER_SIGNATURE to sign(key, text)
        )
    }

    // What is signed of a request.
    class Request(val method: String, val target: String, val body: ByteArray)

    fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        bytes.forEach {
            val b = it.toInt()
            append(HEX[(b shr NIBBLE) and LOW])
            append(HEX[b and LOW])
        }
    }
}
