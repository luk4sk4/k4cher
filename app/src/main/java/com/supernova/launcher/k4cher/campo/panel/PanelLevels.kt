package com.supernova.launcher.k4cher.campo.panel

import android.app.Activity
import android.media.AudioManager
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.supernova.launcher.R
import com.supernova.launcher.runLogged

// k4cher CAMPO panel: brightness and the three volumes (media, ring,
// alarm) as fields to drag. Brightness is a system setting: without
// k4cher's right to write it, the first drag leaves the field where it is
// and says so, calmly, with the way to grant it. The ring volume is the
// system's alone under do not disturb; that is said too.
internal class PanelLevels(private val activity: Activity, root: View) {

    private val audio = activity.getSystemService(AudioManager::class.java)
    private val brightnessNote: TextView = root.findViewById(R.id.campoPanelBrightnessNote)
    private val brightnessAsk: View = root.findViewById(R.id.campoPanelBrightnessAsk)
    private val volumeNote: View = root.findViewById(R.id.campoPanelVolumeNote)
    private val brightness = LevelField(activity).apply {
        icon = AppCompatResources.getDrawable(activity, R.drawable.ic_campo_sun)
        contentDescription = activity.getString(R.string.k4cher_panel_brightness)
        onStart = ::mayWriteBrightness
        onChange = ::writeBrightness
    }
    private val volumes = STREAMS.map { (stream, icon, label) ->
        stream to LevelField(activity).apply {
            this.icon = AppCompatResources.getDrawable(activity, icon)
            contentDescription = activity.getString(label)
            onChange = { setVolume(stream, it) }
        }
    }

    init {
        root.findViewById<FrameLayout>(R.id.campoPanelBrightness).addView(
            brightness, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        val list = root.findViewById<LinearLayout>(R.id.campoPanelVolumes)
        val density = activity.resources.displayMetrics.density
        volumes.forEach { (_, field) ->
            list.addView(
                field,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (VOLUME_DP * density).toInt())
                    .apply { bottomMargin = (GAP_DP * density).toInt() }
            )
        }
        brightnessAsk.setOnClickListener { PanelToggles.askWriteSettings(activity) }
    }

    // Each time the panel shows: the levels as they are now.
    fun refresh() {
        val resolver = activity.contentResolver
        val level = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, MAX_BRIGHTNESS / 2)
        brightness.value = level / MAX_BRIGHTNESS.toFloat()
        volumes.forEach { (stream, field) -> field.value = volumeOf(stream) }
        if (Settings.System.canWrite(activity)) showBrightnessHint(asking = false)
        volumeNote.visibility = View.GONE
    }

    private fun mayWriteBrightness(): Boolean {
        val may = Settings.System.canWrite(activity)
        showBrightnessHint(asking = !may)
        return may
    }

    private fun showBrightnessHint(asking: Boolean) {
        brightnessNote.setText(
            if (asking) R.string.k4cher_panel_brightness_ask else R.string.k4cher_panel_brightness_hint
        )
        brightnessAsk.visibility = if (asking) View.VISIBLE else View.GONE
    }

    private fun writeBrightness(value: Float) {
        runLogged("brightness") {
            val resolver = activity.contentResolver
            Settings.System.putInt(
                resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val level = (MIN_BRIGHTNESS + value * (MAX_BRIGHTNESS - MIN_BRIGHTNESS)).toInt()
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, level)
        }
    }

    private fun volumeOf(stream: Int): Float {
        val manager = audio ?: return 0f
        val min = manager.getStreamMinVolume(stream)
        val max = manager.getStreamMaxVolume(stream)
        return if (max > min) (manager.getStreamVolume(stream) - min) / (max - min).toFloat() else 0f
    }

    private fun setVolume(stream: Int, value: Float) {
        val manager = audio ?: return
        val min = manager.getStreamMinVolume(stream)
        val max = manager.getStreamMaxVolume(stream)
        val level = min + Math.round(value * (max - min))
        try {
            manager.setStreamVolume(stream, level, 0)
        } catch (_: SecurityException) {
            // Do not disturb holds the ring volume: the field goes back.
            volumeNote.visibility = View.VISIBLE
            volumes.firstOrNull { it.first == stream }?.second?.value = volumeOf(stream)
        }
    }

    private companion object {
        const val MAX_BRIGHTNESS = 255
        const val MIN_BRIGHTNESS = 1
        const val VOLUME_DP = 20f
        const val GAP_DP = 8f
        val STREAMS = listOf(
            Triple(AudioManager.STREAM_MUSIC, R.drawable.ic_campo_speaker, R.string.k4cher_panel_media),
            Triple(AudioManager.STREAM_RING, R.drawable.ic_campo_bell, R.string.k4cher_panel_ring),
            Triple(AudioManager.STREAM_ALARM, R.drawable.ic_campo_alarm, R.string.k4cher_panel_alarm)
        )
    }
}
