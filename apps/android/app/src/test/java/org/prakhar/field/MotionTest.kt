package org.prakhar.field

import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    private fun foot(time: Long,x: Float,hidden: Boolean = false): Sample {
        val p = MutableList(33){ Joint(.2f,.2f,0f) }
        p[27] = Joint(x,.5f,if (hidden) .1f else 1f)
        p[28] = Joint(.9f,.5f,1f)
        return Sample(time,p,1f)
    }
    private val target=Target(.5f,.5f)
    @Test fun twoOutsideThenTwoInside() {
        val list=listOf(.8f,.8f,.5f,.5f,.5f,.7f,.7f,.5f,.5f).mapIndexed { i,x -> foot(i*100L,x) }
        assertEquals(listOf(200L,700L),entries(list,target))
    }
    @Test fun hiddenAndGapsBreakSequence() {
        val outside=listOf(foot(0,.8f),foot(100,.8f))
        assertTrue(entries(outside+listOf(foot(200,.5f,true),foot(300,.5f),foot(400,.5f)),target).isEmpty())
        assertTrue(entries(outside+listOf(foot(800,.5f),foot(900,.5f)),target).isEmpty())
    }
    @Test fun lowConfidenceGivesUnknown() {
        assertNull(foot(10,.5f,true).inside(target))
        assertNull(foot(10,.5f).knee())
    }
    @Test fun targetMatchesRenderedCircle() {
        assertFalse(target.contains(Joint(.6f,.5f,1f),2f))
        assertTrue(target.contains(Joint(.6f,.5f,1f),1f))
    }
    @Test fun noInventedTimes() {
        assertEquals(listOf(0L,123L,214L),sparseIndex(listOf(214L,0L,123L,0L,-1L,60_000_000L)))
        assertEquals(65,sparseIndex((0L..64L).map { it*200000 }).size)
        val full=(0L..1999L).map { it*30000 }
        val idx=sparseIndex(full)
        assertEquals(360,idx.distinct().size)
        assertEquals(full.last(),idx.last())
        assertTrue(full.containsAll(idx))
    }
    @Test fun countCompleteVisibleCyclesOnly() {
        fun count(vararg a: Int?) = cycles(a.toList(),a.indices.map { it*100L }).size
        assertEquals(2,count(160,113,115,160,117,110,160,110,111))
        assertEquals(0,count(100,160,100,90,null,160))
        assertEquals(0,count(172,168,171,167,170,172))
        assertEquals(0,count(174,173,85,170,165,174))
        assertTrue(cycles(listOf(165,116,111,160,170), listOf(0L,100L,200L,1500L,1600L)).isEmpty())
    }
    @Test fun sparseFalseDetectionsCannotBeSaved() {
        assertFalse(canReview(3,50))
        assertFalse(canReview(20,30,true))
        assertFalse(canReview(0,45))
        assertFalse(canReview(4,4))
        assertTrue(canReview(65,65))
    }
    @Test fun planarAngle() {
        val p=MutableList(33) { Joint(.1f,.3f,0f) }
        p[23]=Joint(.1f,.1f,1f)
        p[25]=Joint(.1f,.6f,1f)
        p[27]=Joint(.35f,.1f,1f)
        assertEquals(45,Sample(0,p,2f).knee())
        p[25]=Joint(.1f,.6f,.59f)
        assertNull(Sample(0,p,2f).knee())
    }
}
