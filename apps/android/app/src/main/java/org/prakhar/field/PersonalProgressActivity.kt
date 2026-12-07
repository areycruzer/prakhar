package org.prakhar.field

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import org.prakhar.field.development.DevelopmentUi
import org.prakhar.field.development.cyan
import org.prakhar.field.sports.SportStore
import org.prakhar.field.sports.SportsActivity
import org.prakhar.field.sports.format
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.math.abs

/** Personal history is rebuilt from current records. Corrections and deletions can't leave stale scores. */
class PersonalProgressActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val ui by lazy { DevelopmentUi(this) }
    private val dates = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())
    private var entries = emptyList<TrainingRecord>()
    private var active: String? = null
    private var metric: String? = null
    private var days = 0
    private var shown = 8
    private var generation = 0
    private var unavailable = 0
    private lateinit var owner: PersonalProfile

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        active = state?.getString("record")
        metric = state?.getString("metric")
        days = state?.getInt("days") ?: 0
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("record", active)
        outState.putString("metric", metric)
        outState.putInt("days", days)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        owner = PersonalProfile.load(this) ?: return finish()
        val token = ++generation
        setContentView(ui.text("   Reading local history…", 16).apply { setBackgroundColor(ink) })
        val person = owner
        worker.execute {
            val result = runCatching { readHistory(person) }
            runOnUiThread {
                if (isDestroyed || isFinishing || token != generation) return@runOnUiThread
                result.onSuccess { (rows, missed) ->
                    entries = rows
                    unavailable = missed
                    render()
                }.onFailure {
                    setContentView(ui.button("Couldn’t load progress · Back") { finish() })
                }
            }
        }
    }

    private fun readHistory(person: PersonalProfile): Pair<List<TrainingRecord>, Int> {
        val list = mutableListOf<TrainingRecord>()
        val archive = ReviewArchive(applicationContext)
        var skipped = 0
        val allowed = availableDrills(person.sportIds)
        archive.list().filter { it.profileId == person.id && it.sport in allowed }
            .distinctBy { it.takeId }.forEach { row ->
                val stats = row.stats ?: runCatching {
                    ReviewStats.compute(archive.load(row, referenceOnly = true).samples, row.sport)
                }.getOrNull()
                if (stats == null) { skipped++; return@forEach }
                val measures = stats.metrics.map { m ->
                    Reading(m.name, m.value, m.unit, "${(m.coverage * 100).roundToInt()}% visible")
                }
                val shape = stats.aspect
                val view = if (shape > 1) "landscape" else "portrait"
                val seconds = format(stats.elapsed / 1000.0)
                list += TrainingRecord(row.id, row.timestamp, "motion/${row.sport}", motionDrills[row.sport].name,
                    row.setup, row.source, "$view · ${format(shape.toDouble())}", measures,
                    "$seconds s · ${stats.count} samples · $view", true)
            }
        SportStore(applicationContext).use { store ->
            val selected = person.disciplines.associateBy { it.id }
            store.sessionsForProfile(person.id).forEach { session ->
                val sport = selected[session.sport] ?: return@forEach
                val rows = store.observations(session.id).map { it.values }
                val result = sport.result(rows)
                val same = rows.map(sport.baselineCondition).distinct().singleOrNull()
                list += TrainingRecord(session.id.toString(), session.created, sport.id, sport.name, session.setup,
                    "Session", same, sportReadings(sport, rows), "${session.title} · ${result.label} ${result.value} · ${result.detail}", false)
            }
        }
        return list.sortedByDescending { it.time } to skipped
    }

    private fun open(record: TrainingRecord) {
        startActivity(if (record.review) Intent(this, MainActivity::class.java).putExtra("personal_review_id", record.key)
            else Intent(this, SportsActivity::class.java).putExtra("sport_id", record.drill)
                .putExtra("personal_session_id", record.key.toLong()))
    }

    private fun select(title: String, labels: List<String>, pick: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setItems(labels.toTypedArray()) { _, i -> pick(i); render() }.show()
    }

    private fun display(value: Double, unit: String) = when (unit) {
        "°", "°/s" -> value.roundToInt().toString()
        else -> format(value)
    }

    private fun render(): Unit = with(ui) {
        val records = entries.filter { days == 0 || it.time >= System.currentTimeMillis() - days * 86_400_000L }
        val selected = records.find { it.key == active } ?: records.firstOrNull { it.readings.isNotEmpty() } ?: records.firstOrNull()
        active = selected?.key
        val body = column().apply {
            setPadding(dp(18), dp(12), dp(18), dp(30))
            place(row(text("My progress", 25, bold = true) to 3f, button("Back") { finish() } to 1f), 0)
            caption(owner.name + owner.goal.takeIf { it.isNotBlank() }?.let { "   /   $it" }.orEmpty(), cyan)
            place(row(*listOf(7,30,0).map { n ->
                button(if (n == 0) "All time" else "$n days", days == n) { days = n; shown = 8; render() } to 1f
            }.toTypedArray()), 16)
            val sessions = records.count { !it.review }
            val reviews = records.size - sessions
            caption("$sessions sport session${if (sessions == 1) "" else "s"}   ·   $reviews movement review${if (reviews == 1) "" else "s"}", lime)
            if (unavailable > 0) caption("$unavailable saved reviews could not be read.")
            if (selected == null) {
                card(if (entries.isEmpty()) "Build your baseline" else "No activity in this period") {
                    copy("Save a review or a sport session with “Add to my progress” selected. Repeat the same drill and setup to see change.")
                    place(button("Open Gati Lab", true) { startActivity(Intent(context, MainActivity::class.java)) })
                    place(button("Log a sport session") { startActivity(Intent(context, SportsActivity::class.java)) })
                }
            } else {
                fun label(r: TrainingRecord) = "${r.label} · ${r.source} · ${r.setup.ifBlank { "No setup" }}"
                val groups = records.distinctBy { listOf(it.drill, it.setup.trim().lowercase(), it.source, it.conditions) }
                place(button("${label(selected)}   ▾") {
                    select("Drill and setup", groups.map { label(it) + it.conditions?.takeIf(String::isNotBlank)?.let { s -> " · $s" }.orEmpty() }) {
                        active = groups[it].key; metric = null
                    }
                })
                val reading = selected.readings.find { it.name == metric } ?: selected.readings.firstOrNull()
                if (reading != null) {
                    metric = reading.name
                    place(button("${reading.name}   ▾") {
                        select("Measurement", selected.readings.map { it.name }) { metric = selected.readings[it].name }
                    })
                    val points = comparable(records, selected, reading)
                    val last = points.last().second
                    card("") {
                        place(text("${display(last.value,last.unit)}${last.unit}", 34, lime, true), 0)
                        caption("Latest · ${dates.format(Date(points.last().first.time))}" +
                            last.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty())
                        if (points.size > 1) {
                            val first = points.first().second
                            val delta = last.value - first.value
                            val change = when {
                                last.unit.startsWith("°") && abs(delta) < 1 -> "Under 1${last.unit} change"
                                else -> (if (delta > 0) "+" else "") + display(delta,last.unit) + if (last.unit == "%") " pp" else last.unit
                            }
                            place(text("$change since first · ${points.size} matched records", 16, cyan, true))
                            val values = points.map { it.second.value }
                            val ceiling = when (last.unit) {
                                "°" -> 180.0
                                "%" -> 100.0
                                else -> values.max().coerceAtLeast(1.0)
                            }
                            val chart = TrendLine(values, ceiling)
                            chart.contentDescription = points.joinToString { "${dates.format(Date(it.first.time))} ${format(it.second.value)}${last.unit}" }
                            addView(chart, LinearLayout.LayoutParams(-1, dp(100)))
                            caption("First ${display(first.value,last.unit)}${first.unit}   ·   Range ${display(values.min(),last.unit)}–${display(values.max(),last.unit)}${last.unit}")
                            caption("Scale 0–${display(ceiling,last.unit)}${last.unit} · One point per record in save order. Small changes may be measurement noise.")
                        } else caption(when {
                            selected.setup.isBlank() -> "No setup tag. Add one on your next two recordings to compare them."
                            selected.conditions == null -> "Mixed conditions. Keep one setup and protocol per session."
                            else -> "Baseline saved. Repeat this drill with the same setup and source to see a trend."
                        })
                        if (selected.review) caption("Camera-plane estimates · ${selected.conditions}. A larger angle isn’t necessarily better.")
                        else selected.conditions?.takeIf(String::isNotBlank)?.let { caption("Protocol · $it") }
                    }
                } else caption("This record has no comparable measurement. Open it to review the evidence.")
                heading("History")
                caption("Open a record to inspect it, or select Trend to compare its setup.")
                records.take(shown).forEach { r ->
                    card("${r.label} · ${r.source}") {
                        caption(dates.format(Date(r.time)) + r.setup.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty(), cyan)
                        copy(r.description)
                        val matched = reading?.let { m -> r.readings.find { it.name == m.name && it.unit == m.unit } }
                        if (matched != null && r.matches(selected)) caption("${matched.name}   ${display(matched.value,matched.unit)}${matched.unit}  ${matched.note}", lime)
                        place(row(button("Open") { open(r) } to 1f, button("Trend", r.key == active) {
                            active = r.key; render()
                        } to 1f))
                    }
                }
                if (shown < records.size) place(button("Show more") { shown += 8; render() })
            }
            caption("Only your linked records in selected sports appear here. Demo sessions and unassigned records stay separate.")
        }
        setContentView(ScrollView(this@PersonalProgressActivity).apply { setBackgroundColor(ink); addView(body) })
    }

    private inner class TrendLine(val values: List<Double>, val high: Double) : View(this@PersonalProgressActivity) {
        private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val pad = ui.dp(10).toFloat()
            val spread = high
            brush.color = soft
            brush.alpha = 60
            for (i in 0..2) {
                val y = pad + (height - 2 * pad) * i / 2
                canvas.drawLine(pad, y, width-pad, y, brush)
            }
            var px = 0f
            var py = 0f
            brush.strokeWidth = ui.dp(2).toFloat()
            values.forEachIndexed { i, v ->
                val x = pad + (width - 2 * pad) * i / values.lastIndex
                val y = if (spread == 0.0) height / 2f else pad + (height - 2 * pad) * ((high - v) / spread).toFloat()
                brush.color = cyan
                if (i > 0) canvas.drawLine(px, py, x, y, brush)
                brush.color = lime
                canvas.drawCircle(x, y, ui.dp(4).toFloat(), brush)
                px = x; py = y
            }
        }
    }

    override fun onDestroy() { generation++; worker.shutdownNow(); super.onDestroy() }
}
