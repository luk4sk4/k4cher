package com.supernova.launcher.k4cher.campo.centralita

import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.centralita.CentralitaStore.Problem
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.LocalDate

// k4cher CAMPO: the Centralita on "para hoy" (diseno/conceptos/campo-pila.html):
// the label says when it last synced (a tap opens its screen), and under the
// tasks come today's plan, dotted, and a review card: its front, a tap for
// the back, then otra vez / difícil / bien / fácil. Nothing shows until this
// phone is paired.
internal class CentralitaToday(private val activity: FragmentActivity, view: View) {

    private val store = CentralitaStore.get(activity)
    private val sync = CentralitaSync.get(activity)
    private val texts = CentralitaTexts(activity)
    private val label: TextView = view.findViewById(R.id.campoTasksLabel)
    private val planLabel: View = view.findViewById(R.id.campoTasksPlanLabel)
    private val plan: LinearLayout = view.findViewById(R.id.campoTasksPlan)
    private val card: View = view.findViewById(R.id.campoTasksCard)
    private val front: TextView = view.findViewById(R.id.campoTasksCardFront)
    private val back: TextView = view.findViewById(R.id.campoTasksCardBack)
    private val hint: View = view.findViewById(R.id.campoTasksCardHint)
    private val grades: View = view.findViewById(R.id.campoTasksCardGrades)

    // The card whose back is showing, by id.
    private var revealed: String? = null
    private var shown: CentralitaWire.Card? = null
    private var answering = false

    init {
        card.setOnClickListener { reveal() }
        mapOf(
            R.id.campoTasksGradeAgain to CentralitaWire.Grade.AGAIN,
            R.id.campoTasksGradeHard to CentralitaWire.Grade.HARD,
            R.id.campoTasksGradeGood to CentralitaWire.Grade.GOOD,
            R.id.campoTasksGradeEasy to CentralitaWire.Grade.EASY
        ).forEach { (id, grade) -> view.findViewById<View>(id).setOnClickListener { answer(grade) } }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                store.state.filterNotNull().collect(::render)
            }
        }
    }

    // The page came into view: a sync, at most once a minute.
    fun onShown() = sync.onTasksShown()

    private fun render(state: CentralitaStore.State) {
        renderLabel(state)
        val today = LocalDate.now().toString()
        val blocks = if (state.paired && state.planDate == today) state.plan else emptyList()
        renderPlan(blocks)
        shown = state.card?.takeIf { state.paired }
        renderCard()
    }

    private fun renderLabel(state: CentralitaStore.State) {
        label.text = when {
            !state.paired -> activity.getString(R.string.k4cher_campo_tasks_title)
            state.problem == Problem.REFUSED -> activity.getString(R.string.k4cher_centralita_tasks_refused)
            state.problem == Problem.OFFLINE -> activity.getString(R.string.k4cher_centralita_tasks_offline)
            state.lastSync > 0 ->
                activity.getString(R.string.k4cher_centralita_tasks_label, texts.lastSync(state.lastSync))
            else -> activity.getString(R.string.k4cher_centralita_task)
        }
        if (state.paired) {
            label.setOnClickListener { CentralitaActivity.open(activity) }
        } else {
            label.setOnClickListener(null)
            label.isClickable = false
        }
    }

    private fun renderPlan(blocks: List<CentralitaWire.PlanBlock>) {
        planLabel.visibility = if (blocks.isEmpty()) View.GONE else View.VISIBLE
        plan.removeAllViews()
        val inflater = LayoutInflater.from(activity)
        blocks.forEach { block ->
            val row = inflater.inflate(R.layout.view_campo_plan_block, plan, false)
            row.findViewById<TextView>(R.id.campoPlanTime).text =
                CentralitaWire.planTime(block)?.let { CampoDates.time(activity, it) } ?: block.time
            row.findViewById<TextView>(R.id.campoPlanTitle).text = block.title
            plan.addView(row)
        }
    }

    private fun renderCard() {
        val current = shown
        card.visibility = if (current == null) View.GONE else View.VISIBLE
        if (current == null) return
        val open = revealed == current.id
        front.text = current.front
        back.text = current.back
        back.visibility = if (open) View.VISIBLE else View.GONE
        grades.visibility = if (open) View.VISIBLE else View.GONE
        hint.visibility = if (open) View.GONE else View.VISIBLE
        grades.alpha = if (answering) ANSWERING_ALPHA else 1f
    }

    // A tap turns the card over, and back again.
    private fun reveal() {
        val current = shown ?: return
        revealed = if (revealed == current.id) null else current.id
        renderCard()
    }

    private fun answer(grade: CentralitaWire.Grade) {
        val current = shown
        if (current == null || answering) return
        answering = true
        renderCard()
        activity.lifecycleScope.launch {
            val taken = sync.answer(current, grade)
            answering = false
            if (!taken) {
                Toast.makeText(activity, R.string.k4cher_centralita_error_offline, Toast.LENGTH_SHORT).show()
            }
            renderCard()
        }
    }

    private companion object {
        const val ANSWERING_ALPHA = 0.4f
    }
}
