package org.prakhar.field.ar

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class ImagePoint(val x: Float, val y: Float)

internal data class FloorPoint(val x: Float, val y: Float, val z: Float) {
    operator fun plus(other: FloorPoint) = FloorPoint(x + other.x, y + other.y, z + other.z)
    operator fun times(scale: Float) = FloorPoint(x * scale, y * scale, z * scale)
    fun length() = sqrt(x * x + y * y + z * z)
}

/** ARCore transforms the origin and both axes of the CPU image for the current viewport. */
internal class ImageToViewport(private val axes: FloatArray) {
    fun apply(point: ImagePoint) = ImagePoint(
        axes[0] + point.x * (axes[2] - axes[0]) + point.y * (axes[4] - axes[0]),
        axes[1] + point.x * (axes[3] - axes[1]) + point.y * (axes[5] - axes[1])
    )

    // Image rotation uses y down. OpenGL normalized viewport uses y up.
    val valid: Boolean = axes.all { it.isFinite() } &&
        abs((axes[2]-axes[0]) * (axes[5]-axes[1]) - (axes[3]-axes[1]) * (axes[4]-axes[0])) > .001f

    val quarterTurn = (atan2(axes[1] - axes[3], axes[2] - axes[0]) / (Math.PI / 2))
        .takeIf { it.isFinite() }?.roundToInt()?.mod(4) ?: 0
}

internal fun toRawImage(point: ImagePoint, quarterTurn: Int) = when (quarterTurn) {
    1 -> ImagePoint(point.y, 1f - point.x)
    2 -> ImagePoint(1f - point.x, 1f - point.y)
    3 -> ImagePoint(1f - point.y, point.x)
    else -> point
}

internal class CameraIntrinsicsSnapshot(
    private val dimensions: IntArray,
    private val focalLength: FloatArray,
    private val principalPoint: FloatArray
) {
    fun matches(width: Int, height: Int) = dimensions[0] == width && dimensions[1] == height &&
        focalLength.all { it.isFinite() && it > 0f } && principalPoint.all { it.isFinite() }

    fun ray(point: ImagePoint) = FloorPoint(
        (point.x * dimensions[0] - principalPoint[0]) / focalLength[0],
        -(point.y * dimensions[1] - principalPoint[1]) / focalLength[1],
        -1f
    )
}

/** Intersect a camera ray already transformed into the target's local coordinate system. */
internal fun projectToFloor(origin: FloorPoint, ray: FloorPoint): FloorPoint? {
    if (!origin.length().isFinite()) return null
    val length = ray.length()
    if (!length.isFinite() || length < 1e-6f || origin.y <= 0.1f) return null
    if (ray.y / length > -.15f) return null // Near-parallel rays are too sensitive.
    val scale = -origin.y / ray.y
    if (!scale.isFinite() || scale <= 0f || scale * length > 6f) return null
    return origin + ray * scale
}

internal const val TARGET_RADIUS_M = .25f
internal const val CHECK_DISTANCE_M = .50f

internal fun isFloorCheckValid(checkInTarget: FloorPoint) =
    abs(checkInTarget.y) <= .035f &&
        abs(hypot(checkInTarget.x, checkInTarget.z) - CHECK_DISTANCE_M) <= .08f

internal fun insideTarget(point: FloorPoint): Boolean? {
    val distance = hypot(point.x, point.z)
    if (!distance.isFinite()) return null
    // Points near the boundary need an explicit coach decision.
    if (abs(distance - TARGET_RADIUS_M) <= .035f) return null
    return distance < TARGET_RADIUS_M
}

internal fun isPoseFresh(frameNanos: Long, sampleNanos: Long, shiftMeters: Float, rotationCosine: Float) =
    frameNanos - sampleNanos in 0..280_000_000L &&
        shiftMeters in 0f..0.08f && abs(rotationCosine) in .9986f..1.0001f

/** Two stable observations on either side are required for an entry proposal. */
internal class EntryProposals {
    private val observed = mutableListOf<Long>()
    val entriesMillis: List<Long> get() = observed
    private var lastProcessedMillis: Long? = null
    private var outside = 0
    private var inside = 0
    private var lastMillis = Long.MIN_VALUE
    private var firstInsideMillis = 0L

    fun gap() {
        outside = 0
        inside = 0
        lastMillis = Long.MIN_VALUE
    }

    fun observe(timeMillis: Long, isInside: Boolean?) {
        if (lastProcessedMillis?.let { timeMillis <= it } == true) return
        lastProcessedMillis = timeMillis
        if (lastMillis != Long.MIN_VALUE && (timeMillis < lastMillis || timeMillis - lastMillis > 450)) gap()
        lastMillis = timeMillis
        when (isInside) {
            null -> gap()
            false -> {
                outside = (outside + 1).coerceAtMost(2)
                inside = 0
            }
            true -> {
                if (inside == 0) firstInsideMillis = timeMillis
                inside = (inside + 1).coerceAtMost(3)
                if (inside == 2) {
                    if (outside >= 2 && observed.size < 1000) observed.add(firstInsideMillis)
                    outside = 0
                }
            }
        }
    }
}

/** Avoid joining a large position/scale jump to the previous athlete's sequence. */
internal class TorsoContinuity {
    private data class Torso(val x: Float, val y: Float, val extent: Float, val time: Long)
    private var previous: Torso? = null

    fun reset() { previous = null }

    fun accept(points: List<ImagePoint>, timeMillis: Long): Boolean {
        val x = points.map { it.x }.average().toFloat()
        val y = points.map { it.y }.average().toFloat()
        val extent = points.maxOf { hypot(it.x - x, it.y - y) }
        val last = previous
        previous = Torso(x, y, extent, timeMillis)
        if (last == null || (timeMillis - last.time) !in 1..450L) return false
        if (extent <= .005f || last.extent <= .005f) return false
        return extent / last.extent in .55f..1.8f &&
            hypot(x - last.x, y - last.y) <= maxOf(.12f, .8f * last.extent)
    }
}
