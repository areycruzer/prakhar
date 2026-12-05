package org.prakhar.field

import kotlin.math.*

data class Joint(val x: Float, val y: Float, val confidence: Float) {
    val visible get() = confidence >= .6f && x in 0f..1f && y in 0f..1f
}
data class Target(val x: Float, val y: Float, val radius: Float = .13f) {
    fun contains(p: Joint, aspect: Float) = p.visible && hypot((p.x - x) * aspect, p.y - y) <= radius
}
data class Sample(val time: Long, val points: List<Joint>, val aspect: Float, val multiple: Boolean = false) {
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

fun reps(angles: List<Int?>): Int {
    var ready = false
    var bent = false
    var count = 0
    angles.forEach { angle ->
        when {
            angle == null -> { ready = false; bent = false }
            angle >= 155 -> { if (ready && bent) count++; ready = true; bent = false }
            ready && angle <= 105 -> bent = true
        }
    }
    return count
}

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

fun sparseIndex(pts: List<Long>): List<Long> {
    val sorted = pts.filter { it in 0L until 15_000_000L }.distinct().sorted()
    if (sorted.size <= 90) return sorted
    return (0 until 90).map { sorted[(it * (sorted.lastIndex/89.0)).roundToInt()] }
}

// Conservative review eligibility for this prototype, not an athlete quality score.
fun canReview(visible: Int, total: Int) = visible >= 5 && visible * 2 >= total
