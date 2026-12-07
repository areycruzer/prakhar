package org.prakhar.field

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Each value is a descriptive observation in the camera plane. Coverage is a fraction of sampled frames. */
data class MotionMetric(val name: String, val value: Double, val unit: String, val coverage: Double)

data class MotionReport(
    val message: String,
    val traces: List<AngleTrace> = emptyList(),
    val metrics: List<MotionMetric> = emptyList()
)

data class AngleTrace(
    val name: String,
    val points: List<Double?>,
    val visible: Int,
    val low: Double?,
    val high: Double?,
    val median: Double?,
    val rate: Double?,
    val cycleIntervals: List<Double>
) {
    val coverage get() = visible.toDouble() / points.size
    val span get() = if (low != null && high != null) high - low else null
}

object MotionAnalytics {
    // MediaPipe's left landmark comes first in each consecutive left/right pair.
    private enum class Channel(val title: String, val a: Int, val vertex: Int, val b: Int?) {
        KNEE("knee", 23, 25, 27),
        HIP("hip", 11, 23, 25),
        ANKLE("ankle", 25, 27, 31),
        ELBOW("elbow", 11, 13, 15),
        SHOULDER("shoulder", 23, 11, 13),
        ARM("upper arm tilt", 13, 11, null),
        FOREARM("forearm tilt", 15, 13, null)
    }

    private val upperBody = listOf(Channel.ELBOW, Channel.ARM, Channel.FOREARM)
    internal const val MAX_GAP_MS = 500L

    private fun angle(sample: Sample, channel: Channel, side: Int): Double? {
        if (sample.multiple || !sample.aspect.isFinite() || sample.aspect <= 0f) return null
        fun joint(id: Int) = sample.joint(id + side)?.takeIf { it.confidence <= 1f }
        val pivot = joint(channel.vertex) ?: return null
        val a = joint(channel.a) ?: return null
        val aspect = sample.aspect.toDouble()
        val ax = (a.x - pivot.x) * aspect
        val ay = (a.y - pivot.y).toDouble()
        // Exclude a collapsed or nearly end-on segment. Coordinates use frame height as the unit.
        if (hypot(ax, ay) < .01) return null
        val end = channel.b ?: return Math.toDegrees(atan2(abs(ax), ay))
        val b = joint(end) ?: return null
        val bx = (b.x - pivot.x) * aspect
        val by = (b.y - pivot.y).toDouble()
        if (hypot(bx, by) < .01) return null
        return Math.toDegrees(atan2(abs(ax * by - ay * bx), ax * bx + ay * by))
    }

    private fun channels(sport: Int) = if (sport == 5) upperBody else Channel.entries

    fun liveOptions(sport: Int) = channels(sport).map { it.title.replaceFirstChar(Char::uppercaseChar) }

    fun liveLabel(sample: Sample, sport: Int, choice: Int = 0): String {
        if (sample.multiple) return "Frame one athlete"
        val channel = channels(sport).getOrNull(choice) ?: channels(sport).first()
        val left = angle(sample, channel, 0)
        val right = angle(sample, channel, 1)
        if (left == null && right == null) return "Reframe · ${channel.title} unavailable"
        fun reading(value: Double?) = value?.let { "${it.roundToInt()}°" } ?: "—"
        val title = channel.title.replaceFirstChar(Char::uppercaseChar) + if (channel.b == null) "" else "s"
        return "$title  ·  L ${reading(left)}   R ${reading(right)}"
    }

    fun analyse(samples: List<Sample>, sport: Int): MotionReport {
        if (samples.any { it.multiple }) return MotionReport("Multiple people detected. Retry with one athlete.")
        if (samples.size < 5) return MotionReport("Capture at least five samples to inspect movement.")
        if (samples.first().time < 0 || samples.zipWithNext().any { (a, b) -> b.time <= a.time }) {
            return MotionReport("Sample times are missing or out of order. Select another recording.")
        }
        val aspect = samples.first().aspect
        if (samples.any { !it.aspect.isFinite() || it.aspect <= 0 || abs(it.aspect / aspect - 1f) > .01f }) {
            return MotionReport("Frame dimensions changed. Use one camera orientation for the full drill.")
        }
        val times = samples.map { it.time }
        val channels = channels(sport)
        val traces = channels.flatMap { channel ->
            (0..1).map { side ->
                val name = (if (side == 0) "Left " else "Right ") + channel.title
                val points = samples.map { angle(it, channel, side) }
                describe(name, points, times, sport == 4 && channel == Channel.KNEE)
            }
        }
        val metrics = buildList {
            for (trace in traces) {
                fun addMetric(label: String, value: Double?, unit: String) {
                    if (value != null) add(MotionMetric("${trace.name} $label", value, unit, trace.coverage))
                }
                addMetric("span", trace.span, "°")
                addMetric("median", trace.median, "°")
                addMetric("rate", trace.rate, "°/s")
                addMetric("cycle time", median(trace.cycleIntervals), "s")
            }
        }
        val usable = traces.count { it.median != null }
        val message = when {
            usable == 0 -> "No clear angle trace. Hold the camera still and keep the relevant joints visible."
            usable < traces.size -> "$usable of ${traces.size} traces met the visibility check. Gaps indicate missing samples or long pauses."
            else -> "All $usable traces met the visibility check. Compare only matching views and drills."
        }
        return MotionReport(message, traces, metrics)
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val ordered = values.sorted()
        return (ordered[(ordered.size - 1) / 2] + ordered[ordered.size / 2]) / 2
    }

    private fun describe(name: String, points: List<Double?>, times: List<Long>, squat: Boolean): AngleTrace {
        val clear = points.filterNotNull().sorted()
        if (!canReview(clear.size, points.size)) {
            return AngleTrace(name, points, clear.size, null, null, null, null, emptyList())
        }
        // Trim one observation from each end at minimum to reduce sensitivity to landmark spikes.
        val trim = maxOf(1, clear.size / 10)
        val rates = mutableListOf<Double>()
        for (i in 1 until points.lastIndex) {
            val before = points[i - 1] ?: continue
            val after = points[i + 1] ?: continue
            if (points[i] == null) continue
            val previousStep = times[i] - times[i - 1]
            val nextStep = times[i + 1] - times[i]
            if (previousStep > MAX_GAP_MS || nextStep > MAX_GAP_MS) continue
            val interval = previousStep + nextStep
            if (interval >= 40L) rates.add(abs(after - before) * 1000 / interval)
        }
        val rate = median(rates.takeIf { it.size >= 5 && it.size * 2 >= points.size - 2 }.orEmpty())
        val intervals = if (squat) {
            val returns = cycles(points.map { it?.roundToInt() }, times)
            returns.zipWithNext().mapNotNull { (previous, current) ->
                val continuous = (previous + 1..current).all {
                    points[it] != null && times[it] - times[it - 1] <= MAX_GAP_MS
                }
                if (continuous) (times[current] - times[previous]) / 1000.0 else null
            }
        } else emptyList()
        return AngleTrace(name, points, clear.size, clear[trim], clear[clear.lastIndex - trim],
            median(clear), rate, intervals)
    }
}
