package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.centralita.CentralitaStore.Problem
import com.supernova.launcher.k4cher.campo.centralita.CentralitaStore.Status
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// k4cher CAMPO: what the Centralita's screens say, in calm words: each
// state's heading, the fingerprint set large, the last sync, and what went
// wrong. Shared by the pairing screen and "para hoy".
internal class CentralitaTexts(private val context: Context) {

    fun crumb(status: Status): String = context.getString(
        if (status == Status.PENDING) R.string.k4cher_centralita_waiting_label else R.string.k4cher_centralita_crumb
    )

    fun title(status: Status): String = context.getString(
        when (status) {
            Status.NONE -> R.string.k4cher_centralita_pair_title
            Status.PENDING -> R.string.k4cher_centralita_waiting_title
            Status.REJECTED, Status.EXPIRED -> R.string.k4cher_centralita_ended_title
            Status.PAIRED -> R.string.k4cher_centralita_paired_title
        }
    )

    fun ended(status: Status): String = context.getString(
        if (status == Status.REJECTED) R.string.k4cher_centralita_rejected else R.string.k4cher_centralita_expired
    )

    fun meta(state: CentralitaStore.State): String {
        val short = Signing.fingerprintShort(state.fingerprint.orEmpty())
        return if (state.lastSync > 0) {
            context.getString(R.string.k4cher_centralita_paired_meta, lastSync(state.lastSync), short)
        } else {
            context.getString(R.string.k4cher_centralita_never_synced, short)
        }
    }

    // A time for today's syncs, a day and time for older ones.
    fun lastSync(millis: Long): String {
        val at = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        val time = CampoDates.time(context, at.toLocalTime())
        val day = at.toLocalDate()
        return if (day == LocalDate.now()) time else CampoDates.short(context, day) + " " + time
    }

    fun summary(on: Boolean): String = context.getString(
        R.string.k4cher_centralita_summary,
        context.getString(if (on) R.string.k4cher_centralita_summary_on else R.string.k4cher_centralita_summary_off)
    )

    fun problem(state: CentralitaStore.State): String? = when (state.problem) {
        Problem.OFFLINE -> context.getString(R.string.k4cher_centralita_error_offline)
        Problem.REFUSED -> context.getString(R.string.k4cher_centralita_error_refused)
        null -> null
    }

    fun refused(reason: CentralitaUrl.Reason): String = context.getString(
        when (reason) {
            CentralitaUrl.Reason.EMPTY -> R.string.k4cher_centralita_error_empty
            CentralitaUrl.Reason.MALFORMED -> R.string.k4cher_centralita_error_malformed
            CentralitaUrl.Reason.CLEARTEXT -> R.string.k4cher_centralita_error_cleartext
            CentralitaUrl.Reason.PATH -> R.string.k4cher_centralita_error_path
        }
    )

    fun failed(start: Pairing.Start.Failed): String = start.code?.let {
        context.getString(start.message, AppFormat.number(context, it))
    } ?: context.getString(start.message)

}
