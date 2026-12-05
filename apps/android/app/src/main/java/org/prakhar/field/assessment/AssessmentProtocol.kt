package org.prakhar.field.assessment

import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

internal enum class Direction { LOWER, HIGHER, NONE }

internal enum class AttemptState(val label: String, val observed: Boolean) {
    CONFIRMED("Confirmed", true), REVIEW("Needs review", true), INCOMPLETE("Incomplete", true),
    INVALID("Invalid", true), ABSENT("Absent", false), DECLINED("Declined", false),
    INACCESSIBLE("Inaccessible", false), UNAVAILABLE("Unavailable", false)
}

internal data class StationField(
    val key: String,
    val label: String,
    val setup: Boolean = false,
    val choices: List<String> = emptyList(),
    val number: Boolean = false,
    val required: Boolean = true
)

internal data class AssessmentStation(
    val id: String,
    val title: String,
    val unit: String,
    val methods: List<String>,
    val guide: String,
    val direction: Direction,
    val maximum: Double,
    val fields: List<StationField>,
    val whole: Boolean = false
)

private val timers = listOf("Stopwatch", "Electronic timing")
private val sides = listOf("Left", "Right")

internal val assessmentStations = listOf(
    AssessmentStation("jump", "Standing broad jump", "cm", listOf("Tape"),
        "Observe the takeoff line. Measure to the agreed landing point.", Direction.HIGHER, 500.0, listOf(
            StationField("landing", "Landing point", true, listOf("Nearer heel", "Nearest body contact")),
            StationField("line", "Takeoff line", choices = listOf("Unclear", "Clear", "Foul"))
        )),
    AssessmentStation("shuttle", "6 × 10 m shuttle", "s", timers,
        "Record six legs and five turns. Preserve the time if the turn count needs review.", Direction.LOWER, 600.0, listOf(
            StationField("rule", "Turn rule", true, listOf("Line touch", "Line crossing")),
            StationField("legs", "Completed legs", number = true),
            StationField("turns", "Observed turns", number = true)
        )),
    AssessmentStation("100m", "100 m race", "s", timers,
        "Check that both ends observed the same runner and used the same clock.", Direction.LOWER, 600.0, listOf(
            StationField("start", "Start trigger", true, listOf("Signal", "First movement")),
            StationField("lane", "Lane", number = true),
            StationField("evidence", "Timing evidence", choices = listOf("Finish only", "Both ends confirmed"))
        )),
    AssessmentStation("throw", "Medicine-ball throw", "m", listOf("Tape"),
        "Measure to the first eligible impact and record the ball mass and throwing setup.", Direction.HIGHER, 100.0, listOf(
            StationField("mass", "Mass · kg", true, number = true),
            StationField("style", "Style", true, listOf("Standing overhead", "Standing chest", "Seated chest")),
            StationField("impact", "Impact mark", choices = listOf("Obscured", "First impact", "Bounce only"))
        )),
    AssessmentStation("800m", "800 m race", "s", timers,
        "Enter a witnessed total for 2 × 400 m. Record both lap times if available.", Direction.LOWER, 3600.0, listOf(
            StationField("course", "Course", true, listOf("2 × 400 m")),
            StationField("runner", "Bib or runner code"),
            StationField("lap1", "First lap · s", number = true, required = false),
            StationField("lap2", "Second lap · s", number = true, required = false)
        )),
    AssessmentStation("squat", "Squat", "reps", listOf("Observed count", "Video review"),
        "Count completed returns and record partial repetitions separately.", Direction.HIGHER, 500.0, listOf(
            StationField("depth", "Depth target", true),
            StationField("support", "Stance and support", true),
            StationField("tempo", "Tempo and load", true),
            StationField("partial", "Partial repetitions", number = true)
        ), true),
    AssessmentStation("balance", "Single-leg balance", "s", listOf("Stopwatch"),
        "Time the observed hold and keep support aids, foot and eyes consistent.", Direction.HIGHER, 3600.0, listOf(
            StationField("side", "Support leg", true, sides),
            StationField("aids", "Aids and footwear", true),
            StationField("eyes", "Eyes", true, listOf("Open", "Closed")),
            StationField("cap", "Limit · s", true, number = true),
            StationField("resets", "Resets", number = true)
        )),
    AssessmentStation("push", "Push-ups", "reps", listOf("Observed count", "Video review"),
        "Use the agreed depth and return rule. Record incomplete cycles separately.", Direction.HIGHER, 500.0, listOf(
            StationField("support", "Support points", true, listOf("Standard", "Adapted")),
            StationField("depth", "Depth and return rule", true),
            StationField("partial", "Partial repetitions", number = true)
        ), true),
    AssessmentStation("10m", "10 m sprint", "s", timers,
        "Verify the measured course and use the same timing trigger across attempts.", Direction.LOWER, 300.0, listOf(
            StationField("trigger", "Start trigger", true, listOf("Movement", "Beam", "Signal")),
            StationField("stance", "Starting stance", true),
            StationField("finish", "Finish rule", true)
        )),
    AssessmentStation("vertical", "Vertical jump", "cm", listOf("Wall reach difference", "Instrument"),
        "Record measured height. Keep wall and instrument methods separate.", Direction.HIGHER, 300.0, listOf(
            StationField("type", "Jump type", true, listOf("Countermovement", "Static")),
            StationField("arms", "Arm use", true, listOf("Free", "Fixed"))
        )),
    AssessmentStation("bowling", "Cricket bowling contacts", "ms", listOf("Frame review"),
        "Measure the interval between observed foot contacts. Leave a hidden release blank.", Direction.NONE, 60_000.0, listOf(
            StationField("arm", "Bowling arm", true, sides),
            StationField("view", "Camera angle", true, listOf("Side", "Rear")),
            StationField("back", "Back-foot contact · ms", number = true),
            StationField("front", "Front-foot contact · ms", number = true),
            StationField("release", "Release · ms", number = true, required = false),
            StationField("follow", "Follow-through · ms", number = true, required = false)
        )),
    AssessmentStation("footwork", "Badminton footwork", "s", listOf("Stopwatch", "Frame review"),
        "Time from observed outer contact to first return to the marked base.", Direction.LOWER, 120.0, listOf(
            StationField("corner", "Feed direction", true, listOf(
                "Front left", "Front right", "Mid left", "Mid right", "Rear left", "Rear right"
            )),
            StationField("base", "Base mark and pattern", true),
            StationField("plant", "Outer contact and return", choices = listOf("Uncertain", "Both visible"))
        ))
)

