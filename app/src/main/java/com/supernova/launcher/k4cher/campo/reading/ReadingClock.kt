package com.supernova.launcher.k4cher.campo.reading

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

// k4cher CAMPO lecturas: time spent reading in one of k4cher's own readers,
// counted while it is resumed (in front, not behind a dialog or another
// app) and added to today's reading time as it pauses.
class ReadingClock(activity: ComponentActivity) : DefaultLifecycleObserver {

    private val store = ReadingStore.get(activity)
    private var since = 0L

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onResume(owner: LifecycleOwner) {
        since = SystemClock.elapsedRealtime()
    }

    override fun onPause(owner: LifecycleOwner) {
        if (since == 0L) return
        store.addReading(SystemClock.elapsedRealtime() - since)
        since = 0L
    }
}
