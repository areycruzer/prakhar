package org.prakhar.field.sports

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

internal typealias Values = Map<String, String>

internal data class Field(
    val key: String,
    val label: String,
    val options: List<String> = emptyList(),
    val range: ClosedFloatingPointRange<Double>? = null,
    val integer: Boolean = false,
    val optional: Boolean = false,
    val visible: (Values) -> Boolean = { true }
)

internal data class Result(
    val label: String,
    val value: String,
    val detail: String,
    val numerator: Int? = null,
    val denominator: Int? = null
)

internal data class Sport(
    val id: String,
    val name: String,
    val group: String,
    val exercise: String,
    val event: String,
    val protocol: String,
    val fields: List<Field>,
    val examples: List<List<String>>,
    val result: (List<Values>) -> Result,
    val validate: (Values, List<Values>) -> String? = { _, _ -> null },
    val flag: (Values, List<Values>, Int) -> String? = { _, _, _ -> null },
    val baselineCondition: (Values) -> String = { "" }
) {
    fun fixture() = examples.map { fields.map(Field::key).zip(it).toMap() }

    fun sanitized(values: Values): Values = fields.associate { field ->
        val value = values[field.key].orEmpty().trim()
        field.key to if (field.visible(values)) value else ""
    }

    fun error(values: Values, others: List<Values>): String? {
        val row = sanitized(values)
        for (field in fields) {
            if (!field.visible(row)) continue
            val value = row[field.key].orEmpty()
            if (value.isEmpty() && field.optional) continue
            if (value.isBlank() || value.length > 120) return "Enter ${field.label.lowercase()}."
            if (field.options.isNotEmpty() && value !in field.options) return "Choose ${field.label.lowercase()}."
            field.range?.let { bounds ->
                val number = value.toDoubleOrNull()
                if (number == null || !number.isFinite() || number !in bounds ||
                    field.integer && number % 1.0 != 0.0) return "Check ${field.label.lowercase()}."
            }
        }
        return validate(row, others)
    }
}

private fun str(key: String, label: String, optional: Boolean = false, visible: (Values) -> Boolean = { true }) =
    Field(key, label, optional = optional, visible = visible)
private fun options(key: String, label: String, vararg choices: String) =
    Field(key, label, choices.toList())
private fun num(key: String, label: String, min: Int = 0, max: Int = 999,
                optional: Boolean = false, visible: (Values) -> Boolean = { true }) =
    Field(key, label, range = min.toDouble()..max.toDouble(), integer = true, optional = optional, visible = visible)
private fun dec(key: String, label: String, min: Double = 0.0, max: Double = 7200.0,
                optional: Boolean = false, visible: (Values) -> Boolean = { true }) =
    Field(key, label, range = min..max, optional = optional, visible = visible)