internal fun athleteCode(value: String) =
    value.trim().uppercase(Locale.ROOT).takeIf { it.matches(Regex("[A-Z0-9][A-Z0-9-]{1,19}")) }

internal fun assessmentNumber(text: String) =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)

internal fun validateAttempt(
    station: AssessmentStation,
    values: Map<String, String>,
    revise: Boolean,
    today: LocalDate = LocalDate.now()
): String? {
    fun get(key: String) = values[key].orEmpty().trim()
    fun number(key: String) = assessmentNumber(get(key))
    if (athleteCode(get("athlete")) == null) return "Enter an athlete code such as ATH-14."
    val day = runCatching { LocalDate.parse(get("day")) }.getOrNull()
    if (day == null || day > today) return "Choose an assessment date on or before today."
    val state = AttemptState.entries.firstOrNull { it.name == get("state") } ?: return "Choose an attempt status."
    if (listOf("sport", "assessor", "protocol", "surface").any { get(it).isBlank() }) {
        return "Enter the sport, assessor, protocol version and setup."
    }
    if (get("method") !in station.methods) return "Choose a measurement method for this station."
    if (revise && get("reason").isBlank()) return "Explain why this attempt changed."
    val value = number("value")
    if (!state.observed && get("value").isNotBlank()) return "Clear the measurement when the attempt was unavailable."
    if (state.observed && get("value").isNotBlank() && (value == null || !inRange(station, value))) {
        return "Check the value in ${station.unit}."
    }
    if (state != AttemptState.CONFIRMED) {
        return if (get("note").isBlank()) "Add a note explaining this status." else null
    }
    if (value == null) return "Enter the measured result in ${station.unit}."
    if (get("note").isBlank()) return "Describe your evidence, such as a timing slip, tape reading or frame mark."
    for (field in station.fields) {
        val raw = get(field.key)
        if (raw.isBlank()) {
            if (field.required) return "Enter ${field.label.lowercase(Locale.ROOT)}."
            continue
        }
        if (field.choices.isNotEmpty() && raw !in field.choices) return "Choose ${field.label.lowercase(Locale.ROOT)}."
        if (field.number && number(field.key)?.let { it >= 0 && it <= 3_600_000 } != true)
            return "Check ${field.label.lowercase(Locale.ROOT)}."
    }
    fun integer(key: String, min: Int, max: Int) = number(key)?.let { it in min.toDouble()..max.toDouble() && it % 1 == 0.0 } == true
    return when (station.id) {
        "jump" -> if (get("line") == "Clear") null else "Check the takeoff line or save for review."
        "shuttle" -> if (number("legs") == 6.0 && number("turns") == 5.0) null else "Confirm six legs and five turns."
        "100m" -> if (integer("lane", 1, 16) && get("evidence") == "Both ends confirmed") null else "Enter the lane and verify both ends."
        "throw" -> if (get("impact") == "First impact" && number("mass")!! in 0.01..30.0) null else "Confirm the first impact and check mass in kg."
        "800m" -> {
            val lap1 = number("lap1")
            val lap2 = number("lap2")
            if (lap1 == null && lap2 == null || lap1 != null && lap2 != null && lap1 > 0 && lap2 > 0 && abs(lap1 + lap2 - value) <= .01) null
            else "Enter both lap times and reconcile them with the total, or clear both."
        }
        "balance" -> if (number("cap")!!.let { it > 0.0 && value <= it } && integer("resets", 0, 500)) null else "Check the hold limit and resets."
        "squat", "push" -> if (integer("partial", 0, 500)) null else "Record partial repetitions as a whole number."
        "bowling" -> {
            val back = number("back")!!
            val front = number("front")!!
            val release = number("release")
            val follow = number("follow")
            if (back < front && abs(front - back - value) <= .01 && (release == null || release >= front) &&
                (follow == null || follow >= (release ?: front))) null else "Recheck the contact interval and event order."
        }
        "footwork" -> if (get("plant") == "Both visible") null else "Confirm outer contact and return, or save for review."
        else -> null
    }
}

internal fun inRange(station: AssessmentStation, value: Double) =
    value.isFinite() && value <= station.maximum &&
        if (station.whole) value >= 0.0 && value % 1.0 == 0.0 else value > 0.0

internal fun comparableSetup(station: AssessmentStation, values: Map<String, String>): List<String> {
    val setupKeys = listOf("athlete", "sport", "method", "protocol", "surface") + station.fields.filter { it.setup }.map { it.key }
    return listOf(station.id) + setupKeys.map { values[it].orEmpty().trim().lowercase(Locale.ROOT) }
}

internal fun bestResult(station: AssessmentStation, values: List<Double>): Double? =
    when (station.direction) {
        Direction.LOWER -> values.minOrNull()
        Direction.HIGHER -> values.maxOrNull()
        Direction.NONE -> null
    }
