package org.prakhar.field.development

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

internal enum class Kind {
    PROFILE, AUTHORITY, MEASUREMENT, REVIEW, GOAL, EXPOSURE, COMPETITION, SETUP, REQUEST, OFFER, DELIVER, CONFIRM, REFERRAL
}

internal data class Event(
    val id: String,
    val athlete: String,
    val revision: Int,
    val kind: Kind,
    val on: String,
    val data: Map<String, String>,
) {
    operator fun get(key: String): String = data[key].orEmpty()
    val isExample get() = athlete.startsWith("sample-")
}

internal data class Reading(val original: Event, val review: Event?) {
    val usable get() = review?.get("decision") != "Unresolved"
    val value get() = if (usable) (review?.get("value") ?: original["value"]).toBigDecimalOrNull() else null
}

internal data class Comparison(val goal: Event, val baseline: Reading?, val retest: Reading?) {
    val reached: Boolean? get() {
        val value = retest?.value ?: return null
        val target = goal["target"].toBigDecimal()
        return if (baseline?.original?.get("direction") == "Lower is better") value <= target else value >= target
    }
}

internal data class AccessCase(val initial: Event, val steps: List<Event>) {
    val status get() = steps.lastOrNull()?.kind ?: Kind.REQUEST
    val next get() = when (status) {
        Kind.REQUEST -> Kind.OFFER
        Kind.OFFER -> Kind.DELIVER
        Kind.DELIVER -> Kind.CONFIRM
        else -> null
    }
}

internal class AthleteStream(val events: List<Event>) {
    val profile = events.lastOrNull { it.kind == Kind.PROFILE }
    val revision = events.lastOrNull()?.revision ?: 0
    val example = profile?.isExample ?: false
    val authority = events.lastOrNull { it.kind == Kind.AUTHORITY }
    val readings = events.filter { it.kind == Kind.MEASUREMENT }.map { original ->
        Reading(original, events.lastOrNull { it.kind == Kind.REVIEW && it["measurement"] == original.id })
    }
    val setups = events.filter { it.kind == Kind.SETUP }
    val requests = events.filter { it.kind == Kind.REQUEST }.map { request ->
        AccessCase(request, events.filter { it["request"] == request.id })
    }
    val goal = events.lastOrNull { it.kind == Kind.GOAL }
    val comparison = goal?.let {
        val base = readings.find { reading -> reading.original.id == goal["baseline"] && reading.usable }
        val match = readings.filter { reading ->
            base != null && reading.usable && reading.original.revision > base.original.revision &&
                reading.original["date"] >= base.original["date"] &&
                comparable(base.original, reading.original)
        }.maxWithOrNull(compareBy({ reading -> reading.original["date"] }, { reading -> reading.original.revision }))
        Comparison(goal, base, match)
    }
}

internal fun comparable(a: Event, b: Event): Boolean =
    listOf("metric", "unit", "direction", "protocol", "setup").all { field ->
        a[field].trim().lowercase(Locale.ROOT) == b[field].trim().lowercase(Locale.ROOT)
    }

internal data class Cue(val id: String, val title: String, val english: String, val hindi: String)

internal val approvedCues = listOf(
    Cue("repeat", "Repeat under matched conditions",
        "Keep the setup and timing method the same for the retest.",
        "दोबारा जाँच में वही व्यवस्था और समय मापने की विधि रखें।"),
    Cue("compare", "Compare the evidence",
        "Review the same movement phase in both takes. Mark any part that is unclear.",
        "दोनों वीडियो में गति के एक ही चरण की समीक्षा करें। अस्पष्ट भाग को चिह्नित करें।"),
    Cue("access", "Confirm a usable setup",
        "Ask the athlete whether the setup is usable before starting the retest.",
        "दोबारा जाँच शुरू करने से पहले खिलाड़ी से पूछें कि व्यवस्था उनके लिए उपयोगी है या नहीं।"),
)

