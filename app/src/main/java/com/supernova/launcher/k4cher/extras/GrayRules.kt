package com.supernova.launcher.k4cher.extras

import com.supernova.launcher.k4cher.CensorLevel

// k4cher: grey for censored apps, after Android's own "colour correction ·
// greyscale" (the daltonizer in monochromacy). While a censored app (or a
// half one, if asked) is in front the system's grey goes on; the user's own
// values are saved first and given back exactly when the app leaves, when
// the guard stops, or at the next start if the process died in between.
// Pure, so the decisions are tested apart from Settings.Secure (Grayscale).
object GrayRules {

    const val ENABLED_KEY = "accessibility_display_daltonizer_enabled"
    const val MODE_KEY = "accessibility_display_daltonizer"
    const val ON = "1"
    const val MONOCHROMACY = "0"

    // The two values as the user had them; null where never set.
    data class Saved(val enabled: String?, val mode: String?) {
        fun encode(): String = "${enabled ?: NONE}$SEP${mode ?: NONE}"

        companion object {
            private const val NONE = "-"
            private const val SEP = ';'

            fun decode(raw: String?): Saved? {
                val parts = raw?.split(SEP)?.takeIf { it.size == 2 } ?: return null
                return Saved(parts[0].takeUnless { it == NONE }, parts[1].takeUnless { it == NONE })
            }
        }
    }

    sealed interface Step {
        data object Keep : Step

        // Save [save], then turn the grey on.
        data class Apply(val save: Saved) : Step

        // Write [saved] back, then forget it.
        data class Restore(val saved: Saved) : Step
    }

    // Whether the screen should be grey with [level]'s app in front (null:
    // no app of the user's in front). Only apps the guard looks after.
    fun wanted(extras: Extras, level: CensorLevel?, guarded: Boolean): Boolean = when {
        !extras.grayOn || level == null || !guarded -> false
        level == CensorLevel.CENSORED -> true
        else -> extras.grayHalf && level == CensorLevel.HALF
    }

    // [saved] is what k4cher keeps while its grey is on; [current] what the
    // system has now.
    fun step(want: Boolean, saved: Saved?, current: Saved): Step = when {
        want && saved == null -> Step.Apply(current)
        !want && saved != null -> Step.Restore(saved)
        else -> Step.Keep
    }
}
