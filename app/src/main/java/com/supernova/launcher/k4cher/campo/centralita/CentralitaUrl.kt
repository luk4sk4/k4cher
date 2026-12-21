package com.supernova.launcher.k4cher.campo.centralita

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

// k4cher CAMPO: the Centralita's address as the user types it, made into the
// base every request starts from. Nothing is built in: the address lives on
// the phone only.
//
// https to any host. Plain http only to a Tailscale name (*.ts.net), whose
// traffic Tailscale already encrypts; res/xml/network_security_config.xml
// lets cleartext through for those names and nothing else. A bare Tailscale
// IP (100.64.0.0/10) can't be named in that file, so it needs https.
// [emulatorHost] is the debug build's way to the PC from the emulator
// (10.0.2.2), for testing against a stand-in server; release never has it.
object CentralitaUrl {

    sealed interface Parsed {
        data class Ok(val base: String) : Parsed
        data class Refused(val reason: Reason) : Parsed
    }

    enum class Reason { EMPTY, MALFORMED, CLEARTEXT, PATH }

    const val EMULATOR_HOST = "10.0.2.2"
    private const val TAILSCALE_SUFFIX = ".ts.net"

    fun parse(input: String, emulatorHost: Boolean = false): Parsed {
        val text = input.trim()
        val uri = toUri(if ("://" in text) text else "https://$text")
        return when {
            text.isEmpty() -> Parsed.Refused(Reason.EMPTY)
            uri == null -> Parsed.Refused(Reason.MALFORMED)
            else -> check(uri, emulatorHost)
        }
    }

    private fun check(uri: URI, emulatorHost: Boolean): Parsed {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')
        val malformed = scheme !in setOf("https", "http") || host.isNullOrEmpty() ||
            uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null
        val cleartextOk = host != null && (host.endsWith(TAILSCALE_SUFFIX) || (emulatorHost && host == EMULATOR_HOST))
        return when {
            malformed -> Parsed.Refused(Reason.MALFORMED)
            uri.rawPath.orEmpty().trimEnd('/').isNotEmpty() -> Parsed.Refused(Reason.PATH)
            scheme == "http" && !cleartextOk -> Parsed.Refused(Reason.CLEARTEXT)
            else -> Parsed.Ok(scheme + "://" + host + (if (uri.port >= 0) ":" + uri.port else ""))
        }
    }

    private fun toUri(text: String): URI? = try {
        URI(text)
    } catch (_: URISyntaxException) {
        null
    }
}
