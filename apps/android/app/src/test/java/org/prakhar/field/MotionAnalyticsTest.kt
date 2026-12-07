package org.prakhar.field

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class MotionAnalyticsTest {
    private fun frame(ms: Long, degrees: Int = 90, aspect: Float = 2f, confidence: Float = .9f): Sample {
        val points = MutableList(33) { Joint(0f, 0f, 0f) }
        val radians = Math.toRadians(degrees.toDouble())
        points[23] = Joint(.50f, .30f, .9f)
        points[25] = Joint(.50f, .50f, confidence)
        points[27] = Joint(.50f + .2f * sin(radians).toFloat() / aspect, .50f - .2f * cos(radians).toFloat(), .9f)
        points[11] = Joint(.20f, .20f, .9f)
        points[13] = Joint(.20f, .45f, .9f)
        points[15] = Joint(.35f, .45f, .9f)
        return Sample(ms, points, aspect)
    }

    private fun report(angles: List<Int>) =
        MotionAnalytics.analyse(angles.mapIndexed { i, value -> frame(i * 100L, value) }, 4)

    @Test fun anglesUseImageAspectAndKeepSidesSeparate() {
        val report = report(List(10) { 45 })
        assertEquals(45.0, report.metrics.single { it.name == "Left knee median" }.value, .01)
        assertFalse(report.metrics.any { it.name.startsWith("Right") })
        assertEquals(0.0, report.traces.single { it.name == "Right knee" }.coverage, .0)
        assertTrue(MotionAnalytics.liveLabel(frame(0, 45), 4).contains("L 45°"))
    }

    @Test fun isolatedExtremeDoesNotDefineSpan() {
        val report = report(listOf(90, 90, 90, 30, 90, 90, 90, 90, 90, 90))
        assertEquals(.0, report.metrics.single { it.name == "Left knee span" }.value, .01)
    }

    @Test fun lowVisibilitySuppressesOnlyTheAffectedSummary() {
        val frames = List(12) { frame(it * 100L, confidence = if (it < 5) .8f else .59f) }
        val result = MotionAnalytics.analyse(frames, 4)
        assertFalse(result.metrics.any { it.name.contains("knee") })
        assertTrue(result.metrics.any { it.name == "Left elbow median" })
        val trace = result.traces.single { it.name == "Left knee" }
        assertEquals(5, trace.visible)
        assertNull(trace.median)
        assertNull(trace.points.last())
    }

    @Test fun invalidInputsGiveReasonsInsteadOfMetrics() {
        val good = List(10) { frame(it * 100L) }
        val invalid = listOf(
            emptyList(), good.take(4), good + good.last(),
            good + frame(1200).copy(multiple = true),
            good + frame(1200).copy(aspect = Float.NaN),
            good + frame(1200).copy(aspect = .5f),
            good.map { it.copy(points = emptyList()) }
        )
        invalid.forEach { frames ->
            val report = MotionAnalytics.analyse(frames, 4)
            assertTrue(report.message.isNotBlank())
            assertTrue(report.metrics.isEmpty())
        }
    }

    @Test fun ratesUseRealTimeAndDoNotCrossGaps() {
        val times = listOf(0L, 80L, 210L, 300L, 400L, 500L, 600L, 690L, 800L)
        val frames = times.map { frame(it, 30 + (it / 10).toInt()) }
        val output = MotionAnalytics.analyse(frames, 4).metrics
        assertEquals(100.0, output.single { it.name == "Left knee rate" }.value, .01)
        val sparse = frames.mapIndexed { i, sample -> sample.copy(time = i * 600L) }
        assertFalse(MotionAnalytics.analyse(sparse, 4).metrics.any { it.unit == "°/s" })
    }

    @Test fun adaptiveReviewIgnoresLowerBody() {
        val frames = List(10) { frame(it * 100L) }
        val result = MotionAnalytics.analyse(frames, 5)
        val upper = MotionAnalytics.analyse(frames.map { it.copy(points = it.points.take(17)) }, 5)
        assertEquals(result, upper)
        assertEquals(90.0, result.metrics.single { it.name == "Left elbow median" }.value, .01)
        assertTrue(MotionAnalytics.liveLabel(frames.first(), 5).startsWith("Elbows"))
    }

    @Test fun returnTimingNeedsUnbrokenSameSideEvidence() {
        val angles = listOf(160, 140, 95, 95, 160, 160, 130, 100, 100, 160)
        val good = report(angles)
        assertEquals(.5, good.metrics.single { it.name == "Left knee cycle time" }.value, .001)
        val gap = angles.mapIndexed { i, angle -> frame(i * 100L + if (i >= 5) 900L else 0L, angle) }
        assertFalse(MotionAnalytics.analyse(gap, 4).metrics.any { it.unit == "s" })
    }
}
