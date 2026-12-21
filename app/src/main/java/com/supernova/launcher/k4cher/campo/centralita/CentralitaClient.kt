package com.supernova.launcher.k4cher.campo.centralita

import com.supernova.launcher.k4cher.campo.centralita.CentralitaWire.json
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.HttpURLConnection

// k4cher CAMPO: the Centralita's API (diseno/centralita-api.md), blocking:
// call it off the main thread. Pairing goes unsigned; every data route
// carries the four signed headers [signer] makes. Every answer is one of
// four plain outcomes, never an exception.
class CentralitaClient(private val base: String, private val signer: Signer? = null) {

    // The signed headers of one request; null when this phone has no key.
    fun interface Signer {
        fun headers(request: Signing.Request): Map<String, String>?
    }

    sealed interface Reply<out T> {
        data class Ok<T>(val value: T) : Reply<T>

        // Refused (401): not approved, revoked, a clock far off, a bad signature.
        data object Unauthorized : Reply<Nothing>

        // Not reached: no network, no Tailscale, the server down.
        data object Network : Reply<Nothing>

        // Any other answer; [BAD_BODY] for a 2xx that doesn't read.
        data class Http(val code: Int) : Reply<Nothing>
    }

    fun pair(deviceName: String, publicKey: String): Reply<CentralitaWire.PairReply> {
        val body = encode(CentralitaWire.PairRequest.serializer(), CentralitaWire.PairRequest(deviceName, publicKey))
        return send("POST", PAIR, body, signed = false).decoded(CentralitaWire.PairReply.serializer())
    }

    fun pairStatus(deviceId: String): Reply<String> =
        when (val reply = send("GET", "$PAIR/${segment(deviceId)}", null, signed = false)
            .decoded(CentralitaWire.PairStatus.serializer())) {
            is Reply.Ok -> Reply.Ok(reply.value.status)
            is Reply.Http -> reply
            Reply.Unauthorized -> Reply.Unauthorized
            Reply.Network -> Reply.Network
        }

    fun today(): Reply<CentralitaWire.Today> =
        send("GET", "$API/today", null).decoded(CentralitaWire.Today.serializer())

    fun create(task: CentralitaWire.WireTask): Reply<CentralitaWire.WireTask> =
        send("POST", "$API/tasks", encode(CentralitaWire.WireTask.serializer(), task))
            .decoded(CentralitaWire.WireTask.serializer())

    fun patch(id: String, patch: CentralitaWire.TaskPatch): Reply<CentralitaWire.WireTask> =
        send("PATCH", "$API/tasks/${segment(id)}", encode(CentralitaWire.TaskPatch.serializer(), patch))
            .decoded(CentralitaWire.WireTask.serializer())

    fun delete(id: String): Reply<Unit> = send("DELETE", "$API/tasks/${segment(id)}", null).empty()

    fun answer(cardId: String, grade: CentralitaWire.Grade): Reply<Unit> = send(
        "POST", "$API/card/${segment(cardId)}/answer",
        encode(CentralitaWire.Answer.serializer(), CentralitaWire.Answer(grade.wire))
    ).empty()

    fun summary(summary: CentralitaWire.Summary): Reply<Unit> =
        send("POST", "$API/summary", encode(CentralitaWire.Summary.serializer(), summary)).empty()

    // The answer's body, for a 2xx; any other answer as its outcome.
    // Without a key to sign with, it goes as refused, never unsigned.
    private fun send(method: String, target: String, body: ByteArray?, signed: Boolean = true): Reply<ByteArray> {
        val headers = if (signed) signer?.headers(Signing.Request(method, target, body ?: ByteArray(0))) else emptyMap()
        val answer = headers?.let {
            try {
                CentralitaHttp.exchange(base + target, method, body, it)
            } catch (_: IOException) {
                null
            }
        }
        return when {
            headers == null -> Reply.Unauthorized
            answer == null -> Reply.Network
            answer.code == HttpURLConnection.HTTP_UNAUTHORIZED -> Reply.Unauthorized
            answer.code in OK_FIRST..OK_LAST -> Reply.Ok(answer.body)
            else -> Reply.Http(answer.code)
        }
    }

    companion object {
        const val BAD_BODY = 0
        private const val API = "/api/k4cher"
        private const val PAIR = "$API/pair"
        private const val OK_FIRST = 200
        private const val OK_LAST = 299
        private const val ASCII = 128

        // An id in a path, percent-encoded beyond the URL-safe characters,
        // so the path sent is the path signed.
        fun segment(id: String): String = buildString {
            id.toByteArray(Charsets.UTF_8).forEach { byte ->
                val c = (byte.toInt() and BYTE).toChar()
                if ((c.isLetterOrDigit() && c.code < ASCII) || c in "-_.~") {
                    append(c)
                } else {
                    append('%').append(Signing.hex(byteArrayOf(byte)).uppercase(java.util.Locale.ROOT))
                }
            }
        }

        private const val BYTE = 0xFF
    }
}

// A body that doesn't read as the contract says counts as a bad answer.
private fun <T> CentralitaClient.Reply<ByteArray>.decoded(into: KSerializer<T>): CentralitaClient.Reply<T> =
    when (this) {
        is CentralitaClient.Reply.Ok -> try {
            CentralitaClient.Reply.Ok(json.decodeFromString(into, value.toString(Charsets.UTF_8)))
        } catch (_: SerializationException) {
            CentralitaClient.Reply.Http(CentralitaClient.BAD_BODY)
        } catch (_: IllegalArgumentException) {
            CentralitaClient.Reply.Http(CentralitaClient.BAD_BODY)
        }
        is CentralitaClient.Reply.Http -> this
        CentralitaClient.Reply.Unauthorized -> CentralitaClient.Reply.Unauthorized
        CentralitaClient.Reply.Network -> CentralitaClient.Reply.Network
    }

private fun CentralitaClient.Reply<ByteArray>.empty(): CentralitaClient.Reply<Unit> = when (this) {
    is CentralitaClient.Reply.Ok -> CentralitaClient.Reply.Ok(Unit)
    is CentralitaClient.Reply.Http -> this
    CentralitaClient.Reply.Unauthorized -> CentralitaClient.Reply.Unauthorized
    CentralitaClient.Reply.Network -> CentralitaClient.Reply.Network
}

private fun <T> encode(serializer: KSerializer<T>, value: T): ByteArray =
    json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)
