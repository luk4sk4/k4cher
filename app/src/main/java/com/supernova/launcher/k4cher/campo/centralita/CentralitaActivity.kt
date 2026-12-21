package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherCentralitaBinding
import com.supernova.launcher.k4cher.campo.CampoDialogs
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.campo.centralita.CentralitaStore.Status
import com.supernova.launcher.k4cher.campo.reading.ReadingViews
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// k4cher CAMPO: ajustes · centralita (diseno/conceptos/campo-sistema.html,
// row 3). Pair this phone with the address typed here; then the fingerprint
// to compare in Telegram, asked about every 3 s while this screen is in
// view; then the connected phone with its last sync, the daily summary
// switch, "sincronizar ahora" and "desconectar".
class CentralitaActivity : ComponentActivity() {

    private lateinit var binding: ActivityK4cherCentralitaBinding
    private val store by lazy { CentralitaStore.get(this) }
    private val sync by lazy { CentralitaSync.get(this) }
    private val text by lazy { CentralitaTexts(this) }
    private var busy = false

    // The last thing an action here had to say, until a problem outranks it.
    private var notice: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherCentralitaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ReadingViews.insetScroll(binding.centralitaScroll)
        FieldDrawable.paint(binding.centralitaField, R.color.campo_page_tasks)
        FieldDrawable.paint(
            binding.centralitaFingerprint, R.color.campo_page_readings, blurDp = BLUR_DP, cornerDp = CORNER_DP
        )
        binding.centralitaName.setText(getString(R.string.k4cher_centralita_default_name, Build.MODEL))
        binding.centralitaPair.setOnClickListener { pair() }
        val forget = View.OnClickListener { lifecycleScope.launch { Pairing.forget(this@CentralitaActivity) } }
        binding.centralitaCancel.setOnClickListener(forget)
        binding.centralitaRetry.setOnClickListener(forget)
        binding.centralitaSyncNow.setOnClickListener { syncNow() }
        binding.centralitaDisconnect.setOnClickListener { confirmDisconnect() }
        binding.centralitaSummary.setOnClickListener {
            lifecycleScope.launch { store.setSummaryOn(!store.read().summaryOn) }
        }
        binding.centralitaSummaryNow.setOnClickListener { sendSummary() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { store.state.filterNotNull().collect(::render) }
                // The wait for Telegram runs only while this screen is seen.
                store.state.filterNotNull().map { it.status }.distinctUntilChanged().collectLatest {
                    if (it == Status.PENDING) Pairing.await(this@CentralitaActivity)
                    if (it == Status.PAIRED) sync.syncSoon()
                }
            }
        }
    }

    private fun render(state: CentralitaStore.State) {
        val shown = when (state.status) {
            Status.NONE -> binding.centralitaForm
            Status.PENDING -> binding.centralitaWaiting
            Status.REJECTED, Status.EXPIRED -> binding.centralitaEnded
            Status.PAIRED -> binding.centralitaPaired
        }
        listOf(binding.centralitaForm, binding.centralitaWaiting, binding.centralitaEnded, binding.centralitaPaired)
            .forEach { it.visibility = if (it === shown) View.VISIBLE else View.GONE }
        binding.centralitaCrumb.text = text.crumb(state.status)
        binding.centralitaTitle.text = text.title(state.status)
        if (state.status == Status.NONE && binding.centralitaUrl.text.isEmpty()) {
            binding.centralitaUrl.setText(state.url.orEmpty())
        }
        binding.centralitaFingerprint.text = Signing.fingerprintLines(state.fingerprint.orEmpty())
        binding.centralitaDevice.text =
            getString(R.string.k4cher_centralita_device_line, state.deviceName.orEmpty(), state.url.orEmpty())
        binding.centralitaEndedText.text = text.ended(state.status)
        binding.centralitaMeta.text = text.meta(state)
        binding.centralitaAddress.text = state.url.orEmpty()
        binding.centralitaSummary.text = text.summary(state.summaryOn)
        binding.centralitaSummaryNow.visibility = if (state.summaryOn) View.VISIBLE else View.GONE
        show(text.problem(state) ?: notice)
    }

    private fun pair() {
        if (busy) return
        val emulator = resources.getBoolean(R.bool.k4cher_centralita_emulator_host)
        when (val parsed = CentralitaUrl.parse(binding.centralitaUrl.text.toString(), emulator)) {
            is CentralitaUrl.Parsed.Refused -> say(text.refused(parsed.reason))
            is CentralitaUrl.Parsed.Ok -> {
                val name = binding.centralitaName.text.toString().trim()
                    .ifEmpty { getString(R.string.k4cher_centralita_default_name, Build.MODEL) }
                working(true)
                lifecycleScope.launch {
                    val start = Pairing.start(this@CentralitaActivity, parsed.base, name)
                    working(false)
                    if (start is Pairing.Start.Failed) say(text.failed(start))
                }
            }
        }
    }

    private fun working(on: Boolean) {
        busy = on
        binding.centralitaPair.isEnabled = !on
        binding.centralitaPair.setText(
            if (on) R.string.k4cher_centralita_pairing else R.string.k4cher_centralita_pair_button
        )
        if (on) say(null)
    }

    private fun syncNow() {
        lifecycleScope.launch {
            if (sync.sync()) say(getString(R.string.k4cher_centralita_synced))
        }
    }

    private fun sendSummary() {
        sync.sendSummary(force = true) { sent ->
            if (sent) say(getString(R.string.k4cher_centralita_summary_sent))
        }
    }

    private fun confirmDisconnect() {
        CampoDialogs.builder(this)
            .setTitle(R.string.k4cher_centralita_disconnect_title)
            .setMessage(R.string.k4cher_centralita_disconnect_body)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.k4cher_centralita_disconnect) { _, _ ->
                lifecycleScope.launch {
                    say(getString(R.string.k4cher_centralita_disconnected))
                    Pairing.forget(this@CentralitaActivity)
                }
            }
            .show()
    }

    private fun say(message: String?) {
        notice = message
        show(message)
    }

    private fun show(message: String?) {
        binding.centralitaMessage.text = message
        binding.centralitaMessage.visibility = if (message == null) View.GONE else View.VISIBLE
    }

    companion object {
        private const val BLUR_DP = 18f
        private const val CORNER_DP = 16f

        fun open(context: Context) {
            val intent = Intent(context, CentralitaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
