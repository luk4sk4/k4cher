package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import com.supernova.launcher.k4cher.campo.centralita.CentralitaClient.Reply
import com.supernova.launcher.k4cher.campo.tasks.TaskStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.time.LocalDate
import java.time.LocalDateTime

// k4cher CAMPO: when and how this phone talks to its Centralita, once
// paired. A sync sends the tasks changed here and brings today's tasks,
// plan and review card. It runs when "para hoy" shows (at most once a
// minute), a few seconds after a task is changed here, and from the pairing
// screen; the app has no WorkManager, so nothing runs in the background.
// One at a time; one per process.
class CentralitaSync private constructor(context: Context) {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val store = CentralitaStore.get(app)
    private val tasks = TaskStore.get(app)
    private val random = SecureRandom()

    @Volatile
    private var lastRun = 0L

    init {
        // A burst of edits (adding three tasks in a row) goes as one round.
        scope.launch {
            tasks.edits.collectLatest {
                delay(EDIT_DEBOUNCE_MS)
                sync()
            }
        }
    }

    // "Para hoy" came into view.
    fun onTasksShown() {
        if (System.currentTimeMillis() - lastRun >= THROTTLE_MS) scope.launch { sync() }
    }

    fun syncSoon() {
        scope.launch { sync() }
    }

    // Whether it reached the Centralita.
    suspend fun sync(): Boolean = lock.withLock {
        val state = store.read()
        val client = client(state) ?: return@withLock false
        lastRun = System.currentTimeMillis()
        val today = LocalDate.now()
        val reply = withContext(Dispatchers.IO) { TaskRound(client, tasks).run(today) }
        if (reply is Reply.Ok) store.synced(System.currentTimeMillis(), today.toString(), reply.value)
        note(reply)
    }

    // The review card's answer; true once the Centralita took it (or the
    // card was already gone there). The next card comes with a sync.
    suspend fun answer(card: CentralitaWire.Card, grade: CentralitaWire.Grade): Boolean {
        val client = client(store.read()) ?: return false
        val reply = withContext(Dispatchers.IO) { client.answer(card.id, grade) }
        val taken = reply is Reply.Ok || (reply as? Reply.Http)?.code == NOT_FOUND
        if (taken) {
            store.cardAnswered(card.id)
            store.setProblem(null)
            syncSoon()
        } else {
            note(reply)
        }
        return taken
    }

    // The day's totals, if the user turned the summary on; [force] sends
    // it now (the screen's "send now"), otherwise only once a day after 21:00.
    fun sendSummary(force: Boolean, onDone: (Boolean) -> Unit = {}) {
        scope.launch {
            val state = store.read()
            val now = LocalDateTime.now()
            val due = state.summaryOn && (force || DailySummary.isDue(now, state.summaryOn, state.summaryDate))
            val client = client(state)
            val sent = if (due && client != null) {
                val summary = DailySummary.build(SummarySource.today(app))
                note(client.summary(summary)).also { if (it) store.summarySent(now.toLocalDate().toString()) }
            } else {
                false
            }
            withContext(Dispatchers.Main) { onDone(sent) }
        }
    }

    // A client for the paired Centralita, signing with this phone's key.
    private fun client(state: CentralitaStore.State): CentralitaClient? {
        val url = state.url
        val deviceId = state.deviceId
        if (!state.paired || url == null || deviceId == null) return null
        return CentralitaClient(url) { request ->
            DeviceKey.privateKey()?.let { key ->
                val nonce = ByteArray(Signing.NONCE_BYTES).also(random::nextBytes)
                Signing.headers(deviceId, key, request, System.currentTimeMillis(), nonce)
            }
        }
    }

    // Keeps what went wrong for the screens to say; true when it went through.
    private suspend fun note(reply: Reply<*>): Boolean {
        val problem = when (reply) {
            is Reply.Ok -> null
            Reply.Unauthorized -> CentralitaStore.Problem.REFUSED
            Reply.Network, is Reply.Http -> CentralitaStore.Problem.OFFLINE
        }
        store.setProblem(problem)
        return problem == null
    }

    companion object {
        private const val THROTTLE_MS = 60_000L
        private const val EDIT_DEBOUNCE_MS = 2_000L
        private const val NOT_FOUND = 404

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: CentralitaSync? = null

        fun get(context: Context): CentralitaSync =
            instance ?: synchronized(this) { instance ?: CentralitaSync(context).also { instance = it } }
    }
}
