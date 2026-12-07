package org.prakhar.field

import org.prakhar.field.sports.Sport
import org.prakhar.field.sports.Values
import org.prakhar.field.sports.n
import java.util.Locale
import kotlin.math.abs

internal data class Reading(val name: String, val value: Double, val unit: String, val note: String = "")
internal data class TrainingRecord(
    val key: String, val time: Long, val drill: String, val label: String,
    val setup: String, val source: String, val conditions: String?, val readings: List<Reading>,
    val description: String, val review: Boolean
) {
    private fun String.clean() = trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    fun matches(base: TrainingRecord) = key == base.key || (setup.isNotBlank() && conditions != null &&
        drill == base.drill && review == base.review && source == base.source && conditions == base.conditions &&
        setup.clean() == base.setup.clean())
}

internal fun comparable(records: List<TrainingRecord>, anchor: TrainingRecord, metric: Reading) =
    records.filter { it.matches(anchor) }.sortedBy { it.time }.mapNotNull { row ->
        row.readings.find { it.name == metric.name && it.unit == metric.unit && it.value.isFinite() }?.let { row to it }
    }

internal fun sportReadings(sport: Sport, rows: List<Values>): List<Reading> {
    if (rows.isEmpty()) return emptyList()
    val result = sport.result(rows)
    if (sport.id == "athletics") {
        val last = rows.last()
        val first = last.n("first")
        val total = last.n("finish")
        return listOf(Reading(result.label, abs(total - 2 * first), "s"), Reading("800 m time", total, "s"),
            Reading("First lap", first, "s"), Reading("Second lap", total - first, "s"))
    }
    if (sport.id == "swimming") {
        if (rows.map(sport.baselineCondition).distinct().size != 1) return emptyList()
        val times = rows.map { it.n("duration") }
        return listOf(Reading(result.label, times.average(), "s"), Reading("Length time spread", times.max() - times.min(), "s"))
    }
    val count = result.denominator?.takeIf { it > 0 } ?: return emptyList()
    val successes = result.numerator ?: return emptyList()
    return buildList {
        add(Reading(result.label, 100.0 * successes / count, "%", "$successes of $count"))
        if (sport.id == "badminton") {
            val reviewed = rows.filter { it["call"] == "Reviewed" }
            add(Reading("Mean return time", reviewed.map { it.n("duration") }.average(), "s"))
            for ((corner, feeds) in reviewed.groupBy { it.getValue("corner") }) {
                add(Reading("$corner return", feeds.map { it.n("duration") }.average(), "s", "${feeds.size} feeds"))
            }
        }
    }
}
