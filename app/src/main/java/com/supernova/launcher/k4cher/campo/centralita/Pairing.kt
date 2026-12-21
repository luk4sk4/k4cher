package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.centralita.CentralitaClient.Reply
import com.supernova.launcher.k4cher.campo.centralita.CentralitaStore.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.Base64

// k4cher CAMPO: pairing with the Centralita (diseno/centralita-api.md). A
// new key in the Keystore, its public half sent with this phone's name, and
// then the wait while the user compares fingerprints in Telegram and taps
// Aceptar: asked every 3 s while the screen is in view, given up after the
// Centralita's own 10 minutes. A refused or lapsed pairing deletes its key.
internal object Pairing {

    sealed interface Start {
        data object Asked : Start
        data class Failed(@StringRes val message: Int, val code: Int? = null) : Start
    }

    private const val POLL_MS = 3_000L
    private const val GIVE_UP_MS = 10 * 60_000L
    private const val TOO_MANY = 429
    private const val NOT_FOUND = 404

    suspend fun start(context: Context, url: String, name: String): Start = withContext(Dispatchers.IO) {
        val spki = try {
            DeviceKey.create()
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: ProviderException) {
            null
        }
        if (spki == null) {
            Start.Failed(R.string.k4cher_centralita_error_key)
        } else {
            ask(context, url, name, spki).also { if (it is Start.Failed) DeviceKey.delete() }
        }
    }

    private suspend fun ask(context: Context, url: String, name: String, spki: ByteArray): Start {
        val fingerprint = Signing.fingerprint(spki)
        val reply = CentralitaClient(url).pair(name, Base64.getEncoder().encodeToString(spki))
        return when {
            reply is Reply.Ok && reply.value.fingerprint.isNotEmpty() && reply.value.fingerprint != fingerprint ->
                Start.Failed(R.string.k4cher_centralita_error_mismatch)
            reply is Reply.Ok -> {
                CentralitaStore.get(context)
                    .startPairing(url, name, reply.value.deviceId, fingerprint, System.currentTimeMillis())
                Start.Asked
            }
            else -> failure(reply)
        }
    }

    private fun failure(reply: Reply<*>): Start.Failed = when (reply) {
        Reply.Network -> Start.Failed(R.string.k4cher_centralita_error_offline)
        Reply.Unauthorized -> Start.Failed(R.string.k4cher_centralita_error_refused)
        is Reply.Http -> if (reply.code == TOO_MANY) {
            Start.Failed(R.string.k4cher_centralita_error_busy)
        } else {
            Start.Failed(R.string.k4cher_centralita_error_http, reply.code)
        }
        is Reply.Ok -> Start.Failed(R.string.k4cher_centralita_error_http, 0)
    }

    // Asks until the pairing is settled one way or the other; cancelled
    // with the screen's coroutine when it goes out of view.
    suspend fun await(context: Context) {
        while (step(context)) delay(POLL_MS)
    }

    // One question to the Centralita; false once there is nothing to wait for.
    private suspend fun step(context: Context): Boolean {
        val store = CentralitaStore.get(context)
        val state = store.read()
        val url = state.url
        val id = state.deviceId
        if (state.status != Status.PENDING || url == null || id == null) return false
        if (System.currentTimeMillis() - state.pairStartedAt >= GIVE_UP_MS) {
            end(store, Status.EXPIRED)
        } else {
            settle(store, withContext(Dispatchers.IO) { CentralitaClient(url).pairStatus(id) })
        }
        return store.read().status == Status.PENDING
    }

    private suspend fun settle(store: CentralitaStore, reply: Reply<String>) {
        when {
            // The screen starts the first sync once it sees the pairing.
            reply is Reply.Ok && reply.value == "approved" -> {
                store.setProblem(null)
                store.setStatus(Status.PAIRED)
            }
            reply is Reply.Ok && reply.value == "rejected" -> end(store, Status.REJECTED)
            reply is Reply.Ok && reply.value == "expired" -> end(store, Status.EXPIRED)
            reply is Reply.Http && reply.code == NOT_FOUND -> end(store, Status.EXPIRED)
            reply is Reply.Ok -> store.setProblem(null)
            else -> store.setProblem(CentralitaStore.Problem.OFFLINE)
        }
    }

    private suspend fun end(store: CentralitaStore, status: Status) {
        DeviceKey.delete()
        store.setStatus(status)
    }

    // Cancelled from the screen, or disconnected: the key goes, and all but
    // the address with it.
    suspend fun forget(context: Context) {
        withContext(Dispatchers.IO) { DeviceKey.delete() }
        CentralitaStore.get(context).forget()
    }
}
