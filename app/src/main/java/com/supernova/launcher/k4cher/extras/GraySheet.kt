package com.supernova.launcher.k4cher.extras

import android.content.ClipData
import android.content.ClipboardManager
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.supernova.launcher.R

// k4cher extras: the grey's sheet. On or off, half apps too or not, and
// while the permission is missing the exact adb line for this build, to
// copy. Turned off, the user's own colours come back at once.
class GraySheet(private val activity: FragmentActivity, private val onClosed: () -> Unit = {}) {

    private val store = ExtrasStore.get(activity)
    private val gray = Grayscale.get(activity)

    fun open() {
        val sheet = ExtraSheet(activity, R.string.k4cher_gray_title, R.string.k4cher_gray_body, onClosed)
        val on = sheet.row {
            store.update { it.copy(grayOn = !it.grayOn) }
            if (!store.current().grayOn) gray.release()
        }
        val half = sheet.row {
            store.update { it.copy(grayHalf = !it.grayHalf) }
            if (!store.current().grayHalf) gray.release()
        }
        sheet.render = {
            val extras = store.current()
            on.setText(if (extras.grayOn) R.string.k4cher_gray_on else R.string.k4cher_gray_off)
            half.setText(if (extras.grayHalf) R.string.k4cher_gray_half_on else R.string.k4cher_gray_half_off)
            half.alpha = if (extras.grayOn) 1f else DIMMED
            half.isEnabled = extras.grayOn
            if (gray.canWrite()) {
                sheet.note(null, null)
            } else {
                val line = Grayscale.grantCommand(activity)
                sheet.note(null, explained(line), R.string.k4cher_gray_copy) { copy(line) }
            }
        }
        sheet.show()
    }

    // Why, then the line itself in a typewriter face, as it is typed.
    private fun explained(line: String): CharSequence {
        val why = activity.getString(R.string.k4cher_gray_permission) + "\n\n"
        return SpannableString(why + line).apply {
            setSpan(TypefaceSpan("monospace"), why.length, why.length + line.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun copy(line: String) {
        activity.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(activity.getString(R.string.k4cher_gray_title), line))
        Toast.makeText(activity, R.string.k4cher_gray_copied, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val DIMMED = 0.45f
    }
}
