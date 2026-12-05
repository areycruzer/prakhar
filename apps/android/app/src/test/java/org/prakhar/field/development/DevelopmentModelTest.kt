package org.prakhar.field.development

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DevelopmentModelTest {
    private val asha = exampleEvents().filter { it.athlete == "sample-asha" }
    private val noor = exampleEvents().filter { it.athlete == "sample-noor" }

    private fun added(base: List<Event>, kind: Kind, values: Map<String, String>): Event =
        Event("added-${base.size}", base.first().athlete, base.size + 1, kind, "2026-12-05", values)

    @Test fun exampleCorrectionRecalculatesGoalCueAndPreservesOriginal() {
        val stream = AthleteStream(asha)
        val case = stream.comparison!!
        assertEquals("9", case.retest!!.original["value"])
        assertEquals("8", case.retest.value!!.plain())
        assertEquals(true, case.reached)
        val cue = approvedCues.first()
        assertTrue(cueText(case, cue, false).contains("Retest 8 of 10"))
        assertTrue(cueText(case, cue, true).contains("दोबारा जाँच 10 में से 8"))
        assertFalse(cueText(case, cue, false).contains("Retest 9"))
    }

    @Test fun unrelatedConditionsAndUnknownScoresStayOutOfMatchedRetests() {
        val original = AthleteStream(asha).readings.last().original
        val mismatch = added(asha, Kind.MEASUREMENT, original.data + mapOf("value" to "10", "protocol" to "Different feeds"))
        val withMismatch = asha + mismatch
        assertEquals("asha-retest", AthleteStream(withMismatch).comparison!!.retest!!.original.id)
        val unresolved = added(withMismatch, Kind.REVIEW,
            mapOf("measurement" to "asha-retest", "decision" to "Unresolved", "value" to "8"))
        val revised = AthleteStream(withMismatch + unresolved)
        assertNull(revised.comparison!!.retest)
        assertNull(revised.comparison.reached)
    }

    @Test fun matchedSeriesChecksDirectionsAndBaselineDate() {
        val stream = AthleteStream(asha)
        val changed = asha.map { event ->
            if (event.kind == Kind.MEASUREMENT) event.copy(data = event.data + ("direction" to "Lower is better"))
            else event
        }
        val early = added(changed, Kind.MEASUREMENT, stream.readings.first().original.data + mapOf(
            "direction" to "Lower is better", "date" to "2026-11-05", "value" to "1"))
        val late = added(changed + early, Kind.MEASUREMENT, stream.readings.last().original.data + mapOf(
            "direction" to "Lower is better", "date" to "2026-11-27", "value" to "10"))
        val case = AthleteStream(changed + early + late).comparison!!
        assertEquals(late.id, case.retest!!.original.id)
        assertEquals(false, case.reached)
    }

    @Test fun makesIndependentAndOrderedAccessTransitions() {
        val request = "noor-request"
        val offer = mapOf("request" to request, "date" to "2026-12-06", "owner" to "S. Gupta", "note" to "Step-free court booked")
        assertThrows(IllegalArgumentException::class.java) { checkCommand(AthleteStream(noor), Kind.CONFIRM, offer) }
        checkCommand(AthleteStream(noor), Kind.OFFER, offer)
        val withOffer = noor + added(noor, Kind.OFFER, offer)
        val early = offer + ("date" to "2026-12-05")
        assertThrows(IllegalArgumentException::class.java) { checkCommand(AthleteStream(withOffer), Kind.DELIVER, early) }
        val withDelivery = withOffer + added(withOffer, Kind.DELIVER, offer)
        val confirmation = offer + ("owner" to "Noor")
        checkCommand(AthleteStream(withDelivery), Kind.CONFIRM, confirmation)
        val closed = AthleteStream(withDelivery + added(withDelivery, Kind.CONFIRM, confirmation))
        assertEquals(Kind.CONFIRM, closed.requests.single().status)
        assertNull(closed.requests.single().next)
    }

    @Test fun missedExposureCannotBeAssignedMeasuredMinutes() {
        val blocked = mapOf("goal" to "asha-goal", "date" to "2026-12-06", "status" to "Access blocked", "planned" to "25")
        val stream = AthleteStream(asha)
        checkCommand(stream, Kind.EXPOSURE, blocked)
        assertThrows(IllegalArgumentException::class.java) { checkCommand(stream, Kind.EXPOSURE, blocked + ("actual" to "10")) }
        assertThrows(IllegalArgumentException::class.java) {
            checkCommand(stream, Kind.EXPOSURE, blocked + mapOf("status" to "Shortened", "actual" to "26"))
        }
    }

    @Test fun unapprovedCueCannotEnterGoal() {
        val data = AthleteStream(asha).goal!!.data
        checkCommand(AthleteStream(asha), Kind.GOAL, data)
        assertThrows(IllegalArgumentException::class.java) {
            checkCommand(AthleteStream(asha), Kind.GOAL, data + ("cue" to "unknown"))
        }
    }

    @Test fun cannotAssociateOtherAthletesSetupOrUnrecognizedDirection() {
        val measurement = AthleteStream(asha).readings.last().original.data
        checkCommand(AthleteStream(asha), Kind.MEASUREMENT, measurement)
        assertThrows(IllegalArgumentException::class.java) {
            checkCommand(AthleteStream(asha), Kind.MEASUREMENT, measurement + ("setup" to "noor-setup"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            checkCommand(AthleteStream(asha), Kind.MEASUREMENT, measurement + ("direction" to "unknown"))
        }
    }
}
