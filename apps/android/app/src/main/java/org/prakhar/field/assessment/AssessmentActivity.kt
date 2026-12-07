package org.prakhar.field.assessment

import android.app.AlertDialog
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import org.prakhar.field.development.DevelopmentUi
import org.prakhar.field.development.Field
import org.prakhar.field.development.amber
import org.prakhar.field.development.cyan
import org.prakhar.field.PersonalProfile
import org.prakhar.field.sports.sports
import org.prakhar.field.ink
import org.prakhar.field.lime
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale

class AssessmentActivity : ComponentActivity() {
    private val ui by lazy { DevelopmentUi(this) }
    private val store by lazy { AssessmentStore(this) }
    private var athlete: String? = null
    private var stationIndex = 0
    private var selectedAttempt: String? = null
    private lateinit var root: LinearLayout
    private lateinit var scroll: ScrollView
    private val sportChoices by lazy {
        PersonalProfile.load(this)?.disciplines?.map { it.name }
            ?: sports.map { it.name }.sortedByDescending { it == "Athletics" }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        athlete = savedInstanceState?.getString("athlete")
        stationIndex = (savedInstanceState?.getInt("station") ?: 0).coerceIn(assessmentStations.indices)
        selectedAttempt = savedInstanceState?.getString("selection")
        root = ui.column().apply { setBackgroundColor(ink) }
        setContentView(root)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("athlete", athlete)
        outState.putInt("station", stationIndex)
        outState.putString("selection", selectedAttempt)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        store.close()
        super.onDestroy()
    }

