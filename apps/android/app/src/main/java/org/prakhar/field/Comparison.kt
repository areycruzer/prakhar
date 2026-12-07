package org.prakhar.field

import kotlin.math.abs

/** Align comparable angle traces while retaining the original timestamps of both clips. */
fun alignTraces(a: List<Int?>, b: List<Int?>): Map<Int, Int> {
    if (a.size !in 5..REVIEW_CAPACITY || b.size !in 5..REVIEW_CAPACITY || a.any { it == null } || b.any { it == null }) return emptyMap()
    val cost = Array(a.size + 1) { DoubleArray(b.size + 1) { Double.POSITIVE_INFINITY } }
    cost[0][0] = 0.0
    for (i in 1..a.size) for (j in 1..b.size) {
        if (abs(i.toDouble()/a.size - j.toDouble()/b.size) > .24) continue
        cost[i][j] = abs(a[i-1]!! - b[j-1]!!) + minOf(cost[i-1][j-1], cost[i-1][j], cost[i][j-1])
    }
    if (!cost.last().last().isFinite()) return emptyMap()
    var i = a.size
    var j = b.size
    val result = mutableMapOf<Int, Int>()
    while (i > 0 && j > 0) {
        result[i-1] = j-1
        val diagonal = cost[i-1][j-1]
        val up = cost[i-1][j]
        val left = cost[i][j-1]
        when {
            diagonal <= up && diagonal <= left -> { i--; j-- }
            up <= left -> i--
            else -> j--
        }
    }
    return result
}

fun elapsedReferenceIndex(now: List<Sample>, reference: List<Sample>, index: Int): Int? {
    val elapsed = (now.getOrNull(index)?.time ?: return null) - now.first().time
    val origin = reference.firstOrNull()?.time ?: return null
    return reference.indices.minByOrNull { abs(reference[it].time - origin - elapsed) }
}

data class PhaseMarks(val out: Int? = null, val back: Int? = null) {
    fun valid(size: Int): Boolean = out != null && back != null && out in 0 until size && back in 0 until size && out < back
}

/** Map only the same coach-confirmed interval. Preserve the media clock outside the overlay. */
fun alignRecovery(athlete: List<Sample>, reference: List<Sample>, a: PhaseMarks, b: PhaseMarks): Map<Int, Int> {
    if (!a.valid(athlete.size) || !b.valid(reference.size)) return emptyMap()
    val start = requireNotNull(a.out)
    val initial = requireNotNull(b.out)
    val end = requireNotNull(a.back)
    val final = requireNotNull(b.back)
    val from = athlete.subList(start,end+1)
    val to = reference.subList(initial,final+1)
    if (from.any { it.multiple || (it.joint(27)==null && it.joint(28)==null) } ||
        to.any { it.multiple || (it.joint(27)==null && it.joint(28)==null) }) return emptyMap()
    if ((from+to).any { it.aspect <= 0 }) return emptyMap()
    val bend = alignTraces(from.map { it.knee() },to.map { it.knee() })
    if (bend.isNotEmpty()) return bend.mapKeys { it.key+start }.mapValues { it.value+initial }
    val toTimes=to.map { it.time-to.first().time }
    val lengthA=(from.last().time-from.first().time).takeIf { it>0 } ?: return emptyMap()
    val lengthB=toTimes.last().takeIf { it>0 } ?: return emptyMap()
    return from.indices.associate { i ->
        val matched=(from[i].time-from.first().time).toDouble()/lengthA*lengthB
        i+start to (to.indices.minBy { abs(toTimes[it]-matched) }+initial)
    }
}
