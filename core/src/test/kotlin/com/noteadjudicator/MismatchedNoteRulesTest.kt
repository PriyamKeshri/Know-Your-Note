package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.MismatchedNoteRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * A mismatched note is two halves of two different notes. Each half is a claim against a whole
 * note of its own, so each is adjudicated against the full denomination rather than the assembly
 * being treated as one note.
 */
class MismatchedNoteRulesTest {

    private val d = Denominations.R500   // 99.00 cm², full >= 80, half >= 40

    @Test
    fun `two surviving halves come to full face value`() {
        // The case the rule exists for: a note torn down the middle joined to another's half.
        // Each half is 50% of a note, so each earns half value, and the two come to ₹500.
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(49.5), HalfMeasurement(49.5)),
        )
        assertEquals(500, a.payableRupees)
        assertEquals(2, a.halves.size)
        for (half in a.halves) assertEquals(Verdict.HALF_VALUE, half.verdict)
    }

    @Test
    fun `a half below forty percent earns nothing`() {
        // 70 cm² clears half value; 29 cm² is under 40 and is worth nothing on its own note.
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(70.0), HalfMeasurement(29.0)),
        )
        assertEquals(250, a.payableRupees)
        assertEquals(Verdict.HALF_VALUE, a.halves[0].verdict)
        assertEquals(Verdict.REJECTED, a.halves[1].verdict)
    }

    @Test
    fun `a half above eighty percent earns its own full value`() {
        // 85 cm² is more than 80% of a whole note, so that note pays in full. The stub joined to
        // it is worth nothing. The total is one note's face value, from one note.
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(85.0), HalfMeasurement(12.0)),
        )
        assertEquals(500, a.payableRupees)
        assertEquals(Verdict.FULL_VALUE, a.halves[0].verdict)
    }

    @Test
    fun `the total is not capped at one note`() {
        // Deliberate: the halves are claims against two different notes, so the ceiling is two
        // notes, not one. What guards the figure is the area check below, not a cap.
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(85.0), HalfMeasurement(60.0)),
        )
        assertEquals(750, a.payableRupees)
    }

    @Test
    fun `halves that cannot fit one note are flagged`() {
        // 85 + 60 is 145 cm² inside a 99 cm² frame. Two halves cannot do that, so the pieces
        // overlapped or ran outside the frame — a framing fault, not a windfall.
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(85.0), HalfMeasurement(60.0)),
        )
        assertTrue("145 cm² cannot come from a 99 cm² note", a.exceedsOneNote)
    }

    @Test
    fun `two ordinary halves are not flagged`() {
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(49.5), HalfMeasurement(48.0)),
        )
        assertFalse("two halves of one note's area must not be flagged", a.exceedsOneNote)
    }

    @Test
    fun `an uncertain half makes the whole figure uncertain`() {
        // The first half's band straddles the 40 cm² line, so its own verdict is not safe; the
        // combined figure inherits that rather than averaging it away.
        val a = MismatchedNoteRules.adjudicate(
            d,
            listOf(
                HalfMeasurement(41.0, areaLowCm2 = 38.0, areaHighCm2 = 44.0),
                HalfMeasurement(50.0, areaLowCm2 = 49.0, areaHighCm2 = 51.0),
            ),
        )
        assertFalse("a band across a threshold cannot be certain", a.verdictCertain)
    }

    @Test
    fun `both halves firmly inside a tier are certain`() {
        val a = MismatchedNoteRules.adjudicate(
            d,
            listOf(
                HalfMeasurement(55.0, areaLowCm2 = 54.0, areaHighCm2 = 56.0),
                HalfMeasurement(50.0, areaLowCm2 = 49.0, areaHighCm2 = 51.0),
            ),
        )
        assertTrue("both bands sit inside half value", a.verdictCertain)
        assertEquals(500, a.payableRupees)
    }

    @Test
    fun `combined percentage describes one whole note`() {
        val a = MismatchedNoteRules.adjudicate(
            d, listOf(HalfMeasurement(49.5), HalfMeasurement(49.5)),
        )
        assertEquals(100.0, a.combinedPercentOfNote, 0.01)
    }

    @Test
    fun `a single half still pays on its own merits`() {
        // The operator declared a mismatched note but only one piece was found. Whatever the
        // reason, the piece that is there is still worth what it is worth.
        val a = MismatchedNoteRules.adjudicate(d, listOf(HalfMeasurement(50.0)))
        assertEquals(250, a.payableRupees)
        assertEquals(1, a.halves.size)
    }

    @Test
    fun `nothing measured pays nothing and is never certain`() {
        val a = MismatchedNoteRules.adjudicate(d, emptyList())
        assertEquals(0, a.payableRupees)
        assertFalse("an empty reading cannot be certain", a.verdictCertain)
    }

    @Test
    fun `no half is ever paid more than its own note is worth`() {
        for (denomination in Denominations.exchangeable) {
            var area = 0.0
            while (area <= denomination.areaCm2) {
                val a = MismatchedNoteRules.adjudicate(
                    denomination, listOf(HalfMeasurement(area), HalfMeasurement(area)),
                )
                for (half in a.halves) {
                    assertTrue(
                        "${'$'}{denomination.id} half paid ${'$'}{half.payableRupees}",
                        half.payableRupees in 0..denomination.faceValue,
                    )
                }
                assertTrue(
                    "${'$'}{denomination.id} total paid ${'$'}{a.payableRupees}",
                    a.payableRupees <= denomination.faceValue * 2,
                )
                area += 1.0
            }
        }
    }
}
