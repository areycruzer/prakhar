package org.prakhar.field.assessment

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AssessmentProtocolTest {
    private val today = LocalDate.parse("2026-12-05")
    private val common = mapOf(
        "athlete" to "ATH-05", "day" to "2026-12-04", "state" to "CONFIRMED",
        "sport" to "Athletics", "assessor" to "COACH-2", "protocol" to "Training v1",
        "surface" to "Dry track", "note" to "Recorded by an observer"
    )
    private val complete = mapOf(
        "jump" to mapOf("value" to "206.20", "landing" to "Nearer heel", "line" to "Clear"),
        "shuttle" to mapOf("value" to "19.6", "legs" to "6", "turns" to "5", "rule" to "Line touch"),
        "100m" to mapOf("value" to "16", "start" to "Signal", "lane" to "4", "evidence" to "Both ends confirmed"),
        "throw" to mapOf("value" to "6.9", "mass" to "2", "style" to "Standing chest", "impact" to "First impact"),
        "800m" to mapOf("value" to "160", "lap1" to "74", "lap2" to "86", "course" to "2 × 400 m", "runner" to "14"),
        "squat" to mapOf("value" to "12", "depth" to "Bench touch", "support" to "Independent", "tempo" to "Steady", "partial" to "2"),
        "balance" to mapOf("value" to "19", "side" to "Left", "aids" to "Trainers", "eyes" to "Open", "cap" to "25", "resets" to "1"),
        "push" to mapOf("value" to "8", "support" to "Adapted", "depth" to "Block touch to extension", "partial" to "3"),
        "10m" to mapOf("value" to "2.23", "trigger" to "Beam", "stance" to "Standing", "finish" to "Torso through beam"),
        "vertical" to mapOf("value" to "41", "type" to "Static", "arms" to "Fixed"),
        "bowling" to mapOf("value" to "360", "arm" to "Left", "view" to "Side", "back" to "400", "front" to "760"),
        "footwork" to mapOf("value" to "1.24", "corner" to "Front right", "base" to "Centre mark", "plant" to "Both visible")
    )

    private fun station(id: String) = assessmentStations.first { it.id == id }
    private fun attempt(id: String) = common + complete.getValue(id) + ("method" to station(id).methods.first())
    private fun check(id: String, overrides: Map<String, String> = emptyMap(), revise: Boolean = false) =
        validateAttempt(station(id), attempt(id) + overrides, revise, today)

    @Test fun allTwelveStationsTakeAnExplicitUnitAndEvidence() {
        assertEquals(complete.keys, assessmentStations.map { it.id }.toSet())
        for (id in complete.keys) {
            assertNull("Confirmed $id", check(id))
            assertNotNull("Missing evidence $id", check(id, mapOf("note" to "")))
            assertNotNull("Invalid source $id", check(id, mapOf("method" to "Unverified estimate")))
        }
    }

    @Test fun incompleteStationsStayOutOfConfirmedResults() {
        assertNotNull(check("jump", mapOf("line" to "Foul")))
        assertNotNull(check("shuttle", mapOf("turns" to "4")))
        assertNotNull(check("100m", mapOf("evidence" to "Finish only")))
        assertNotNull(check("throw", mapOf("impact" to "Bounce only")))
        assertNotNull(check("footwork", mapOf("plant" to "Uncertain")))
        assertNull(check("throw", mapOf("impact" to "Unclear", "state" to "REVIEW")))
    }

    @Test fun lapsAndContactTimeLedgerNeedConsistentTimes() {
        assertNotNull(check("800m", mapOf("lap1" to "75")))
        assertNotNull(check("800m", mapOf("lap1" to "")))
        assertNull(check("800m", mapOf("lap1" to "", "lap2" to "")))
        assertNotNull(check("bowling", mapOf("release" to "700")))
        assertNotNull(check("bowling", mapOf("release" to "900", "follow" to "890")))
        assertNotNull(check("bowling", mapOf("value" to "190")))
    }

    @Test fun validZeroForARepCountCannotRepresentAMissingMeasurement() {
        assertNull(check("squat", mapOf("value" to "0")))
        assertNotNull(check("push", mapOf("value" to "3.8")))
        assertNotNull(check("balance", mapOf("value" to "29")))
        assertNotNull(check("10m", mapOf("value" to "NaN")))
        assertNotNull(check("100m", mapOf("value" to "0")))
        assertNull(check("10m", mapOf("value" to "2,2")))
        assertNotNull(check("push", mapOf("state" to "ABSENT")))
        assertNull(check("push", mapOf("state" to "ABSENT", "value" to "")))
    }

    @Test fun differentMethodsVenueAndProtocolNeverShareAPersonalBest() {
        val run = station("800m")
        val initial = attempt("800m")
        val compared = comparableSetup(run, initial)
        assertEquals(compared, comparableSetup(run, initial + mapOf("lap1" to "78", "lap2" to "82")))
        assertNotEquals(compared, comparableSetup(run, initial + ("method" to "Electronic timing")))
        assertNotEquals(compared, comparableSetup(run, initial + ("surface" to "Indoor")))
        assertNotEquals(compared, comparableSetup(run, initial + ("protocol" to "V2")))
        assertEquals(159.0, bestResult(run, listOf(160.0, 159.0)))
        assertNull(bestResult(station("bowling"), listOf(400.0, 380.0)))
    }

    @Test fun correctionAndPseudonymConstraints() {
        assertEquals("ATH-54", athleteCode(" ath-54 "))
        assertNull(athleteCode("Full Name"))
        assertNotNull(check("800m", mapOf("day" to "2026-12-06")))
        assertNotNull(check("800m", revise = true))
        assertNull(check("800m", mapOf("reason" to "Correction from timing slip"), revise = true))
    }
}
