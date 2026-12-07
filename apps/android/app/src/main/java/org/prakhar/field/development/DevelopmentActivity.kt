package org.prakhar.field.development

import android.app.AlertDialog
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import org.prakhar.field.ink
import org.prakhar.field.lime
import org.prakhar.field.soft
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

class DevelopmentActivity : ComponentActivity() {
    private enum class Page(val label: String) { TIMELINE("Timeline"), SAMARTH("Samarth"), COVERAGE("Coverage") }

    private val ui by lazy { DevelopmentUi(this) }
    private val store by lazy { DevelopmentStore(this) }
    private var page = Page.TIMELINE
    private var athlete: String? = null
    private var example = false
    private var hindi = false
    private var tts: TextToSpeech? = null
    private var speechReady = false
    private var pendingEvidence: EvidenceDraft? = null
    private lateinit var scroll: ScrollView
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        example = savedInstanceState?.getBoolean("examples") ?: false
        hindi = savedInstanceState?.getBoolean("hindi") ?: false
        athlete = savedInstanceState?.getString("athlete")
        page = savedInstanceState?.getString("page")?.let(Page::valueOf)
            ?: if (intent.getBooleanExtra(EXTRA_SAMARTH, false)) Page.SAMARTH else Page.TIMELINE
        if (savedInstanceState?.getBoolean("evidenceUsed") != true) {
            val ref = intent.getStringExtra(EXTRA_EVIDENCE_REF)?.trim()?.take(500)
            val candidate = intent.getDoubleExtra(EXTRA_VALUE, Double.NaN).takeIf { it.isFinite() && it >= 0 }
            if (!ref.isNullOrEmpty()) {
                pendingEvidence = EvidenceDraft(ref, intent.getStringExtra(EXTRA_METRIC)?.take(100).orEmpty(),
                    candidate?.let { BigDecimal.valueOf(it).setScale(6, RoundingMode.HALF_UP).plain() }.orEmpty(),
                    intent.getStringExtra(EXTRA_UNIT)?.take(60).orEmpty())
            }
        }
        root = ui.column().apply { setBackgroundColor(ink) }
        setContentView(root)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("examples", example)
        outState.putBoolean("hindi", hindi)
        outState.putString("athlete", athlete)
        outState.putString("page", page.name)
        outState.putBoolean("evidenceUsed", pendingEvidence == null)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        tts?.stop()
        super.onStop()
    }

    override fun onDestroy() {
        tts?.shutdown()
        store.close()
        super.onDestroy()
    }

    private fun render(keepPosition: Boolean = false): Unit = with(ui) {
        val offset = if (keepPosition && ::scroll.isInitialized) scroll.scrollY else 0
        root.removeAllViews()
        val top = column().apply {
            setPadding(dp(16), dp(4), dp(16), dp(10))
            place(row(text("PRAKHAR   /   DEVELOPMENT", 13, lime, true) to 3f,
                button("Back") { finish() } to 1f), 0)
            place(row(*Page.entries.map { candidate ->
                button(candidate.label, page == candidate) { page = candidate; render() } to 1f
            }.toTypedArray()), 6)
        }
        root.addView(top, LinearLayout.LayoutParams(-1, -2))
        val body = column().apply { setPadding(dp(16), dp(2), dp(16), dp(25)) }
        scroll = ScrollView(this@DevelopmentActivity).apply {
            isFillViewport = true
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        with(body) {
            val loaded = runCatching { store.athletes(example) }
            val people = loaded.getOrNull()
            if (people == null) {
                android.util.Log.w("PrakharDevelopment", "Local records unavailable (${loaded.exceptionOrNull()?.javaClass?.simpleName})")
                card("Local records unavailable") {
                    copy("Unlock the device and try opening the records again.")
                    place(button("Retry") { render() })
                }
            } else {
                caption(if (example) "FICTIONAL DEMONSTRATION" else "LOCAL ATHLETE RECORDS", if (example) amber else cyan)
                if (!example && pendingEvidence != null) caption("Archived motion evidence is ready to link. Verify the proposed value and conditions.", amber)
                place(row(
                    button("Local", selected = !example) { selectSource(false) } to 1f,
                    button("Examples", selected = example) { loadExamples() } to 1f
                ), 7)
                if (page == Page.COVERAGE) coverage(people.map { store.stream(it.first) })
                else {
                    if (people.none { it.first == athlete }) {
                        athlete = if (example && page == Page.SAMARTH) "sample-noor" else people.firstOrNull()?.first
                    }
                    val selected = athlete
                    if (selected == null) {
                        heading(if (page == Page.SAMARTH) "Samarth" else "Athlete development")
                        copy("Create an athlete alias to start a local record.")
                        place(button("Create athlete", true) { profile(null) })
                    } else {
                        val stream = store.stream(selected)
                        place(row(button(stream.profile!!["alias"] + " ▾") { selectAthlete(people) } to 2f,
                            button(if (example) "Reset examples" else "Add athlete") {
                                if (example) resetExamples() else profile(null)
                            } to 1f))
                        if (page == Page.TIMELINE) timeline(stream) else samarth(stream)
                    }
                }
            }
        }
        if (offset > 0) scroll.post { scroll.scrollTo(0, offset) }
    }

    private fun selectSource(examples: Boolean) {
        if (example != examples) athlete = null
        example = examples
        render()
    }

    private fun loadExamples() {
        runCatching { if (store.athletes(true).isEmpty()) store.restoreExamples() }
            .onSuccess { selectSource(true) }
            .onFailure { notifyFailure(it) }
    }

    private fun resetExamples() {
        AlertDialog.Builder(this).setTitle("Reset example records?")
            .setMessage("This restores the two fictional athlete records.")
            .setPositiveButton("Reset") { _, _ ->
                runCatching { store.restoreExamples() }.onSuccess { render() }.onFailure { notifyFailure(it) }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun selectAthlete(people: List<Pair<String, String>>) {
        AlertDialog.Builder(this).setTitle("Choose athlete").setItems(people.map { it.second }.toTypedArray()) { _, which ->
            athlete = people[which].first
            render()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun LinearLayout.timeline(stream: AthleteStream) = with(ui) {
        val person = stream.profile!!
        heading(person["alias"])
        caption("${person["sport"]}  ·  ${person["coach"]}")
        place(row(button("Log measurement", true) { measurement(stream) } to 1.2f,
            button("Profile & consent") { settings(stream) } to 1f))
        stream.comparison?.let { case ->
            val unit = case.baseline?.original?.get("unit").orEmpty()
            val reached = when (case.reached) {
                true -> "Goal reached"
                false -> "Goal open"
                null -> "Matched retest pending"
            }
            card("Baseline and retest") {
                copy(case.baseline?.original?.get("metric") ?: "Baseline requires review")
                place(row(
                    metric("Baseline", case.baseline?.value?.plain(), unit) to 1f,
                    metric("Retest", case.retest?.value?.plain(), unit) to 1f,
                    metric("Target", case.goal["target"], unit) to 1f,
                ))
                val baseline = case.baseline
                if (baseline != null) {
                    val matched = stream.readings.filter { reading ->
                        reading.original["date"] >= baseline.original["date"] &&
                            reading.original.revision >= baseline.original.revision &&
                            comparable(baseline.original, reading.original)
                    }.sortedWith(compareBy({ it.original["date"] }, { it.original.revision }))
                    if (matched.count { it.value != null } >= 2) {
                        val chart = DevelopmentChart(this@DevelopmentActivity, matched.map { it.value?.toDouble() },
                            case.goal["target"].toDouble(), unit)
                        addView(chart, LinearLayout.LayoutParams(-1, dp(116)).apply { topMargin = dp(14) })
                    }
                }
                caption("$reached  ·  Due ${case.goal["due"]}", if (case.reached == true) lime else amber)
                copy(case.goal["intervention"])
                caption("Owner ${case.goal["owner"]}")
                val exposure = stream.events.filter { it.kind == Kind.EXPOSURE && it["goal"] == case.goal.id }
                exposure.takeLast(3).reversed().forEach { entry ->
                    val actual = entry["actual"].ifBlank { "—" }
                    caption("${entry["date"]}  ·  ${entry["status"]}  ·  $actual / ${entry["planned"]} min")
                    if (entry["note"].isNotBlank()) caption(entry["note"])
                }
                place(row(button("Log training") { exposure(stream) } to 1f,
                    button("Log matched retest") { measurement(stream, case.baseline?.original) } to 1.3f))
                val cue = approvedCues.firstOrNull { it.id == case.goal["cue"] }
                if (cue != null) {
                    val cueValue = cueText(case, cue, hindi)
                    caption("APPROVED CUE  ·  ${cue.title}", cyan)
                    copy(cueValue)
                    place(row(button(if (hindi) "हिन्दी · English" else "English · हिन्दी") {
                        tts?.stop()
                        hindi = !hindi
                        render(true)
                    } to 1f, button(if (hindi) "सुनें" else "Listen") { speak(cueValue) } to 1f))
                }
            }
        } ?: card("Set a goal") {
            copy("Log a baseline, then pick it below to set a measurable target and a retest date.")
        }
        heading("Measurement timeline")
        if (stream.readings.isEmpty()) caption("Saved readings and corrections appear here.")
        for (entry in stream.readings.asReversed()) {
            val reading = entry.original
            card(reading["metric"]) {
                val score = entry.value?.plain()?.let { "$it ${reading["unit"]}" } ?: "Unresolved"
                place(text(score, 30, if (entry.usable) lime else amber, true))
                val origin = when {
                    stream.example -> "Example"
                    reading["archive"].isNotBlank() -> "Coach-entered from motion review"
                    else -> "Manual"
                }
                caption("${reading["date"]}  ·  ${reading["author"]}  ·  $origin")
                copy(reading["protocol"])
                caption("Evidence ${reading["source"]}")
                if (reading["archive"].isNotBlank() && reading["archive"] != reading["source"]) {
                    caption("Archive reference ${reading["archive"]}")
                }
                if (reading["notes"].isNotBlank()) caption(reading["notes"])
                val revisions = stream.events.filter { it.kind == Kind.REVIEW && it["measurement"] == reading.id }
                if (revisions.isNotEmpty()) {
                    caption("Original ${reading["value"]} ${reading["unit"]}  ·  Revision ${reading.revision}", cyan)
                    for (revision in revisions) {
                        val value = revision["value"].ifBlank { "withheld" }
                        caption("${revision["decision"]} · $value · ${revision["author"]} · r${revision.revision}")
                        caption(revision["reason"])
                    }
                }
                place(row(button("Review result") { review(stream, entry) } to 1f,
                    button("Use as baseline") { goal(stream, reading) }.apply {
                        isEnabled = entry.usable
                        alpha = if (entry.usable) 1f else 0.45f
                    } to 1f))
            }
        }
        card("Competition history") {
            val meets = stream.events.filter { it.kind == Kind.COMPETITION }
            if (meets.isEmpty()) caption("Meet results are kept separately from training readings.")
            meets.asReversed().forEach { meet ->
                copy("${meet["event"]}  ·  ${meet["result"]}")
                caption("${meet["date"]}  ·  ${meet["status"]}  ·  ${meet["source"]}")
            }
            place(button("Add competition result") { competition(stream) })
        }
    }

    private fun metric(label: String, value: String?, unit: String): View = with(ui) {
        column().apply {
            background = panel(ink, 14)
            setPadding(dp(8), dp(8), dp(7), dp(8))
            place(text(label, 12, soft, true), 0)
            place(text(value ?: "—", 26, lime, true), 3)
            if (value != null && unit.isNotBlank()) place(text(unit, 12, soft), 0)
        }
    }

    private fun LinearLayout.samarth(stream: AthleteStream) = with(ui) {
        heading("Adaptive training")
        caption("${stream.profile!!["alias"]}  ·  Athlete and specialist agree the setup", cyan)
        place(row(button("Add setup", true) { setup(stream) } to 1f,
            button("Request access") { request(stream) } to 1f))
        for (entry in stream.setups.asReversed()) card(entry["task"]) {
            copy(entry["supports"])
            caption("Camera  ${entry["view"]}")
            caption("Review  ${entry["joints"]}")
            caption("Confirmed by  ${entry["approval"]}")
            place(button("Log adaptive result") { measurement(stream, setupId = entry.id) })
        }
        if (stream.setups.isEmpty()) caption("Use a seated, wheelchair or custom setup with the joints the athlete wants to review.")
        heading("Access follow-up")
        if (stream.requests.isEmpty()) caption("Record an access barrier and assign a follow-up owner.")
        for (ticket in stream.requests.asReversed()) card(accessName(ticket.status)) {
            copy(ticket.initial["need"])
            caption("Owner ${ticket.initial["owner"]}  ·  Due ${ticket.initial["due"]}", cyan)
            for (step in ticket.steps) {
                copy(accessName(step.kind) + "  ·  " + step["date"])
                caption(step["note"] + "  ·  " + step["owner"])
            }
            ticket.next?.let { next -> place(button(actionName(next), true) { advance(stream, ticket, next) }) }
        }
    }

    private fun LinearLayout.coverage(streams: List<AthleteStream>) = with(ui) {
        heading("Programme coverage")
        caption("Records on this phone  ·  Last calculation just now", cyan)
        val planned = streams.mapNotNull { it.comparison }
        val matched = planned.filter { it.reached != null }
        val openCases = streams.flatMap { it.requests }.count { it.next != null }
        place(row(metric("Roster", streams.size.toString(), "athletes") to 1f,
            metric("Retests", matched.size.toString(), "of ${planned.size} goals") to 1f,
            metric("Open access", openCases.toString(), "cases") to 1f))
        card("Training conditions") {
            val exposure = streams.flatMap { it.events.filter { e -> e.kind == Kind.EXPOSURE } }
            val actual = exposure.mapNotNull { it["actual"].toBigDecimalOrNull() }
            copy(if (actual.isEmpty()) "No delivered minutes entered." else "${actual.reduce { a, b -> a + b }.plain()} minutes delivered")
            caption("${exposure.count { it["status"] == "Access blocked" }} access-blocked sessions  ·  ${planned.size - matched.size} retests pending")
            if (matched.size >= 5) caption("${matched.count { it.reached == true }} of ${matched.size} matched retests met their goal.")
            else caption("Goal attainment is hidden for groups with fewer than five matched retests.")
        }
        heading("Coach follow-up")
        for (stream in streams) card(stream.profile!!["alias"] + "  ·  " + stream.profile["sport"]) {
            val case = stream.comparison
            caption("Coach ${stream.profile["coach"]}")
            copy(when (case?.reached) {
                true -> "Goal reached at the last matched retest."
                false -> "Review conditions before changing the plan."
                null -> if (case == null) "Set a baseline and goal before scheduling a retest." else "A matched retest is pending."
            })
            if (case != null) caption("Due ${case.goal["due"]}  ·  Owner ${case.goal["owner"]}")
            stream.events.filter { it.kind == Kind.REFERRAL }.takeLast(2).reversed().forEach {
                caption("${it["owner"]}  ·  ${it["due"]}  ·  ${it["reason"]}")
            }
            place(button("Assign follow-up") { referral(stream) })
        }
        if (streams.isEmpty()) caption("Add an athlete in Timeline to start an offline record.")
    }

    private fun settings(stream: AthleteStream) = with(ui) {
        val authority = stream.authority
        val body = column().apply {
            setPadding(dp(16), dp(3), dp(16), dp(16))
            caption("Local record  ·  ${stream.events.size} entries")
            if (authority == null) copy("Permissions have not been entered.")
            else {
                caption("Confirmed by ${authority["owner"]}")
                listOf("capture", "review", "sharing", "research").forEach { scope ->
                    caption("${scope.replaceFirstChar(Char::uppercase)}  ·  ${authority[scope]}")
                }
            }
        }
        AlertDialog.Builder(this@DevelopmentActivity).setTitle("Profile and consent").setView(body)
            .setPositiveButton("Permissions") { _, _ -> authority(stream) }
            .setNeutralButton(if (stream.example) "Edit alias" else "Delete profile") { _, _ ->
                if (stream.example) profile(stream) else delete(stream)
            }.setNegativeButton("Close", null).show()
    }

    private fun delete(stream: AthleteStream) {
        val current = stream.profile!!
        AlertDialog.Builder(this).setTitle("Delete ${current["alias"]}?")
            .setMessage("This removes this athlete’s measurements, plans, permissions and access records from the device.")
            .setPositiveButton("Delete") { _, _ ->
                runCatching { store.delete(current.athlete, stream.revision) }
                    .onSuccess { athlete = null; render() }.onFailure { notifyFailure(it) }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun speak(message: String) {
        val language = if (hindi) "hi" else "en"
        val engine = tts
        if (engine == null) {
            tts = TextToSpeech(this) { result ->
                // Post even when the service reports failure synchronously.
                root.post {
                    speechReady = result == TextToSpeech.SUCCESS
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        if (speechReady && language == (if (hindi) "hi" else "en")) speakOffline(message, language)
                        else if (!speechReady) toast("Speech unavailable. Read the cue above.")
                    }
                }
            }
        } else if (speechReady) speakOffline(message, language)
        else toast("Speech unavailable. Read the cue above.")
    }

    private fun speakOffline(message: String, language: String) {
        if (isFinishing || isDestroyed) return
        val engine = tts ?: return
        val voice = engine.voices.orEmpty().firstOrNull {
            !it.isNetworkConnectionRequired && it.locale.language == language &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }
        if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
            toast("No offline ${Locale.forLanguageTag(language).displayLanguage} voice installed. Read the cue above.")
            return
        }
        if (engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString()) != TextToSpeech.SUCCESS) {
            toast("Speech unavailable. Read the cue above.")
        }
    }

    private fun notifyFailure(failure: Throwable) {
        toast(message(failure))
    }

    private fun message(failure: Throwable): String =
        if (failure is IllegalArgumentException) failure.message ?: "Check the entries."
        else "The local record could not be saved. Reopen the screen and try again."

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_LONG).show()

    private fun edit(
        stream: AthleteStream,
        kind: Kind,
        title: String,
        fields: List<Field>,
        fixed: Map<String, String> = emptyMap(),
        saved: () -> Unit = {},
    ) = ui.form(title, fields) { values ->
        try {
            store.save(stream.profile!!.athlete, stream.revision, kind, values + fixed)
            saved()
            render(true)
            null
        } catch (failure: Exception) {
            message(failure)
        }
    }

    private fun profile(stream: AthleteStream?) {
        val p = stream?.profile
        val fields = listOf(
            Field("alias", "Athlete alias", p?.get("alias").orEmpty()),
            Field("sport", "Sport", p?.get("sport").orEmpty(), options = choices(*disciplines)),
            Field("coach", "Coach or follow-up owner", p?.get("coach").orEmpty()),
        )
        if (stream != null) edit(stream, Kind.PROFILE, "Edit profile", fields)
        else ui.form("Create a local athlete", fields) { values ->
            try {
                athlete = store.create(values).athlete
                render(true)
                null
            } catch (failure: Exception) {
                message(failure)
            }
        }
    }

    private fun authority(stream: AthleteStream) = edit(stream, Kind.AUTHORITY, "Record permissions", buildList {
        add(Field("owner", "Athlete or guardian who confirmed"))
        for (scope in listOf("capture", "review", "sharing", "research")) {
            add(Field(scope, scope.replaceFirstChar(Char::uppercase), stream.authority?.get(scope).orEmpty(),
                options = choices("Withheld", "Allowed")))
        }
    })

    private fun measurement(stream: AthleteStream, prior: Event? = null, setupId: String = "") {
        val archive = pendingEvidence?.takeIf { !stream.example && prior == null && setupId.isEmpty() }
        val title = when {
            archive != null -> "Review and link motion evidence"
            prior != null -> "Log a matched retest"
            else -> "Log measurement"
        }
        edit(stream, Kind.MEASUREMENT, title, listOf(
            date("date", "Assessment date"),
            Field("metric", "Metric", archive?.metric ?: prior?.get("metric").orEmpty(), placeholder = "On-time returns"),
            Field("value", if (archive == null) "Measured value" else "Verify proposed estimate",
                archive?.value.orEmpty(), number = true),
            Field("unit", "Unit and denominator", archive?.unit ?: prior?.get("unit").orEmpty(), placeholder = "of 10"),
            Field("direction", "Goal direction", prior?.get("direction").orEmpty(),
                options = choices("Higher is better", "Lower is better")),
            Field("protocol", "Conditions and protocol", prior?.get("protocol").orEmpty(),
                placeholder = "Six corners · fixed feeds · marked base", multiline = true),
            Field("setup", "Adaptive setup", setupId.ifBlank { prior?.get("setup").orEmpty() },
                options = mapOf("" to "Standard or externally recorded") + stream.setups.associate { it.id to it["task"] }),
            Field("source", "Evidence reference", archive?.ref.orEmpty(), placeholder = "Manual trial sheet or local clip label"),
            Field("author", "Assessor", stream.profile!!["coach"]),
            Field("notes", "Session notes", multiline = true),
        ), fixed = if (archive == null) emptyMap() else mapOf("archive" to archive.ref),
            saved = { if (archive != null) pendingEvidence = null })
    }

    private fun review(stream: AthleteStream, reading: Reading) = edit(stream, Kind.REVIEW, "Review ${reading.original["metric"]}",
        listOf(
            Field("decision", "Decision", options = choices("Corrected", "Confirmed", "Unresolved")),
            Field("value", "Accepted value", (reading.value?.plain() ?: reading.original["value"]), number = true),
            Field("author", "Reviewer", stream.profile!!["coach"]),
            Field("reason", "Evidence and reason", multiline = true),
        ), mapOf("measurement" to reading.original.id))

    private fun goal(stream: AthleteStream, reading: Event) = edit(stream, Kind.GOAL, "Set goal for ${reading["metric"]}",
        listOf(
            Field("target", "Target · ${reading["unit"]}", number = true),
            date("due", "Retest date", LocalDate.now().plusDays(7)),
            Field("owner", "Coach or follow-up owner", stream.profile!!["coach"]),
            Field("intervention", "Planned intervention", multiline = true),
            Field("cue", "Approved cue", options = approvedCues.associate { it.id to it.title }),
        ), mapOf("baseline" to reading.id))

    private fun exposure(stream: AthleteStream) = edit(stream, Kind.EXPOSURE, "Log training exposure",
        listOf(
            date("date", "Training date"),
            Field("status", "Outcome", options = choices("Delivered", "Shortened", "Absent", "Access blocked")),
            Field("planned", "Planned minutes", number = true),
            Field("actual", "Actual minutes · leave blank when missed", number = true),
            Field("note", "Condition or note", multiline = true),
        ), mapOf("goal" to stream.goal!!.id))

    private fun competition(stream: AthleteStream) = edit(stream, Kind.COMPETITION, "Log competition result", listOf(
        date("date", "Meet date"), Field("event", "Competition and round"),
        Field("result", "Result as recorded"), Field("source", "Result sheet or source"),
        Field("status", "Verification", options = choices("Unverified", "Verified", "Withdrawn", "Disqualified")),
    ))

    private fun setup(stream: AthleteStream) = edit(stream, Kind.SETUP, "Approve adaptive setup", listOf(
        Field("task", "Adaptive task", placeholder = "Seated arm review"),
        Field("supports", "Equipment, position and access", multiline = true),
        Field("view", "Camera view and allowed range", multiline = true),
        Field("joints", "Visible joints to review"),
        Field("approval", "Athlete and specialist who agreed"),
    ))

    private fun request(stream: AthleteStream) = edit(stream, Kind.REQUEST, "Request access support", listOf(
        Field("need", "Access requirement", multiline = true), Field("owner", "Accountable owner"),
        date("due", "Due date", LocalDate.now().plusDays(7)),
    ))

    private fun advance(stream: AthleteStream, ticket: AccessCase, next: Kind) = edit(stream, next, actionName(next),
        listOf(
            date("date", "Date"),
            Field("owner", if (next == Kind.CONFIRM) "Athlete who confirmed" else "Recorded by",
                if (next == Kind.CONFIRM) "" else ticket.initial["owner"]),
            Field("note", "What happened", multiline = true),
        ), mapOf("request" to ticket.initial.id))

    private fun referral(stream: AthleteStream) = edit(stream, Kind.REFERRAL, "Assign follow-up", listOf(
        Field("owner", "Responsible reviewer", stream.profile!!["coach"]),
        date("due", "Follow-up date", LocalDate.now().plusDays(7)),
        Field("reason", "Evidence to review or resource to arrange", multiline = true),
    ))

    private fun date(key: String, label: String, day: LocalDate = LocalDate.now()) =
        Field(key, label, day.toString(), date = true)

    private data class EvidenceDraft(val ref: String, val metric: String, val value: String, val unit: String)

    companion object {
        const val EXTRA_EVIDENCE_REF = "evidence_ref"
        const val EXTRA_METRIC = "metric"
        const val EXTRA_VALUE = "value"
        const val EXTRA_UNIT = "unit"
        const val EXTRA_SAMARTH = "org.prakhar.field.development.SAMARTH"
        private val disciplines = arrayOf("Badminton", "Athletics", "Cricket", "Football", "Hockey", "Swimming",
            "Volleyball", "Gymnastics", "Table tennis", "Basketball", "Kabaddi", "Handball", "Wrestling", "Boxing",
            "Judo", "Archery", "Para athletics")
        private fun accessName(kind: Kind): String = when (kind) {
            Kind.REQUEST -> "Access requested"
            Kind.OFFER -> "Alternative offered"
            Kind.DELIVER -> "Session delivered"
            Kind.CONFIRM -> "Athlete confirmed access"
            else -> error("Invalid access state")
        }
        private fun actionName(kind: Kind): String = when (kind) {
            Kind.OFFER -> "Offer alternative"
            Kind.DELIVER -> "Record delivery"
            Kind.CONFIRM -> "Confirm with athlete"
            else -> error("Invalid access action")
        }
    }
}