    private fun render(keepPosition: Boolean = false): Unit = with(ui) {
        val previousPosition = if (keepPosition && ::scroll.isInitialized) scroll.scrollY else 0
        root.removeAllViews()
        val top = column().apply {
            setPadding(dp(16), dp(4), dp(16), dp(10))
            place(row(text("PRAKHAR  /  GATI LAB", 13, lime, true) to 3f, button("Back") { finish() } to 1f), 0)
        }
        root.addView(top, LinearLayout.LayoutParams(-1, -2))
        val body = column().apply { setPadding(dp(16), 0, dp(16), dp(25)) }
        scroll = ScrollView(this@AssessmentActivity).apply {
            isFillViewport = true
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        with(body) {
            heading("Assessment day")
            val queue = runCatching { store.athletes() }.getOrElse {
                card("Local register unavailable") { place(button("Retry") { render() }) }
                return
            }
            if (athlete !in queue) athlete = queue.firstOrNull()
            val code = athlete
            val station = assessmentStations[stationIndex]
            place(row(
                button(code ?: "Choose athlete", color = cyan) { chooseAthlete(queue) } to 1.5f,
                button("Add athlete") { addAthlete() } to 1f
            ))
            if (queue.size > 1 && code != null) place(button("Next athlete") {
                selectAthlete(queue[(queue.indexOf(code) + 1) % queue.size])
            }, 7)
            place(row(
                button("Programme stations", stationIndex < 5) { switchStation(0) } to 1f,
                button("Training drills", stationIndex >= 5) { switchStation(5) } to 1f
            ))
            val stationIndices = if (stationIndex < 5) 0..4 else 5..11
            stationIndices.chunked(2).forEach { indices ->
                place(row(*indices.map { index ->
                    button(assessmentStations[index].title, index == stationIndex) {
                        switchStation(index)
                    } to 1f
                }.toTypedArray()), 6)
            }
            card(station.title) {
                copy(station.guide)
                caption("Coach-entered evidence · ${station.unit} · ${station.methods.joinToString(" or ")}")
                place(button("Record attempt", true) {
                    if (code == null) addAthlete { entry(station, it, null, null) }
                    else {
                        runCatching { store.attempts(code, station.id).firstOrNull() }
                            .onSuccess { entry(station, code, null, it) }
                            .onFailure { render(true) }
                    }
                })
            }
            if (code != null) {
                val result = runCatching { store.attempts(code, station.id) }
                if (result.isFailure) {
                    card("The assessment records could not be opened") { place(button("Retry") { render(true) }) }
                } else {
                    val all = result.getOrThrow()
                    val latest = all.groupBy { it.id }.values.map { attempts -> attempts.maxBy { it.revision } }
                    val reference = latest.find { it.id == selectedAttempt }
                        ?: latest.firstOrNull { it.state == AttemptState.CONFIRMED }
                    renderProgress(station, code, all, latest, reference)
                    card("Attempt history") {
                        if (latest.isEmpty()) caption("Record an attempt to open its supporting evidence here.")
                        latest.forEachIndexed { index, attempt ->
                            val revisions = all.filter { it.id == attempt.id }.sortedBy { it.revision }
                            renderAttempt(station, code, attempt, revisions, index + 1)
                        }
                    }
                }
                place(button("Delete ${code}’s assessment records", color = amber) { confirmDeletion(code) })
            }
        }
        scroll.post { scroll.scrollTo(0, previousPosition) }
    }

    private fun LinearLayout.renderProgress(
        station: AssessmentStation, athlete: String, all: List<StationAttempt>,
        latest: List<StationAttempt>, reference: StationAttempt?
    ): Unit = with(ui) {
        if (reference == null) return
        val comparable = comparableSetup(station, reference.values)
        val matched = latest.filter {
            it.state == AttemptState.CONFIRMED && comparableSetup(station, it.values) == comparable
        }
        val result = bestResult(station, matched.mapNotNull { it.value })
        card("Comparable results") {
            val count = matched.size
            if (result != null) place(text("${display(result)} ${station.unit}", 32, lime, true), 8)
            caption("$count confirmed · ${reference.values["method"]} · ${reference.values["surface"]}")
            caption("Sport and protocol · ${reference.values["sport"]} · ${reference.values["protocol"]}")
            if (station.direction == Direction.NONE) return@card
            val goals = runCatching { store.goals(athlete, station.id) }.getOrElse {
                caption("Retest goals could not be loaded.", amber)
                return@card
            }
            val goal = goals.firstOrNull { goal ->
                all.any { it.id == goal.attempt && it.revision == goal.revision && comparableSetup(station, it.values) == comparable }
            }
            if (goal != null) {
                val baseline = all.first { it.id == goal.attempt && it.revision == goal.revision }
                val corrected = latest.firstOrNull { it.id == goal.attempt }?.revision != goal.revision
                val originalAttemptDates = all.filter { it.revision == 1 }.associate {
                    it.id to OffsetDateTime.parse(it.createdAt)
                }
                val started = OffsetDateTime.parse(goal.createdAt)
                val retests = matched.filter {
                    it.id != goal.attempt && it.values["day"].orEmpty() >= started.toLocalDate().toString() &&
                        originalAttemptDates[it.id]?.isAfter(started) == true
                }
                val achieved = retests.any {
                    val value = it.value ?: return@any false
                    if (station.direction == Direction.LOWER) value <= goal.target else value >= goal.target
                }
                val symbol = if (station.direction == Direction.LOWER) "≤" else "≥"
                val status = when {
                    corrected -> "Baseline revised · review goal"
                    achieved -> "Target met"
                    else -> "Retest pending"
                }
                copy("$symbol ${display(goal.target)} ${station.unit} · $status")
                val baselineText = baseline.value?.let(::display) ?: "—"
                caption("Baseline · $baselineText ${station.unit} · Retest by ${goal.due}")
                copy(goal.cue)
            }
            if (reference.state == AttemptState.CONFIRMED) place(button("Set retest target") {
                setGoal(station, reference)
            })
        }
    }

    private fun LinearLayout.renderAttempt(
        station: AssessmentStation, athlete: String, latest: StationAttempt,
        revisions: List<StationAttempt>, order: Int
    ): Unit = with(ui) {
        card(latest.value?.let { "${display(it)} ${station.unit}" } ?: "Attempt $order") {
            caption("${latest.state.label} · ${latest.values["day"]} · v${latest.revision}",
                if (latest.state == AttemptState.CONFIRMED) lime else amber)
            caption("${latest.values["assessor"]} · ${latest.values["method"]} · ${latest.values["sport"]}")
            latest.values["note"]?.takeIf { it.isNotBlank() }?.let { copy(it) }
            place(row(
                button("Review") { showRevisions(station, revisions) } to 1f,
                button("Correct") { entry(station, athlete, latest, latest) } to 1f,
                button("Compare", selectedAttempt == latest.id) {
                    selectedAttempt = latest.id
                    render(true)
                } to 1f
            ))
        }
    }

    private fun switchStation(index: Int) {
        stationIndex = index
        selectedAttempt = null
        render()
    }

    private fun selectAthlete(code: String) {
        athlete = code
        selectedAttempt = null
        render()
    }

    private fun chooseAthlete(queue: List<String>) {
        if (queue.isEmpty()) return addAthlete()
        AlertDialog.Builder(this).setTitle("Assessment queue")
            .setItems(queue.toTypedArray()) { _, index -> selectAthlete(queue[index]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun addAthlete(done: ((String) -> Unit)? = null) = ui.form(
        "Add to assessment queue",
        listOf(Field("code", "Athlete code", placeholder = "ATH-14"))
    ) { input ->
        val code = athleteCode(input["code"].orEmpty()) ?: return@form "Use 2–20 letters, digits or hyphens."
        runCatching {
            store.enqueue(code)
            selectAthlete(code)
            done?.invoke(code)
        }.exceptionOrNull()?.let { "The athlete code could not be saved. Try again." }
    }

    private fun entry(station: AssessmentStation, athlete: String, editing: StationAttempt?, reference: StationAttempt?) {
        fun previous(key: String, default: String = "") = reference?.values?.get(key).orEmpty().ifBlank { default }
        // Preserve the sport of a historical attempt after the owner changes their selection.
        val priorSport = previous("sport", editing?.values?.get("sport").orEmpty())
        val selectedSport = priorSport.ifBlank { sportChoices.first() }
        val choices = (sportChoices + selectedSport).associateWith { it }
        val fields = mutableListOf(
            Field("day", "Assessment date", editing?.values?.get("day") ?: LocalDate.now().toString(), date = true),
            Field("state", "Attempt status", editing?.state?.name ?: AttemptState.CONFIRMED.name,
                options = AttemptState.entries.associate { it.name to it.label }),
            Field("sport", "Sport", selectedSport, options = choices),
            Field("assessor", "Assessor code", previous("assessor"), placeholder = "COACH-4"),
            Field("protocol", "Protocol version", previous("protocol", "Training v1")),
            Field("surface", "Surface and setup", previous("surface")),
            Field("method", "Measurement method", previous("method", station.methods.first()), options = station.methods.associateWith { it }),
            Field("value", "Measured result · ${station.unit}", editing?.value?.let(::display).orEmpty(), number = true)
        )
        station.fields.forEach { field ->
            val value = if (editing != null || field.setup) previous(field.key) else ""
            fields.add(Field(field.key, field.label + if (field.required) "" else " · optional", value,
                options = field.choices.associateWith { it }, number = field.number))
        }
        fields.add(Field("note", "Evidence reference or note", editing?.values?.get("note").orEmpty(), multiline = true))
        if (editing != null) fields.add(Field("reason", "Reason for correction", multiline = true))
        ui.form(if (editing == null) "${station.title} · $athlete" else "Correct recorded attempt", fields) { form ->
            val values = form + ("athlete" to athlete)
            validateAttempt(station, values, editing != null)?.let { return@form it }
            runCatching { store.saveAttempt(station, values, editing) }.fold(
                onSuccess = {
                    render(true)
                    null
                },
                onFailure = { if (it is IllegalStateException) it.message ?: "Could not save." else "Could not save locally. Try again." }
            )
        }
    }

    private fun setGoal(station: AssessmentStation, reference: StationAttempt) = ui.form("Set retest target", listOf(
        Field("target", "Target · ${station.unit}", number = true),
        Field("due", "Retest by", LocalDate.now().plusDays(7).toString(), date = true),
        Field("cue", "Coach cue", multiline = true)
    )) { form ->
        val target = assessmentNumber(form["target"].orEmpty())
        if (target == null || !inRange(station, target)) return@form "Enter a target in ${station.unit}."
        val due = runCatching { LocalDate.parse(form["due"]) }.getOrNull()
        if (due == null || due < LocalDate.now()) return@form "Choose today or a later retest date."
        val cue = form["cue"].orEmpty()
        if (cue.isBlank()) return@form "Add a cue that the athlete can use."
        runCatching { store.saveGoal(station, reference, target, due.toString(), cue) }.fold(
            onSuccess = { render(true); null },
            onFailure = { "The goal could not be saved. Reopen the current baseline and retry." }
        )
    }

    private fun showRevisions(station: AssessmentStation, history: List<StationAttempt>) = with(ui) {
        val content = column().apply { setPadding(dp(18), dp(4), dp(18), dp(14)) }
        with(content) {
            history.forEach { attempt ->
                val details = attempt.values
                val original = details["value"].orEmpty()
                heading("v${attempt.revision} · ${if (original.isNotBlank()) "$original ${station.unit}" else attempt.state.label}")
                caption("${details["day"]} · ${attempt.state.label} · ${details["assessor"]}")
                val recorded = OffsetDateTime.parse(attempt.createdAt)
                caption("Recorded ${recorded.toLocalDate()} at ${recorded.toLocalTime().withNano(0)}")
                copy("${details["sport"]} · ${details["protocol"]} · ${details["surface"]} · ${details["method"]}")
                station.fields.forEach { field -> details[field.key]?.takeIf { it.isNotBlank() }?.let { caption("${field.label} · $it") } }
                details["note"]?.takeIf { it.isNotBlank() }?.let { copy(it) }
                details["reason"]?.takeIf { it.isNotBlank() }?.let { caption("Correction · $it", amber) }
            }
        }
        AlertDialog.Builder(this@AssessmentActivity).setTitle("Evidence and revisions")
            .setView(ScrollView(this@AssessmentActivity).apply {
                addView(content, ViewGroup.LayoutParams(-1, -2))
            }).setPositiveButton("Done", null).show()
    }

    private fun confirmDeletion(athlete: String) {
        AlertDialog.Builder(this).setTitle("Delete assessments for $athlete?")
            .setMessage("This removes all local attempts, revisions and targets for this athlete code from Assessment day.")
            .setNegativeButton("Keep", null)
            .setPositiveButton("Delete") { _, _ ->
                runCatching { store.removeAthlete(athlete) }.onSuccess {
                    this.athlete = null
                    render()
                }.onFailure {
                    AlertDialog.Builder(this).setMessage("Could not delete the local records. Try again.")
                        .setPositiveButton("Close", null).show()
                }
            }.show()
    }

    private fun display(value: Double): String = String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
}
