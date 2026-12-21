package com.supernova.launcher.k4cher.campo.lock

import android.app.Notification
import android.content.pm.LauncherApps
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.campo.CampoGlyphs
import com.supernova.launcher.notification.SupernovaNotificationListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher CAMPO lock screen: the row of white glyphs for the apps with
// notifications waiting (LockNotices), a small number beside one with
// more than one. Nothing without notification access, nothing when the
// phone is set to show no notifications on the lock screen. A tap asks for
// the unlock and then opens the app ([open]).
internal class LockMarks(
    private val activity: ComponentActivity,
    private val row: LinearLayout,
    private val open: (LaunchableApp) -> Unit
) {
    private val density = activity.resources.displayMetrics.density

    // Read once per app while the screen is up: a new notification only
    // adds the glyphs not seen yet.
    private val glyphs = HashMap<String, Drawable?>()

    // What a mark stands for: the app to open, and its glyph once read.
    private class Shown(val mark: LockNotices.Mark, val app: LaunchableApp, val glyph: Drawable?)

    init {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                SupernovaNotificationListener.posted
                    .map { posted ->
                        if (lockScreenShowsNotifications()) marksOf(posted) else Marks(emptyList(), emptyMap())
                    }
                    .distinctUntilChanged()
                    .collect { render(it.marks, it.users) }
            }
        }
    }

    private fun lockScreenShowsNotifications(): Boolean =
        Settings.Secure.getInt(activity.contentResolver, LOCK_SCREEN_SHOW_NOTIFICATIONS, 1) != 0

    // The marks, and which user each one's app belongs to (by mark key).
    private data class Marks(val marks: List<LockNotices.Mark>, val users: Map<String, UserHandle>)

    private fun marksOf(posted: List<StatusBarNotification>): Marks {
        val users = HashMap<String, UserHandle>()
        val notices = posted.map { sbn ->
            val notification = sbn.notification
            val extras = notification.extras
            users["${sbn.user.hashCode()}/${sbn.packageName}"] = sbn.user
            LockNotices.Notice(
                packageName = sbn.packageName,
                userId = sbn.user.hashCode(),
                postTime = sbn.postTime,
                ongoing = sbn.isOngoing || (notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
                isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                groupKey = sbn.groupKey.orEmpty(),
                hasContent = !extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank() ||
                    !extras.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank(),
                secret = notification.visibility == Notification.VISIBILITY_SECRET
            )
        }
        return Marks(LockNotices.marks(notices, activity.packageName), users)
    }

    private suspend fun render(marks: List<LockNotices.Mark>, users: Map<String, UserHandle>) {
        val shown = withContext(Dispatchers.IO) {
            marks.mapNotNull { mark ->
                val app = appOf(mark, users[mark.key] ?: return@mapNotNull null) ?: return@mapNotNull null
                Shown(mark, app, glyphs.getOrPut(mark.key) { CampoGlyphs.load(activity, app) })
            }
        }
        row.removeAllViews()
        row.visibility = if (shown.isEmpty()) View.GONE else View.VISIBLE
        shown.forEach { row.addView(markView(it)) }
    }

    // The app's own launcher entry: a notification from something with no
    // icon in the drawer (the system) gets no mark.
    private fun appOf(mark: LockNotices.Mark, user: UserHandle): LaunchableApp? = runCatching {
        val info = activity.getSystemService(LauncherApps::class.java)
            .getActivityList(mark.packageName, user).firstOrNull() ?: return null
        LaunchableApp(
            packageName = mark.packageName,
            className = info.componentName.className,
            label = info.label.toString(),
            userSerial = activity.getSystemService(UserManager::class.java).getSerialNumberForUser(user)
        )
    }.getOrNull()

    private fun markView(shown: Shown): View {
        val size = (CELL_DP * density).toInt()
        val glyph = ImageView(activity).apply {
            setImageDrawable(shown.glyph?.constantState?.newDrawable()?.mutate())
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val count = LockNotices.countText(shown.mark.count) { AppFormat.number(activity, it) }
        return FrameLayout(activity).apply {
            contentDescription = shown.app.label
            setBackgroundResource(R.drawable.campo_row_press)
            addView(glyph, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
            count?.let { addView(countView(it), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END)) }
            setOnClickListener { open(shown.app) }
            layoutParams = LinearLayout.LayoutParams((TOUCH_DP * density).toInt(), (TOUCH_DP * density).toInt())
        }
    }

    private fun countView(text: String) = TextView(activity).apply {
        this.text = text
        setTextColor(activity.getColor(R.color.campo_ink))
        textSize = COUNT_SP
        typeface = Typeface.SERIF
        setPadding(0, (COUNT_TOP_DP * density).toInt(), (COUNT_END_DP * density).toInt(), 0)
    }

    private companion object {
        const val LOCK_SCREEN_SHOW_NOTIFICATIONS = "lock_screen_show_notifications"
        const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
        const val CELL_DP = 34f
        const val TOUCH_DP = 52f
        const val COUNT_SP = 12f
        const val COUNT_TOP_DP = 2f
        const val COUNT_END_DP = 3f
    }
}
