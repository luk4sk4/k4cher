package com.supernova.launcher.k4cher.campo.panel

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.net.toUri
import androidx.core.view.isNotEmpty
import com.supernova.launcher.R
import com.supernova.launcher.runLogged

// k4cher CAMPO panel: the toggles row. Torch, do not disturb and rotation
// switch here; wifi, bluetooth and mobile data only open Android's own
// panel (↗), since apps may not switch those. A switch that needs a
// permission opens the page that grants it instead, and never throws.
// Two rows of three, so every label fits on one line.
internal class PanelToggles(private val activity: Activity, private val grid: LinearLayout) {

    private val notifications = activity.getSystemService(NotificationManager::class.java)
    private val cameras = activity.getSystemService(CameraManager::class.java)
    private val torchId: String? = runCatching {
        cameras?.cameraIdList?.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()
    private var torchOn = false
    private val torch = cell(R.drawable.ic_campo_torch, R.string.k4cher_panel_torch) { toggleTorch() }
    private val quiet = cell(R.drawable.ic_campo_moon, R.string.k4cher_panel_dnd) { toggleQuiet() }
    private val rotate = cell(R.drawable.ic_campo_rotate, R.string.k4cher_panel_rotation) { toggleRotation() }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torchId) return
            torchOn = enabled
            torch.isActivated = enabled
        }
    }

    init {
        torch.visibility = if (torchId == null) View.GONE else View.VISIBLE
        cell(R.drawable.ic_campo_wifi, R.string.k4cher_panel_wifi) { openPanel(WIFI) }
        cell(R.drawable.ic_campo_bluetooth, R.string.k4cher_panel_bluetooth) { openPanel(BLUETOOTH) }
        cell(R.drawable.ic_campo_data, R.string.k4cher_panel_data) { openPanel(DATA) }
    }

    // Each time the panel shows: the states as they are now.
    fun start() {
        if (torchId != null) cameras?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        quiet.isActivated = notifications?.currentInterruptionFilter.let {
            it != null && it != NotificationManager.INTERRUPTION_FILTER_ALL &&
                it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }
        rotate.isActivated = Settings.System.getInt(
            activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0
        ) == 1
    }

    fun stop() {
        if (torchId != null) cameras?.unregisterTorchCallback(torchCallback)
    }

    private fun cell(icon: Int, label: Int, onTap: () -> Unit): View {
        val row = currentRow()
        val view = LayoutInflater.from(activity).inflate(R.layout.view_campo_panel_toggle, row, false)
        view.findViewById<ImageView>(R.id.campoToggleIcon).setImageResource(icon)
        view.findViewById<TextView>(R.id.campoToggleLabel).setText(label)
        view.contentDescription = activity.getString(label)
        view.setOnClickListener { onTap() }
        val params = view.layoutParams as LinearLayout.LayoutParams
        if (row.isNotEmpty()) params.marginStart = gap()
        row.addView(view, params)
        return view
    }

    // The last row while it has room, else a new one under it.
    private fun currentRow(): LinearLayout {
        val last = grid.getChildAt(grid.childCount - 1) as LinearLayout?
        if (last != null && last.childCount < PER_ROW) return last
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        if (grid.isNotEmpty()) params.topMargin = gap()
        grid.addView(row, params)
        return row
    }

    private fun gap() = (GAP_DP * activity.resources.displayMetrics.density).toInt()

    private fun toggleTorch() {
        val id = torchId ?: return
        runLogged("torch") { cameras?.setTorchMode(id, !torchOn) }
    }

    private fun toggleQuiet() {
        val manager = notifications ?: return
        if (!manager.isNotificationPolicyAccessGranted) {
            open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }
        val next = if (quiet.isActivated) {
            NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        }
        runLogged("do not disturb") { manager.setInterruptionFilter(next) }
        quiet.isActivated = !quiet.isActivated
    }

    private fun toggleRotation() {
        if (!Settings.System.canWrite(activity)) {
            askWriteSettings(activity)
            return
        }
        val next = !rotate.isActivated
        runLogged("rotation") {
            Settings.System.putInt(activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (next) 1 else 0)
        }
        rotate.isActivated = next
    }

    private fun openPanel(which: Int) {
        val q = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val action = when (which) {
            WIFI -> if (q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            else -> if (q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
        }
        open(Intent(action))
    }

    private fun open(intent: Intent) {
        runLogged("open settings") { activity.startActivity(intent) }
    }

    companion object {
        private const val GAP_DP = 6f
        private const val PER_ROW = 3
        private const val WIFI = 0
        private const val BLUETOOTH = 1
        private const val DATA = 2

        // Brightness and rotation are system settings: their page, for k4cher.
        fun askWriteSettings(activity: Activity) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${activity.packageName}".toUri())
            runLogged("write settings") { activity.startActivity(intent) }
        }
    }
}
