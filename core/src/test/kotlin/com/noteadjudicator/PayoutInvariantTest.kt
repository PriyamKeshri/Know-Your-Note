package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.TwoPieceNoteRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * Properties that must hold for every denomination at every possible measurement, because each one
 * is a way the app could hand over the wrong amount of money.
 */
class PayoutInvariantTest {

    private fun sweep(step: Double = 0.05) = Denominations.exchangeable.flatMap { d ->
        generateSequence(0.0) { it + step }
            .takeWhile { it <= d.areaCm2 + 5.0 }
            .map { d to NoteRefundRules.adjudicate(d, it) }
            .toList()
    }

    @Test
    fun `payout never exceeds face value and is never negative`() {
        for ((d, a) in sweep()) {
            assertTrue("${d.id} paid ${a.payableRupees}", a.payableRupees in 0..d.faceValue)
        }
    }

    @Test
    fun `payout only ever rises as more of the note survives`() {
        for (d in Denominations.exchangeable) {
            var previous = 0
            var area = 0.0
            while (area <= d.areaCm2 + 5.0) {
                val pay = NoteRefundRules.adjudicate(d, area).payableRupees
                assertTrue(
                    "${d.id}: paying $pay at $area cm² after $previous at a smaller area",
                    pay >= previous,
                )
                previous = pay
                area += 0.05
            }
        }
    }

    @Test
    fun `payout is exactly face value or half or nothing`() {
        for ((d, a) in sweep()) {
            val allowed = setOf(0, d.faceValue / 2, d.faceValue)
            assertTrue("${d.id} paid ${a.payableRupees}", a.payableRupees in allowed)
        }
    }

    @Test
    fun `the verdict always matches the payout`() {
        for ((d, a) in sweep()) {
            val expected = when (a.verdict) {
                Verdict.FULL_VALUE -> d.faceValue
                Verdict.HALF_VALUE -> d.faceValue / 2
                Verdict.REJECTED -> 0
            }
            assertEquals("${d.id} at ${a.measuredAreaCm2}", expected, a.payableRupees)
        }
    }

    @Test
    fun `half value is exactly half of face value for every denomination`() {
        // Every note in circulation is even, so half value never involves rounding a rupee away.
        for (d in Denominations.exchangeable) {
            assertEquals("${d.id} is not evenly halvable", 0, d.faceValue % 2)
        }
    }

    @Test
    fun `an impossible measurement cannot pay out`() {
        for (d in Denominations.exchangeable) {
            assertEquals(0, NoteRefundRules.adjudicate(d, 0.0).payableRupees)
            assertEquals(0, NoteRefundRules.adjudicate(d, -1.0).payableRupees)
            assertEquals(Verdict.REJECTED, NoteRefundRules.adjudicate(d, Double.NEGATIVE_INFINITY).verdict)
        }
    }

    @Test
    fun `uncertainty spanning a threshold is never reported as certain`() {
        val d = Denominations.R500
        // Measured just over full value, but the band reaches down into half value.
        val a = NoteRefundRules.adjudicate(d, 80.5, areaLowCm2 = 74.0, areaHighCm2 = 84.0)
        assertEquals(Verdict.FULL_VALUE, a.verdict)
        assertTrue("a band crossing 80 cm² must not read as certain", !a.verdictCertain)

        val firm = NoteRefundRules.adjudicate(d, 60.0, areaLowCm2 = 55.0, areaHighCm2 = 65.0)
        assertTrue("a band wholly inside half value is certain", firm.verdictCertain)
    }

    /**
     * The same money invariants, applied to rule 8(2)(iv). This rule is the only path that can pay
     * a note in full without any single piece reaching 80%, so it is the one place a bug would
     * quietly overpay rather than underpay.
     */
    @Test
    fun `two-piece payout never exceeds face value and is never negative`() {
        for (d in Denominations.exchangeable.filter { it.paysHalfValue }) {
            var larger = 0.0
            while (larger <= d.areaCm2) {
                var smaller = 0.0
                while (smaller <= d.areaCm2 - larger) {
                    val a = TwoPieceNoteRules.adjudicate(
                        d, listOf(HalfMeasurement(larger), HalfMeasurement(smaller)),
                    )
                    assertTrue(
                        "${d.id} paid ${a.payableRupees} for $larger + $smaller",
                        a.payableRupees in 0..d.faceValue,
                    )
                    smaller += 1.0
                }
                larger += 1.0
            }
        }
    }

    @Test
    fun `two-piece payout is exactly face value or half or nothing`() {
        for (d in Denominations.exchangeable.filter { it.faceValue >= 50 }) {
            val allowed = setOf(0, d.faceValue / 2, d.faceValue)
            var larger = 0.0
            while (larger <= d.areaCm2) {
                var smaller = 0.0
                while (smaller <= d.areaCm2 - larger) {
                    val a = TwoPieceNoteRules.adjudicate(
                        d, listOf(HalfMeasurement(larger), HalfMeasurement(smaller)),
                    )
                    assertTrue(
                        "${d.id} paid ${a.payableRupees} for $larger + $smaller",
                        a.payableRupees in allowed,
                    )
                    smaller += 1.0
                }
                larger += 1.0
            }
        }
    }

    @Test
    fun `two-piece payout only ever rises as the smaller piece grows`() {
        // Holding the larger piece fixed, giving the claimant more of their own note back must
        // never reduce what they are paid.
        for (d in Denominations.exchangeable.filter { it.paysHalfValue }) {
            var larger = (d.halfValueMinCm2 ?: continue).toDouble()
            while (larger <= d.areaCm2) {
                var previous = 0
                var smaller = 0.0
                while (smaller <= d.areaCm2 - larger) {
                    val pay = TwoPieceNoteRules.adjudicate(
                        d, listOf(HalfMeasurement(larger), HalfMeasurement(smaller)),
                    ).payableRupees
                    assertTrue("${d.id}: $pay at $smaller after $previous", pay >= previous)
                    previous = pay
                    smaller += 1.0
                }
                larger += 1.0
            }
        }
    }

    @Test
    fun `full value under 8(2)(iv) requires both pieces at or above the published threshold`() {
        for (d in Denominations.exchangeable.filter { it.paysHalfValue }) {
            val t = (d.halfValueMinCm2 ?: continue).toDouble()
            var larger = 0.0
            while (larger <= d.areaCm2) {
                var smaller = 0.0
                while (smaller <= d.areaCm2 - larger) {
                    val a = TwoPieceNoteRules.adjudicate(
                        d, listOf(HalfMeasurement(larger), HalfMeasurement(smaller)),
                    )
                    if (a.qualifies) {
                        assertTrue("${d.id}: qualified with $larger + $smaller", larger >= t && smaller >= t)
                        assertEquals(d.faceValue, a.payableRupees)
                    }
                    smaller += 1.0
                }
                larger += 1.0
            }
        }
    }
}