internal fun cueText(goal: Comparison, cue: Cue, hindi: Boolean): String {
    val baseline = goal.baseline?.value
    val current = goal.retest?.value
    val unit = goal.baseline?.original?.get("unit").orEmpty()
    val target = goal.goal["target"]
    fun reading(value: String): String {
        if (!hindi) return "$value $unit".trimEnd()
        val denominator = unit.removePrefix("of ").takeIf { unit.startsWith("of ") && it.toIntOrNull() != null }
        if (denominator != null) return "$denominator में से $value"
        val localizedUnit = when (unit.lowercase(Locale.ROOT)) {
            "s", "seconds" -> "सेकंड"
            "min", "minutes" -> "मिनट"
            "m", "meters", "metres" -> "मीटर"
            "cm" -> "सेंटीमीटर"
            "cycle", "cycles" -> "चक्र"
            "degree", "degrees", "°" -> "डिग्री"
            else -> unit
        }
        return "$value $localizedUnit".trimEnd()
    }
    val comparison = if (hindi) {
        val starting = baseline?.plain()?.let(::reading) ?: "उपलब्ध नहीं"
        val latest = current?.plain()?.let { "दोबारा जाँच ${reading(it)}। " } ?: "तुलनीय दोबारा जाँच बाकी है। "
        "आधार $starting। लक्ष्य ${reading(target)}। $latest"
    } else {
        val starting = baseline?.plain()?.let(::reading) ?: "unavailable"
        val latest = current?.plain()?.let { "Retest ${reading(it)}. " } ?: "A matched retest is pending. "
        "Baseline $starting. Target ${reading(target)}. $latest"
    }
    return comparison + if (hindi) cue.hindi else cue.english
}

internal fun BigDecimal.plain(): String = stripTrailingZeros().toPlainString()

internal fun checkCommand(stream: AthleteStream, kind: Kind, values: Map<String, String>) {
    fun value(name: String) = values[name].orEmpty()
    fun need(vararg labels: Pair<String, String>) {
        for ((key, label) in labels) require(value(key).isNotBlank()) { "Enter $label." }
    }
    fun day(name: String) {
        require(runCatching { LocalDate.parse(value(name)) }.isSuccess) { "Enter a date as YYYY-MM-DD." }
    }
    fun number(name: String) {
        val n = value(name).toBigDecimalOrNull()
        require(n != null && n.signum() >= 0 && n <= BigDecimal("10000000") && n.scale() in 0..6) {
            "Enter a nonnegative decimal for $name, up to six decimal places."
        }
    }

    require(values.values.all { it.length <= 500 }) { "Limit each field to 500 characters." }
    require(stream.profile != null || kind == Kind.PROFILE) { "Create an athlete profile first." }
    when (kind) {
        Kind.PROFILE -> {
            need("alias" to "an athlete alias", "sport" to "a sport", "coach" to "a coach or owner")
            require(value("alias").length <= 40 && value("coach").length <= 60) {
                "Use an alias of up to 40 characters and an owner of up to 60."
            }
        }
        Kind.AUTHORITY -> {
            need("owner" to "who confirmed permission")
            require(listOf("capture", "review", "sharing", "research").all { value(it) in listOf("Allowed", "Withheld") }) {
                "Confirm each permission separately."
            }
        }
        Kind.MEASUREMENT -> {
            need("metric" to "a metric", "unit" to "a unit", "protocol" to "a setup and protocol",
                "source" to "an evidence reference", "author" to "an assessor")
            day("date")
            number("value")
            require(value("direction") in listOf("Higher is better", "Lower is better")) { "Choose the goal direction." }
            if (value("setup").isNotBlank()) require(stream.setups.any { it.id == value("setup") }) {
                "Choose an approved setup from this athlete."
            }
        }
        Kind.REVIEW -> {
            need("author" to "the reviewer", "reason" to "the reason")
            require(stream.readings.any { it.original.id == value("measurement") }) { "Open a reading to review it." }
            require(value("decision") in listOf("Corrected", "Unresolved", "Confirmed")) { "Choose a review decision." }
            if (value("decision") != "Unresolved") number("value")
        }
        Kind.GOAL -> {
            require(stream.readings.any { it.original.id == value("baseline") && it.usable }) { "Choose a usable baseline." }
            require(approvedCues.any { it.id == value("cue") }) { "Choose an approved cue." }
            need("owner" to "the follow-up owner", "intervention" to "a planned intervention")
            day("due")
            number("target")
        }
        Kind.EXPOSURE -> {
            require(stream.goal?.id == value("goal")) { "Open the active goal." }
            require(value("status") in listOf("Delivered", "Shortened", "Absent", "Access blocked")) { "Choose an outcome." }
            day("date")
            number("planned")
            if (value("status") in listOf("Delivered", "Shortened")) {
                number("actual")
                require(value("actual").toBigDecimal() <= value("planned").toBigDecimal()) {
                    "Actual minutes cannot exceed planned minutes."
                }
            } else require(value("actual").isBlank()) { "Leave actual minutes blank for missed or blocked sessions." }
        }
        Kind.COMPETITION -> {
            need("event" to "the competition and round", "result" to "the official result as recorded",
                "source" to "the source", "status" to "the verification state")
            day("date")
        }
        Kind.SETUP -> need("task" to "a task", "supports" to "the supports used", "view" to "the expected view",
            "joints" to "the joints to review", "approval" to "the athlete and specialist who approved it")
        Kind.REQUEST -> {
            need("need" to "the access requirement", "owner" to "the person responsible")
            day("due")
        }
        Kind.OFFER, Kind.DELIVER, Kind.CONFIRM -> {
            val request = stream.requests.find { it.initial.id == value("request") }
            require(request?.next == kind) { "Refresh the request to see its next step." }
            need("note" to "what happened", "owner" to if (kind == Kind.CONFIRM) "the athlete who confirmed" else "who recorded this step")
            day("date")
            val previousDate = request?.steps?.lastOrNull()?.get("date").orEmpty()
            require(previousDate.isBlank() || value("date") >= previousDate) { "Use a date on or after the previous step." }
        }
        Kind.REFERRAL -> {
            need("reason" to "the evidence or resource needed", "owner" to "the follow-up owner")
            day("due")
        }
    }
}