internal fun Values.n(key: String) = get(key)?.toDoubleOrNull() ?: 0.0
internal fun format(n: Double): String = String.format(Locale.ROOT, "%.2f", n).trimEnd('0').trimEnd('.')
private fun averageDuration(rows: List<Values>): String =
    rows.map { it.getValue("duration").toBigDecimal() }.reduce(BigDecimal::add)
        .divide(BigDecimal.valueOf(rows.size.toLong()), 2, RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString()
private fun fixture(vararg rows: String) = rows.map { it.split('|') }
private fun conditions(vararg keys: String): (Values) -> String = { values ->
    keys.joinToString(" · ") { key ->
        values[key]?.let { v -> v.toDoubleOrNull()?.toString() ?: v.lowercase(Locale.ROOT) }.orEmpty()
    }
}
private fun one(key: String, label: String): (Values, List<Values>) -> String? = { row, rest ->
    if (rest.any {
        it[key].equals(row[key], ignoreCase = true) ||
            (it[key]?.toIntOrNull()?.let { prior -> prior == row[key]?.toIntOrNull() } ?: false)
    }) "That $label is already recorded. Revise the existing observation." else null
}
private fun frac(label: String, rows: List<Values>, pending: (Values, Int) -> Boolean = { row, _ -> row["call"] == "Unresolved" },
                 eligible: (Values) -> Boolean = { true }, success: (Values) -> Boolean): Result {
    val opportunities = rows.withIndex().filter { eligible(it.value) }
    val reviewed = opportunities.filterNot { pending(it.value, it.index) }
    val passed = reviewed.count { success(it.value) }
    val awaiting = opportunities.size - reviewed.size
    return Result(label, if (reviewed.isEmpty()) "—" else "$passed / ${reviewed.size}",
        "${reviewed.size} reviewed · $awaiting unresolved · ${rows.size - opportunities.size} excluded", passed, reviewed.size)
}
private val unresolved = "Unresolved"
private val present: (Values) -> Boolean = { it["attendance"] == "Present" }
internal val corners = listOf("Front left", "Front right", "Mid left", "Mid right", "Rear left", "Rear right")

internal fun bounceInside(x: Double, y: Double) = x in 30.0..65.0 && y in 23.0..77.0
internal fun footballEscape(row: Values) = row["call"] == "Controlled" && row["same"] == "Yes" &&
    row.n("end") > row.n("start") && row.n("start") <= row.n("line") && row.n("end") > row.n("line")
private fun officialMismatch(row: Values): Boolean =
    row.n("first") + row.n("second") != row.n("total") ||
        row.n("otherFirst") + row.n("otherSecond") != row.n("otherTotal")
private fun raidIssue(row: Values, rows: List<Values>, index: Int): String? {
    val ours = row.n("afterUs") - row.n("beforeUs")
    val theirs = row.n("afterThem") - row.n("beforeThem")
    val prior = rows.getOrNull(index - 1)
    if (prior != null && (prior.n("afterUs") != row.n("beforeUs") || prior.n("afterThem") != row.n("beforeThem")
                || (prior["half"] == "Second" && row["half"] == "First")
                || prior["half"] == row["half"] && prior.n("elapsed") > row.n("elapsed"))) return "Check the preceding raid and half."
    return when {
        ours < 0 || theirs < 0 -> "Official scores decreased."
        row["call"] == "Scored" && ours <= 0 -> "Our score should increase."
        row["call"] == "Empty" && (ours != 0.0 || theirs != 0.0) -> "An empty raid should keep both scores."
        row["call"] == "Conceded" && (ours != 0.0 || theirs <= 0) -> "Check who was awarded the points."
        else -> null
    }
}

internal val sports: List<Sport> = listOf(
    Sport("badminton", "Badminton", "Court", "Six-corner recovery", "feed",
        "Mark a numbered feed from an outer corner. Time the return to the same marked base. Keep a hidden contact unresolved.",
        listOf(num("feed", "Feed number", 1, 60), options("corner", "Corner", *corners.toTypedArray()),
            str("base", "Base mark"), dec("deadline", "Return deadline (s)", 0.05, 60.0),
            options("call", "Evidence", "Reviewed", unresolved),
            dec("duration", "Corner to base (s)", 0.01, 60.0, visible = { it["call"] == "Reviewed" })),
        fixture("1|Front left|Centre tape|1|Reviewed|.95", "2|Front right|Centre tape|1|Reviewed|.91",
            "3|Rear left|Centre tape|1|Reviewed|1.08", "4|Mid left|Centre tape|1|Reviewed|.88",
            "5|Rear right|Centre tape|1|Reviewed|.96", "6|Mid right|Centre tape|1|Reviewed|.99",
            "7|Front right|Centre tape|1|Reviewed|.96", "8|Front left|Centre tape|1|Reviewed|.93",
            "9|Rear right|Centre tape|1|Reviewed|1.10", "10|Rear left|Centre tape|1|Reviewed|.83"),
        { rows -> frac("On-time returns", rows) { it.n("duration") <= it.n("deadline") } },
        one("feed", "feed"), baselineCondition = conditions("base", "deadline")),
    Sport("athletics", "Athletics", "Track", "800 m lap pacing", "run",
        "Record the first 400 m and the 800 m finish from the same run. The difference between the two laps measures even pacing.",
        listOf(dec("first", "Lap one (s)", 0.01, 3600.0), dec("finish", "Total time (s)", 0.02, 3600.0),
            options("method", "Timing method", "Stopwatch", "Timing sheet", "Video review", "TCX import")),
        fixture("74|160|Timing sheet", "78|160|Timing sheet"),
        { rows ->
            val last = rows.lastOrNull()
            if (last == null) Result("Lap gap", "—", "Enter a run to compare its splits.")
            else {
                val first = last.n("first")
                val total = last.n("finish")
                Result("Latest lap gap", "${format(abs(total - 2 * first))} s", "${format(first)} + ${format(total - first)} s · ${format(total)} s total · ${last["method"]}")
            }
        }, { row, _ -> if (row.n("finish") <= row.n("first")) "Finish must follow the first lap." else null },
        baselineCondition = conditions("method")),
    Sport("cricket", "Cricket", "Field", "First bounce review", "delivery",
        "Mark the first bounce against the box. The coach confirms the call. A blocked bounce stays unresolved for review.",
        listOf(num("delivery", "Delivery number", 1, 300),
            dec("x", "Pitch cross-width (%)", 0.0, 100.0, true), dec("y", "Pitch length (%)", 0.0, 100.0, true),
            options("call", "Reviewed call", "Inside", "Outside", unresolved)),
        fixture("1|35|32|Inside", "2|46|32|Inside", "3|72|17|Outside", "4|59|32|Inside", "5|35|51|Inside",
            "6|23|57|Outside", "7|48|51|Inside", "8|65|51|Inside", "9|57|68|Inside", "10|40|68|Inside", "11|77|73|Outside", "12|20|24|Outside"),
        { rows -> frac("Balls on target", rows) { it["call"] == "Inside" } },
        { row, others -> one("delivery", "delivery")(row, others) ?: if (row["x"].isNullOrBlank() != row["y"].isNullOrBlank()) "Enter both coordinates or clear the mark." else null },
        { row, _, _ ->
            if (!row["x"].isNullOrBlank() && row["call"] != unresolved && (row["call"] == "Inside") != bounceInside(row.n("x"), row.n("y")))
                "Reviewed call differs from the map mark." else null
        }),
    Sport("football", "Football", "Field", "Escape the press", "possession",
        "Review each possession for a forward pass over the marked line and a controlled reception by the same unit.",
        listOf(str("play", "Possession ID"), str("unit", "Unit"), str("passer", "Passer"),
            str("receiver", "Receiver", visible = { it["call"] == "Controlled" }),
            dec("start", "Pass origin (%)", 0.0, 100.0), dec("line", "Pressure line (%)", 0.0, 100.0),
            dec("end", "Reception or end (%)", 0.0, 100.0), options("same", "Same possession", "Yes", "No"),
            options("call", "Result", "Controlled", "Turnover", "Incomplete pass", unresolved)),
        fixture("P1|Blue unit|Aman|Zaid|17|55|69|Yes|Controlled", "P2|Blue unit|Zaid|Ravi|21|55|76|Yes|Controlled",
            "P3|Blue unit|Ravi||25|55|83|No|Turnover", "P4|Blue unit|Dev|Aman|29|55|69|Yes|Controlled",
            "P5|Blue unit|Aman|Zaid|17|55|76|Yes|Controlled", "P6|Blue unit|Zaid|Ravi|21|55|49|Yes|Controlled",
            "P7|Blue unit|Ravi|Dev|25|55|69|Yes|Controlled", "P8|Blue unit|Dev|Aman|29|55|76|Yes|Controlled",
            "P9|Blue unit|Aman||17|55|83|No|Incomplete pass", "P10|Blue unit|Zaid|Ravi|21|55|69|Yes|Controlled"),
        { rows -> frac("Controlled escapes", rows, success = ::footballEscape) },
        { row, others -> one("play", "possession")(row, others) ?: if (row["call"] == "Controlled" &&
            row["passer"].equals(row["receiver"], true)) "Identify a different player for the reception." else null },
        baselineCondition = conditions("unit", "line")),
    Sport("hockey", "Hockey", "Field", "Circle entry control", "entry",
        "Tag which side the team enters from and link its first reception to the same possession.",
        listOf(str("id", "Entry possession ID"), options("side", "Sector", "Left", "Centre", "Right"),
            options("call", "Reception", "Controlled", "Lost", unresolved),
            str("receiver", "Receiver", visible = { it["call"] == "Controlled" }),
            str("linked", "Reception possession ID", visible = { it["call"] == "Controlled" })),
        fixture("P01|Left|Controlled|Ria|P01", "P02|Centre|Controlled|Aditi|P02", "P03|Right|Lost||", "P04|Left|Unresolved||"),
        { rows ->
            frac("Controlled entries", rows, pending = { row, _ -> row["call"] == unresolved ||
                row["call"] == "Controlled" && !row["id"].equals(row["linked"], true) }) { it["call"] == "Controlled" }
        }, one("id", "possession"),
        { row, _, _ -> if (row["call"] == "Controlled" && !row["id"].equals(row["linked"], true)) "The reception belongs to a different possession." else null }),
    Sport("swimming", "Swimming", "Pool", "Wall-touch pacing", "length",
        "Record one length at each wall touch. An average requires the same stroke, pool length, start and rest.",
        listOf(options("stroke", "Stroke", "Freestyle", "Backstroke", "Breaststroke", "Butterfly"),
            options("pool", "Pool length", "25 m", "50 m"), options("start", "Start type", "Push", "Dive", "In water"),
            dec("rest", "Preceding rest (s)"), dec("duration", "Length duration (s)", 0.01)),
        fixture("Freestyle|25 m|Push|15|18.46", "Freestyle|25 m|Push|15|18.81", "Freestyle|25 m|Push|15|19.24", "Freestyle|25 m|Push|15|19.07"),
        { rows ->
            when {
                rows.isEmpty() -> Result("Mean length time", "—", "Waiting for a wall touch.")
                rows.map(conditions("stroke", "pool", "start", "rest")).distinct().size != 1 ->
                    Result("Mean length time", "Mixed", "Different conditions · review each length separately.")
                else -> Result("Mean length time", "${averageDuration(rows)} s", "${rows.size} comparable wall touches")
            }
        }, baselineCondition = conditions("stroke", "pool", "start", "rest")),
    Sport("volleyball", "Volleyball", "Court", "Reception by rotation", "serve",
        "Record each serve once. A usable first pass reaches the setting area for that receiving rotation.",
        listOf(num("serve", "Serve number", 1, 300), options("rotation", "Rotation", "R1", "R2", "R3", "R4", "R5", "R6"),
            str("group", "Receiving group"), options("call", "Setting area", "Reached", "Missed", unresolved)),
        fixture("1|R1|Blue|Reached", "2|R1|Blue|Reached", "3|R2|Gold|Missed", "4|R2|Gold|Unresolved", "5|R3|Blue|Missed"),
        { rows -> frac("Usable first passes", rows) { it["call"] == "Reached" } }, one("serve", "serve")),
    Sport("gymnastics", "Gymnastics", "Hall", "Routine transitions", "transition",
        "Tag the start and end of each routine segment. A planned hold stays separate from an interruption.",
        listOf(str("id", "Attempt ID"), str("from", "Previous element"), str("to", "Next element"),
            dec("start", "Start time (s)"), dec("end", "End time (s)", 0.01),
            options("call", "Observation", "Continuous", "Planned hold", "Interrupted", unresolved)),
        fixture("A1|Balance|Turn|2.2|3.1|Continuous", "A1|Turn|Finish|6|8.5|Interrupted", "A2|Balance|Turn|2.1|3|Continuous", "A2|Turn|Finish|6|8|Planned hold"),
        { rows -> frac("Uninterrupted transitions", rows) { it["call"] != "Interrupted" } },
        { row, others ->
            when {
                row.n("end") <= row.n("start") -> "End must follow start."
                others.any { it["id"] == row["id"] && it.n("start") < row.n("end") && it.n("end") > row.n("start") } ->
                    "Transitions in the same attempt cannot overlap."
                else -> null
            }
        }),
    Sport("table-tennis", "Table tennis", "Court", "Return placement", "rally",
        "Match observed return placement to the intended zone. A fault counts as a miss. A hidden bounce stays unresolved.",
        listOf(num("rally", "Rally number", 1, 999), options("serve", "Serve pattern", "Short", "Long", "Mixed"),
            options("zone", "Intended zone", "Short left", "Short centre", "Short right", "Deep left", "Deep centre", "Deep right"),
            options("call", "Observed return", "In zone", "Elsewhere", "Fault", unresolved)),
        fixture("1|Short|Deep right|In zone", "2|Short|Deep right|Elsewhere", "3|Long|Short left|Fault",
            "4|Long|Short left|In zone", "5|Mixed|Deep centre|Unresolved"),
        { rows -> frac("In-zone returns", rows) { it["call"] == "In zone" } }, one("rally", "rally")),
    Sport("basketball", "Basketball", "Court", "Rebound control", "miss",
        "Record which lineup was on court at a miss and who first controlled the ball. Dead balls are excluded from the rebound rate.",
        listOf(num("shot", "Miss number", 1, 999), str("lineup", "Lineup on court"),
            options("area", "Shot area", "Left wing", "Paint", "Right wing", "Top of key"),
            options("call", "First control", "Offence", "Defence", "Dead ball", unresolved)),
        fixture("1|Blue|Paint|Offence", "2|Gold|Left wing|Defence", "3|Blue|Right wing|Dead ball", "4|Blue|Top of key|Defence", "5|Gold|Paint|Offence"),
        { rows -> frac("Offensive rebounds", rows, eligible = { it["call"] != "Dead ball" }) { it["call"] == "Offence" } }, one("shot", "miss")),
    Sport("kabaddi", "Kabaddi", "Court", "Official raid ledger", "raid",
        "Transcribe official scores and times in order. Discontinuities remain visible for review.",
        listOf(str("raid", "Raid ID"), options("half", "Half", "First", "Second"), dec("elapsed", "Elapsed in half (s)"),
            num("beforeUs", "Our score before"), num("beforeThem", "Their score before"),
            num("afterUs", "Our score after"), num("afterThem", "Their score after"),
            options("call", "Official outcome", "Scored", "Empty", "Conceded", unresolved)),
        fixture("K01|First|30|0|0|1|0|Scored", "K02|First|72|1|0|1|1|Conceded", "K03|Second|40|1|1|1|1|Empty", "K04|Second|65|1|1|3|1|Scored"),
        { rows ->
            frac("Scoring raids", rows, pending = { row, index -> row["call"] == unresolved || raidIssue(row, rows, index) != null }) { it["call"] == "Scored" }
        }, one("raid", "raid"), ::raidIssue),
    Sport("handball", "Handball", "Court", "Fast-break outcomes", "break",
        "Start at confirmed possession regain and record the end. Keep lost and stalled breaks in the shot-rate denominator.",
        listOf(str("id", "Break ID"), str("unit", "Group on court"), options("regain", "Regain", "Save", "Interception", "Loose ball"),
            dec("start", "Regain time (s)"), dec("end", "End time (s)", 0.01), options("call", "End", "Shot", "Turnover", "Stalled", unresolved)),
        fixture("H01|Blue|Save|23|27.5|Shot", "H02|Gold|Loose ball|125|130|Turnover", "H03|Blue|Interception|141|147.2|Shot", "H04|Gold|Save|230|242|Stalled"),
        { rows ->
            val primary = frac("Breaks with a shot", rows) { it["call"] == "Shot" }
            val durations = rows.filter { it["call"] == "Shot" }.map { it.n("end") - it.n("start") }
            if (durations.isEmpty()) primary else primary.copy(detail = "${primary.detail}\nMean time to shot ${format(durations.average())} s")
        },
        { row, others -> one("id", "break")(row, others) ?: if (row.n("end") <= row.n("start")) "End must follow regain." else null }),
    Sport("wrestling", "Wrestling", "Records", "Bout reconciliation", "bout",
        "Check both period scores against the published result. Keep the original and any official amendment.",
        listOf(str("id", "Bout ID"), dec("elapsed", "Official bout time (s)", 0.01),
            num("first", "Our period one"), num("otherFirst", "Their period one"), num("second", "Our period two"), num("otherSecond", "Their period two"),
            num("total", "Our official total"), num("otherTotal", "Their official total"), str("sheet", "Published result reference")),
        fixture("W01|360|2|0|2|1|4|1|Sheet A", "W02|360|0|3|2|1|2|5|Sheet B"),
        { rows ->
            val resolved = rows.count { !officialMismatch(it) }
            Result("Reconciled bouts", if (rows.isEmpty()) "—" else "$resolved / ${rows.size}",
                "${rows.size - resolved} require an official result check", resolved, rows.size)
        }, one("id", "bout"),
        { row, _, _ -> if (officialMismatch(row)) "Period points disagree with the published total." else null }),
    Sport("boxing", "Boxing", "Records", "Supervised practice schedule", "round",
        "Log supervised time and scheduled rest separately. Include a reason when a round is shortened.",
        listOf(num("round", "Round number", 1, 99), dec("plan", "Scheduled active time (s)", 0.01),
            dec("actual", "Completed supervised time (s)"), dec("rest", "Scheduled rest after (s)"), str("reason", "Interruption note", true)),
        fixture("1|120|120|60|", "2|120|90|60|Session paused", "3|120|120|0|"),
        { rows ->
            val primary = frac("Rounds completed", rows) { it.n("actual") >= it.n("plan") }
            primary.copy(detail = "${format(rows.sumOf { it.n("actual") })} s supervised · ${format(rows.sumOf { it.n("rest") })} s scheduled rest")
        },
        { row, others -> one("round", "round")(row, others) ?: if (row.n("actual") < row.n("plan") && row["reason"].isNullOrBlank())
                "Record why the round was shortened." else null }),
    Sport("judo", "Judo", "Records", "Official match review", "match",
        "Record the official score and penalties with the sheet reference. Resolve a pending or disputed record against that sheet.",
        listOf(str("id", "Match ID"), dec("time", "Official time (s)"), str("score", "Official score"),
            num("penalties", "Official penalties", 0, 99), str("sheet", "Source sheet reference"),
            options("status", "Review status", "Pending", "Verified", "Disputed")),
        fixture("J01|86|1–0|1|Sheet 04|Verified", "J02|174|0–1|2|Sheet 05|Pending", "J03|115|1–0|0|Sheet 06|Verified"),
        { rows ->
            val verified = rows.count { it["status"] == "Verified" }
            Result("Verified matches", if (rows.isEmpty()) "—" else "$verified / ${rows.size}", "${rows.size - verified} pending or disputed", verified, rows.size)
        }, one("id", "match"),
        { row, _, _ -> if (row["status"] != "Verified") "Verify the result against the official sheet." else null }),
    Sport("archery", "Archery", "Records", "Season result coverage", "meet",
        "Reconcile attendance and published results by meet. An unpublished score stays blank.",
        listOf(str("id", "Meet ID"), options("attendance", "Attendance", "Present", "Absent"),
            num("score", "Published score", 0, 99999, true, present), str("sheet", "Result reference", true, present)),
        fixture("Meet 01|Present|538|Sheet 1", "Meet 02|Absent||", "Meet 03|Present||", "Meet 04|Present|550|Sheet 4"),
        { rows ->
            val attended = rows.count(present)
            val published = rows.count { present(it) && !it["score"].isNullOrBlank() }
            Result("Published results", if (attended == 0) "—" else "$published / $attended",
                "$attended attended of ${rows.size} meets · ${attended - published} awaiting publication", published, attended)
        },
        { row, others -> one("id", "meet")(row, others) ?: if (!row["score"].isNullOrBlank() && row["sheet"].isNullOrBlank())
            "Provide the published result reference." else null })
)
