package com.supernova.launcher.k4cher.campo.lock

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.PowerManager
import android.text.format.DateFormat
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.supernova.launcher.AppLanguage
import com.supernova.launcher.databinding.ActivityK4cherLockBinding
import com.supernova.launcher.k4cher.campo.CampoWarmth
import com.supernova.launcher.k4cher.campo.FieldDrawable

// k4cher CAMPO: the lock screen, over the system's keyguard (which stays
// the lock: PIN, pattern, fingerprint). LockScreen puts it up as the screen
// goes off. The clock on a field as warm as INICIO's, the marks of the apps
// with notifications, and reading a tap away. A swipe up (or back) asks the
// system to unlock and goes; a reading or an app asks first, then opens.
// It never stands in the way: it goes whenever the phone turns out to be
// unlocked, and an unlock that fails hands over to the keyguard.
class LockActivity : ComponentActivity() {

    private lateinit var binding: ActivityK4cherLockBinding
    private lateinit var swipe: LockSwipe
    private var swiping = false
    private var unlocking = false

    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }

    // The screen back on, or the phone unlocked behind it (fingerprint,
    // face): go if it is no longer locked.
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = goIfUnlocked()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(false)
        enableEdgeToEdge()
        binding = ActivityK4cherLockBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()
        paintClock()
        swipe = LockSwipe(binding.lockContent) { unlock() }
        LockMarks(this, binding.lockMarks) { app ->
            unlock { LockScreen.openThroughLauncher(this, app.packageName, app.userSerial) }
        }
        LockReading(this, binding.root) { then -> unlock(then) }
        binding.lockHint.setOnClickListener { unlock() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = unlock()
        })
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_USER_PRESENT) }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        goIfUnlocked()
    }

    override fun onDestroy() {
        unregisterReceiver(screen)
        super.onDestroy()
    }

    private fun goIfUnlocked() {
        if (!LockRules.mayStay(power.isInteractive, keyguard.isKeyguardLocked)) finish()
    }

    private fun paintClock() {
        val density = resources.displayMetrics.density
        binding.lockClockField.background = FieldDrawable(BLUR_DP * density, CORNER_DP * density).apply {
            setColors(CampoWarmth.gradient(LockScreen.warmth), CampoWarmth.STOPS)
        }
        val skeleton = DateFormat.getBestDateTimePattern(AppLanguage.locale(this), "EEEEdMMMM").replace(",", "")
        binding.lockDate.format12Hour = skeleton
        binding.lockDate.format24Hour = skeleton
    }

    private fun applyInsets() {
        val content = binding.lockContent
        val top = content.paddingTop
        val bottom = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(view.paddingLeft, top + bars.top, view.paddingRight, bottom + bars.bottom)
            insets
        }
    }

    // The swipe sees every touch first; once a touch is a swipe, the views
    // under it are told it was cancelled and get no more of it.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val wasSwiping = swiping
        swiping = swipe.handle(ev)
        if (!swiping && !wasSwiping) return super.dispatchTouchEvent(ev)
        if (!wasSwiping) {
            val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        return true
    }

    // Asks the system to unlock: its bouncer for a PIN or a fingerprint, at
    // once for a swipe-only lock. [then] runs once it is unlocked.
    private fun unlock(then: (() -> Unit)? = null) {
        if (unlocking) return
        if (!keyguard.isKeyguardLocked) {
            then?.invoke()
            finish()
            return
        }
        unlocking = true
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                unlocking = false
                then?.invoke()
                finish()
            }

            // Back from the PIN pad: the lock screen as it was.
            override fun onDismissCancelled() {
                unlocking = false
                swipe.settle()
            }

            // Never a dead end: the system's keyguard takes over.
            override fun onDismissError() {
                unlocking = false
                finish()
            }
        })
    }

    private companion object {
        const val BLUR_DP = 6f
        const val CORNER_DP = 6f
    }
}
