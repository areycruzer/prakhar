package org.prakhar.field.ar

import org.junit.Assert.*
import org.junit.Test

class CourtGeometryTest {
    @Test fun rawAndViewportCoordinatesShareTheSameRotationAndCrop() {
        val raw = ImagePoint(.22f, .35f)
        val upright = listOf(raw, ImagePoint(.65f, .22f), ImagePoint(.78f, .65f), ImagePoint(.35f, .78f))
        val transforms = listOf(
            floatArrayOf(-2f, 1f, 2f, 1f, -2f, -1f),
            floatArrayOf(2f, 1f, 2f, -1f, -2f, 1f),
            floatArrayOf(2f, -1f, -2f, -1f, 2f, 1f),
            floatArrayOf(-2f, -1f, -2f, 1f, 2f, -1f)
        )
        transforms.forEachIndexed { turn, values ->
            val transform = ImageToViewport(values)
            assertTrue(transform.valid)
            assertEquals(turn, transform.quarterTurn)
            val restored = toRawImage(upright[turn], turn)
            assertEquals(raw.x, restored.x, 1e-6f)
            assertEquals(raw.y, restored.y, 1e-6f)
            val screen = transform.apply(restored)
            assertEquals(upright[turn].x * 4f - 2f, screen.x, 1e-6f)
            assertEquals(1f - upright[turn].y * 2f, screen.y, 1e-6f)
        }
        assertFalse(ImageToViewport(FloatArray(6)).valid)
        assertFalse(ImageToViewport(floatArrayOf(Float.NaN, 0f, 1f, 0f, 0f, 1f)).valid)
    }

    @Test fun cameraRaysUseOpticalCenterAndReadoutDimensions() {
        val intrinsics = CameraIntrinsicsSnapshot(intArrayOf(640, 480), floatArrayOf(320f, 240f), floatArrayOf(320f, 240f))
        assertTrue(intrinsics.matches(640, 480))
        assertFalse(intrinsics.matches(480, 640))
        val center = intrinsics.ray(ImagePoint(.5f, .5f))
        assertEquals(0f, center.x, 1e-6f)
        assertEquals(0f, center.y, 1e-6f)
        assertEquals(-1f, center.z, 1e-6f)
        val bottom = intrinsics.ray(ImagePoint(.5f, 1f))
        assertEquals(FloorPoint(0f, 0f, -1f), projectToFloor(FloorPoint(0f, 1f, 0f), bottom))
    }

    @Test fun invalidOrDistantRaysNeverCountAsFloorHits() {
        val camera = FloorPoint(0f, 1f, 0f)
        assertNull(projectToFloor(camera, FloorPoint(0f, 0f, -1f)))
        assertNull(projectToFloor(camera, FloorPoint(0f, .5f, -1f)))
        assertNull(projectToFloor(camera, FloorPoint(0f, -.16f, -1f)))
        assertNull(projectToFloor(FloorPoint(0f, -.3f, 0f), FloorPoint(0f, -1f, -1f)))
        assertNull(projectToFloor(FloorPoint(Float.NaN, 1f, 0f), FloorPoint(0f, -1f, -1f)))
        assertEquals(FloorPoint(.5f, 0f, -2f), projectToFloor(camera, FloorPoint(.25f, -.5f, -1f)))
    }

    @Test fun testWitnessDistanceFloorHeightAndBoundary() {
        assertTrue(isFloorCheckValid(FloorPoint(.3f, 0f, .4f)))
        assertFalse(isFloorCheckValid(FloorPoint(.3f, .05f, .4f)))
        assertFalse(isFloorCheckValid(FloorPoint(.3f, 0f, .2f)))
        assertFalse(isFloorCheckValid(FloorPoint(0f, 0f, .60f)))
        assertEquals(true, insideTarget(FloorPoint(.11f, 0f, .11f)))
        assertEquals(false, insideTarget(FloorPoint(.5f, 0f, 0f)))
        assertNull(insideTarget(FloorPoint(.25f, 0f, 0f)))
        assertNull(insideTarget(FloorPoint(Float.NaN, 0f, 0f)))
    }

    @Test fun rejectsOldFutureMovedOrBadCameraSamples() {
        val frame = 1_000_000_000L
        assertTrue(isPoseFresh(frame, frame - 100_000_000L, .02f, .999f))
        assertFalse(isPoseFresh(frame, frame - 281_000_000L, .02f, .999f))
        assertFalse(isPoseFresh(frame, frame + 1, 0f, 1f))
        assertFalse(isPoseFresh(frame, frame, .12f, 1f))
        assertFalse(isPoseFresh(frame, frame, 0f, .98f))
        assertFalse(isPoseFresh(frame, frame, 0f, Float.POSITIVE_INFINITY))
    }

    @Test fun onlyNewStableTransitionsCreateProposals() {
        val tracker = EntryProposals()
        tracker.observe(0, false)
        tracker.observe(100, false)
        tracker.observe(200, true)
        tracker.observe(200, true)
        assertTrue(tracker.entriesMillis.isEmpty())
        tracker.observe(300, true)
        tracker.observe(400, true)
        assertEquals(listOf(200L), tracker.entriesMillis)
        tracker.observe(190, false)
        tracker.observe(500, false)
        tracker.observe(600, false)
        tracker.observe(700, true)
        tracker.observe(800, true)
        assertEquals(listOf(200L, 700L), tracker.entriesMillis)
    }

    @Test fun gapsAndUnknownFeetBreakAProposedTransition() {
        val tracker = EntryProposals()
        tracker.observe(0, false)
        tracker.observe(100, false)
        tracker.observe(200, null)
        tracker.observe(300, true)
        tracker.observe(400, true)
        tracker.observe(500, false)
        tracker.observe(600, false)
        tracker.observe(1200, true)
        tracker.observe(1250, true)
        assertTrue(tracker.entriesMillis.isEmpty())
        tracker.observe(1350, false)
        tracker.observe(1450, false)
        tracker.gap()
        tracker.observe(1550, true)
        tracker.observe(1650, true)
        assertTrue(tracker.entriesMillis.isEmpty())
    }

    @Test fun torsoContinuityRejectsJumpsAndReacquisitionGaps() {
        val initial = listOf(ImagePoint(.3f, .2f), ImagePoint(.4f, .2f), ImagePoint(.35f, .4f))
        val same = initial.map { it.copy(x = it.x+.01f) }
        val changed = initial.map { it.copy(x = it.x+.35f) }
        val subject = TorsoContinuity()
        assertFalse(subject.accept(initial, 0))
        assertTrue(subject.accept(same, 100))
        assertFalse(subject.accept(changed, 200))
        assertFalse(subject.accept(changed, 700))
        assertTrue(subject.accept(changed, 750))
    }
}
