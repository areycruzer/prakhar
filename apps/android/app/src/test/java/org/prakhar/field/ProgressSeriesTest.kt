package org.prakhar.field

import org.junit.Assert.*
import org.junit.Test
import org.prakhar.field.sports.sports

class ProgressSeriesTest {
    private val reading = Reading("Left knee span", 22.0, "°")
    private val base = TrainingRecord("a", 1, "motion/4", "Squat check", "Left tripod", "Camera",
        "portrait", listOf(reading), "details", true)

    @Test fun keepOnlyTheSameSetupDrillAndUnits() {
        val match = base.copy(key="b", time=2, setup="  LEFT   tripod ")
        val rows = listOf(match, base, base.copy(key="c", conditions="landscape"),
            base.copy(key="d", source="Clip"), base.copy(key="e", drill="motion/0"),
            base.copy(key="f", setup="Side"), base.copy(key="g", readings=listOf(reading.copy(unit="s"))),
            base.copy(key="h", readings=listOf(reading.copy(name="Right knee span"))))
        assertEquals(listOf("a","b"), comparable(rows, match, reading).map { it.first.key })
    }

    @Test fun noComparisonFromMissingTagsOrMixedConditions() {
        listOf(base.copy(setup=""), base.copy(conditions=null)).forEach { row ->
            assertEquals(1, comparable(listOf(row,row.copy(key="b")), row, reading).size)
        }
    }

    @Test fun selectionsKeepOriginalReviewIdsAndAllowAccessibleModes() {
        assertEquals(listOf(10,4,5), availableDrills(setOf("table-tennis")))
        assertEquals(listOf(4,5), availableDrills(setOf("judo")))
        assertEquals(listOf(0,2,4,5), availableDrills(setOf("football","badminton")))
        assertEquals(14, availableDrills(null).size)
    }

    @Test fun everySportUsesOnlyItsOwnConfirmedScoringRule() {
        assertEquals(16,sports.size)
        for (sport in sports) {
            assertTrue(sportReadings(sport, emptyList()).isEmpty())
            val result = sport.result(sport.fixture())
            val value = sportReadings(sport, sport.fixture()).first()
            assertEquals(result.label, value.name)
            when (sport.id) {
                "athletics" -> assertEquals(4.0,value.value,.00001)
                "swimming" -> assertEquals(18.895,value.value,.00001)
                else -> assertEquals(100.0 * result.numerator!! / result.denominator!!, value.value, .00001)
            }
        }
    }

    @Test fun unresolvedOrMixedObservationsNeverTurnIntoZeros() {
        val badminton=sports.first { it.id=="badminton" }
        val pending=badminton.fixture().first()+("call" to "Unresolved")
        assertTrue(sportReadings(badminton, listOf(pending)).isEmpty())
        assertEquals(80.0,sportReadings(badminton, badminton.fixture()+pending).first().value,.0001)
        val swim=sports.first { it.id=="swimming" }
        assertTrue(sportReadings(swim, swim.fixture()+(swim.fixture().first()+("pool" to "50 m"))).isEmpty())
    }
}
