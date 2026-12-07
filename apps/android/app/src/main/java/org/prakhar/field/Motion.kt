package org.prakhar.field

import kotlin.math.*

data class Joint(val x: Float, val y: Float, val confidence: Float, val z: Float = 0f) {
    val visible get() = confidence >= .6f && x in 0f..1f && y in 0f..1f
}
data class Target(val x: Float, val y: Float, val radius: Float = .13f) {
    fun contains(p: Joint, aspect: Float) = p.visible && hypot((p.x - x) * aspect, p.y - y) <= radius
}
data class Sample(val time: Long, val points: List<Joint>, val aspect: Float, val multiple: Boolean = false, val world: List<Joint> = emptyList()) {
    fun joint(i: Int) = points.getOrNull(i)?.takeIf { it.visible }
    fun knee(): Int? {
        val ids = listOf(listOf(23,25,27), listOf(24,26,28))
            .maxBy { side -> side.minOf { joint(it)?.confidence ?: 0f } }
        val (a, b, c) = ids.map { joint(it) ?: return null }
        val ax = (a.x-b.x)*aspect
        val ay = a.y-b.y
        val cx = (c.x-b.x)*aspect
        val cy = c.y-b.y
        val length = hypot(ax,ay)*hypot(cx,cy)
        if (length < 1e-6f) return null
        return Math.toDegrees(acos(((ax*cx+ay*cy)/length).coerceIn(-1f,1f)).toDouble()).roundToInt()
    }
    fun inside(target: Target): Boolean? {
        val feet = listOfNotNull(joint(27),joint(28))
        if (feet.any { target.contains(it,aspect) }) return true
        return if (feet.size == 2) false else null
    }
}

/** Count visible changes in the projected angle, never assign a squat quality grade.
 * Two consecutive low samples suppress spikes. Gaps break a partial movement. */
fun cycles(angles: List<Int?>, times: List<Long>): List<Int> {
    require(angles.size == times.size)
    val sorted = angles.filterNotNull().sorted()
    if (sorted.size < 5) return emptyList()
    val low = sorted[(sorted.lastIndex * .1).roundToInt()]
    val high = sorted[(sorted.lastIndex * .9).roundToInt()]
    val span = high - low
    if (span < 35) return emptyList()
    val raised = high - span * .20
    val lowered = low + span * .25
    val returns = mutableListOf<Int>()
    var ready = false
    var bent = false
    var lowRun = 0
    angles.forEachIndexed { i, angle ->
        if (angle == null || (i > 0 && times[i]-times[i-1] > 500)) {
            ready = false
            bent = false
            lowRun = 0
        }
        if (angle == null) return@forEachIndexed
        if (angle >= raised) {
            if (ready && bent) returns.add(i)
            ready = true
            bent = false
        }
        lowRun = if (ready && angle <= lowered) lowRun+1 else 0
        if (lowRun >= 2) bent = true
    }
    return returns
}

fun cycleIndices(samples: List<Sample>) = cycles(samples.map { it.knee() },samples.map { it.time })

// A missing ankle breaks the chain. A new entry needs two outside and two inside samples.
fun entries(samples: List<Sample>, target: Target): List<Long> {
    val times = mutableListOf<Long>()
    var outside = 0
    var inside = 0
    samples.forEachIndexed { i, s ->
        if (i > 0 && s.time - samples[i-1].time > 500) { outside = 0; inside = 0 }
        when (s.inside(target)) {
            null -> { outside = 0; inside = 0 }
            false -> { outside++; inside = 0 }
            true -> {
                inside++
                if (inside == 2 && outside >= 2) times.add(samples[i-1].time)
                if (inside >= 2) outside = 0
            }
        }
    }
    return times
}

const val REVIEW_CAPACITY = 360
const val CLIP_LIMIT_US = 60_000_000L

fun sparseIndex(pts: List<Long>): List<Long> {
    val sorted = pts.filter { it in 0L until CLIP_LIMIT_US }.distinct().sorted()
    if (sorted.size <= REVIEW_CAPACITY) return sorted
    return (0 until REVIEW_CAPACITY).map { sorted[(it * (sorted.lastIndex.toDouble() / (REVIEW_CAPACITY - 1))).roundToInt()] }
}

// Conservative review eligibility for this prototype, not an athlete quality score.
fun canReview(visible: Int, total: Int, multiple: Boolean=false) = !multiple && visible >= 5 && visible * 2 >= total
