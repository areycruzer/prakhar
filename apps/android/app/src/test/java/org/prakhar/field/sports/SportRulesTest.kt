package org.prakhar.field.sports

import org.junit.Assert.*
import org.junit.Test

class SportRulesTest {
    private fun sport(id: String) = sports.single { it.id == id }

    @Test fun allSixteenAcceptTheirFixtures() {
        assertEquals(16, sports.map(Sport::id).distinct().size)
        for (sport in sports) {
            val fixture = sport.fixture()
            assertTrue(sport.id, fixture.isNotEmpty())
            fixture.forEachIndexed { position, values ->
                assertNull(sport.id, sport.error(values, fixture.filterIndexed { i, _ -> i != position }))
            }
            assertNotEquals(sport.id, "", sport.result(fixture).value)
            assertNotEquals(sport.id, "", sport.result(emptyList()).value)
        }
    }

    @Test fun independentTimingResultsKeepPacingSeparateFromElapsedTime() {
        val sport = sport("athletics")
        val (old, current) = sport.fixture()
        assertEquals("12 s", sport.result(listOf(old)).value)
        assertEquals("4 s", sport.result(listOf(current)).value)
        assertTrue(sport.result(listOf(current)).detail.contains("160 s total"))
        assertNotNull(sport.error(current + ("finish" to "1"), emptyList()))
    }

    @Test fun timedBadmintonUsesDeadlineAndKeepsHiddenFeedUnresolved() {
        val sport = sport("badminton")
        val values = sport.fixture()
        assertEquals("8 / 10", sport.result(values).value)
        val changed = values.toMutableList()
        changed[0] = changed.first() + ("call" to "Unresolved")
        assertEquals("7 / 9", sport.result(changed).value)
        assertTrue(sport.result(changed).detail.contains("1 unresolved"))
        assertNotNull(sport.error(values.first() + ("feed" to "02"), values.drop(1)))
    }

    @Test fun cricketCorrectionPreservesDenominator() {
        val sport = sport("cricket")
        val before = sport.fixture()
        val after = before.mapIndexed { i, row -> if (i == 7) row + ("call" to "Outside") else row }
        assertEquals("8 / 12", sport.result(before).value)
        assertEquals("7 / 12", sport.result(after).value)
        assertNotNull(sport.flag(after[7], after, 7))
        assertTrue(bounceInside(65.0, 77.0))
        assertFalse(bounceInside(65.1, 77.0))
    }

    @Test fun footballRequiresControlBySameUnitBeyondLine() {
        val sport = sport("football")
        val data = sport.fixture()
        assertEquals("7 / 10", sport.result(data).value)
        assertFalse(footballEscape(data.first() + ("same" to "No")))
        assertFalse(footballEscape(data.first() + ("end" to "55")))
        assertFalse(footballEscape(data.first() + ("start" to "65")))
    }

    @Test fun hockeyWithholdsMislinkedReception() {
        val sport = sport("hockey")
        val data = sport.fixture()
        assertEquals("2 / 3", sport.result(data).value)
        val changed = data.mapIndexed { i, row -> if (i == 0) row + ("linked" to "P03") else row }
        assertEquals("1 / 2", sport.result(changed).value)
        assertNotNull(sport.flag(changed.first(), changed, 0))
    }

    @Test fun swimmingRefusesMixedConditions() {
        val sport = sport("swimming")
        val data = sport.fixture()
        assertEquals("18.9 s", sport.result(data).value)
        assertEquals("Mixed", sport.result(data + (data.first() + ("pool" to "50 m"))).value)
    }

    @Test fun everyServeHasOneRotation() {
        val sport = sport("volleyball")
        val data = sport.fixture()
        assertNotNull(sport.error(data.first() + ("rotation" to "R5"), data))
        assertEquals("2 / 4", sport.result(data).value)
    }

    @Test fun gymnasticsKeepsIntentionalHoldsAndBlocksOverlap() {
        val sport = sport("gymnastics")
        val data = sport.fixture()
        assertEquals("3 / 4", sport.result(data).value)
        assertNotNull(sport.error(data.first() + ("end" to "7"), data.drop(1)))
    }