internal fun exampleEvents(): List<Event> {
    val events = mutableListOf<Event>()
    fun add(athlete: String, kind: Kind, id: String, vararg values: Pair<String, String>) {
        events.add(Event(id, athlete, events.count { it.athlete == athlete } + 1, kind, "2026-12-05", mapOf(*values)))
    }
    val asha = "sample-asha"
    add(asha, Kind.PROFILE, "asha-profile", "alias" to "Asha", "sport" to "Badminton", "coach" to "R. Singh")
    fun reading(id: String, date: String, value: String, evidence: String) {
        add(asha, Kind.MEASUREMENT, id, "date" to date, "value" to value, "metric" to "On-time returns",
            "unit" to "of 10", "direction" to "Higher is better",
            "protocol" to "Six corners · fixed feeds · marked base · 1.00 s", "source" to evidence, "author" to "R. Singh")
    }
    reading("asha-base", "2026-11-06", "6", "Example set 01 · ten valid feeds")
    add(asha, Kind.GOAL, "asha-goal", "baseline" to "asha-base", "target" to "8", "due" to "2026-12-06",
        "owner" to "R. Singh", "cue" to "repeat", "intervention" to "Repeat the same feed order with a marked base.")
    add(asha, Kind.EXPOSURE, "asha-practice", "goal" to "asha-goal", "date" to "2026-11-13", "planned" to "30",
        "actual" to "25", "status" to "Shortened", "note" to "Court booking ended early.")
    reading("asha-retest", "2026-11-20", "9", "Example set 02 · comparable setup")
    add(asha, Kind.REVIEW, "asha-correction", "measurement" to "asha-retest", "decision" to "Corrected", "value" to "8",
        "reason" to "The last feed was reviewed at the deadline boundary.", "author" to "R. Singh")
    add(asha, Kind.COMPETITION, "asha-meet", "date" to "2026-11-24", "event" to "Example district open · singles",
        "result" to "21–18, 21–16", "source" to "Fictional results sheet 04", "status" to "Verified")
    val noor = "sample-noor"
    add(noor, Kind.PROFILE, "noor-profile", "alias" to "Noor", "sport" to "Para athletics", "coach" to "P. Rai")
    add(noor, Kind.SETUP, "noor-setup", "task" to "Seated arm review", "supports" to "Fixed chair and clear access route",
        "view" to "Side view with shoulder, elbow and wrist visible", "joints" to "Shoulder, elbow, wrist", "approval" to "Example specialist and athlete")
    add(noor, Kind.REQUEST, "noor-request", "need" to "Arrange an accessible space with a step-free route.",
        "owner" to "S. Gupta", "due" to "2026-12-08")
    return events
}
