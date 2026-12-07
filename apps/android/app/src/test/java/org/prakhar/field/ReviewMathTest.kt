package org.prakhar.field

import org.junit.Assert.*
import org.junit.Test

class ReviewMathTest {
    private val corners = listOf(XY(.2,.2),XY(.7,.2),XY(.9,.8),XY(.1,.8))

    @Test fun validatesAnIndependentGroundPointAndRejectsOutside() {
        val floor = requireNotNull(FloorCalibration.fit(corners,2.0,3.0))
        assertEquals(0.0,floor.midpointError(XY(.4692307692,.4307692307))!!,.00001)
        assertTrue(floor.midpointError(XY(.55,.55))!!>.05)
        assertEquals(2.0,floor.ground(corners[3])!!.distance(floor.ground(corners[2])!!),1e-8)
        assertNull(floor.within(XY(.99,.99)))
    }

    @Test fun invalidMarkerOrderOrDimensionsFail() {
        assertNull(FloorCalibration.fit(listOf(corners[0],corners[2],corners[1],corners[3]),2.0,3.0))
        assertNull(FloorCalibration.fit(corners,0.0,3.0))
    }

    @Test fun alignmentKeepsOriginalTimeBaseAndRejectsMissingData() {
        val a=listOf(170,165,130,100,120,158,170)
        val b=listOf(170,165,130,120,100,120,150,158,170)
        val aligned=alignTraces(a,b)
        assertEquals(4,aligned[3])
        assertTrue(alignTraces(a.mapIndexed { i, n -> n.takeUnless { i==3 } },b).isEmpty())
        val now=a.mapIndexed { i,_ -> Sample((200+i*100).toLong(),emptyList(),1f) }
        val ref=b.mapIndexed { i,_ -> Sample((500+i*70).toLong(),emptyList(),1f) }
        assertEquals(4,elapsedReferenceIndex(now,ref,3))
        assertEquals(780L,ref[4].time)
    }
}