    @Test fun tableTennisFaultCountsAsMissAndUnseenWaits() {
        val sport = sport("table-tennis")
        assertEquals("2 / 4", sport.result(sport.fixture()).value)
        assertTrue(sport.result(sport.fixture()).detail.contains("1 unresolved"))
    }

    @Test fun basketballExcludesDeadBalls() {
        val sport = sport("basketball")
        assertEquals("2 / 4", sport.result(sport.fixture()).value)
        assertTrue(sport.result(sport.fixture()).detail.contains("1 excluded"))
    }

    @Test fun kabaddiFlagsDiscontinuousOfficialScore() {
        val sport = sport("kabaddi")
        val data = sport.fixture()
        assertEquals("2 / 4", sport.result(data).value)
        val changed = data.mapIndexed { i, row -> if (i == 1) row + ("beforeUs" to "0") else row }
        assertNotNull(sport.flag(changed[1], changed, 1))
        assertTrue(sport.result(changed).detail.contains("1 unresolved"))
    }

    @Test fun handballKeepsNonShotsInRateAndOutOfTimeAverage() {
        val sport = sport("handball")
        val stats = sport.result(sport.fixture())
        assertEquals("2 / 4", stats.value)
        assertTrue(stats.detail.contains("5.35 s"))
    }

    @Test fun wrestlingPreservesAnUnreconciledOfficialResult() {
        val sport = sport("wrestling")
        val data = sport.fixture()
        assertEquals("1 / 2", sport.result(data).value)
        val corrected = listOf(data.first(), data.last() + ("otherTotal" to "4"))
        assertEquals("2 / 2", sport.result(corrected).value)
    }

    @Test fun boxingRequiresReasonAndKeepsRestSeparate() {
        val sport = sport("boxing")
        val data = sport.fixture()
        assertEquals("2 / 3", sport.result(data).value)
        assertTrue(sport.result(data).detail.contains("330 s supervised · 120 s scheduled rest"))
        assertNotNull(sport.error(data[1] + ("reason" to ""), listOf(data[0])))
    }

    @Test fun judoReportsVerificationWithoutDroppingPendingMatch() {
        val sport = sport("judo")
        assertEquals("2 / 3", sport.result(sport.fixture()).value)
        assertNotNull(sport.flag(sport.fixture()[1], sport.fixture(), 1))
    }

    @Test fun archerySeparatesAttendanceAndResultCoverage() {
        val sport = sport("archery")
        val data = sport.fixture()
        assertEquals("2 / 3", sport.result(data).value)
        assertTrue(sport.result(data).detail.contains("3 attended of 4 meets"))
        assertNotNull(sport.error(data[2] + ("score" to "455"), emptyList()))
        assertEquals("", sport.sanitized(data[0] + ("attendance" to "Absent")).getValue("score"))
    }

    @Test fun acceptsOnlyAnExplicitArchivedMotionReference() {
        val id = "063b4933-e84d-4bc4-a616-0cc943ecfd87"
        assertEquals(MotionEvidence(id, 3400), motionEvidence("Motion review $id · 3400 ms"))
        assertNull(motionEvidence("Motion review ../source · 3400 ms"))
        assertNull(motionEvidence("Motion review $id · -1 ms"))
        assertNull(motionEvidence("AR retest with no archived clip"))
    }

    private fun tcx(sport: String = "Running", distance: Int = 400): String =
        """<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2">
           <Activities><Activity Sport="$sport">
           <Lap><TotalTimeSeconds>74.03</TotalTimeSeconds><DistanceMeters>$distance</DistanceMeters></Lap>
           <Lap><TotalTimeSeconds>85.97</TotalTimeSeconds><DistanceMeters>400</DistanceMeters></Lap>
           </Activity></Activities></TrainingCenterDatabase>"""

    @Test fun parsesTwoTrackLapsAndStripsPrivateMetadata() {
        val result = Timing.read(tcx().byteInputStream())
        assertEquals(mapOf("first" to "74.03", "finish" to "160", "method" to "TCX import"), result)
    }

    @Test fun rejectsWrongSportDistanceAndEntityDeclarations() {
        for (bad in listOf(tcx(sport = "Biking"), tcx(distance = 100),
            """<!DOCTYPE log [<!ENTITY test "untrusted">]>""" + tcx(), "", "not xml")) {
            assertTrue(runCatching { Timing.read(bad.byteInputStream()) }.isFailure)
        }
    }
}
