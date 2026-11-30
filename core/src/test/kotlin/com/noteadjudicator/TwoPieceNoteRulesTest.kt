package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.TwoPieceNoteRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * Rule 8(2)(iv): a note of ₹50 or above in two pieces of the same note, each piece 40% or more of
 * the note's area, may be refunded at full value.
 *
 * The point of these tests is the gap between this rule and the largest-undivided-piece ladder.
 * A note torn cleanly in half has no piece above 80%, so the ladder alone pays half value on the
 * commonest damage there is. Several tests below assert the two results differ, because a change
 * that quietly collapsed this rule back into the ladder would still pass any test that only
 * checked the ladder.
 */
class TwoPieceNoteRulesTest {

    private val d = Denominations.R500 // 99.00 cm², full >= 80 cm², half >= 40 cm²

    @Test
    fun `a note torn cleanly in half pays full value, not half`() {
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(50.0), HalfMeasurement(47.0)),
        )
        assertTrue(a.qualifies)
        assertEquals(Verdict.FULL_VALUE, a.verdict)
        assertEquals(500, a.payableRupees)
    }

    @Test
    fun `the ladder alone would have paid half on the same note`() {
        // This is the whole reason the rule exists; if these ever agree, the rule has been lost.
        val pieces = listOf(HalfMeasurement(50.0), HalfMeasurement(47.0))
        val a = TwoPieceNoteRules.adjudicate(d, pieces)
        assertEquals(Verdict.HALF_VALUE, a.byLargestPiece.verdict)
        assertEquals(250, a.byLargestPiece.payableRupees)
        assertEquals(500, a.payableRupees)
    }

    @Test
    fun `a piece short of forty percent falls back to the ladder`() {
        // 55 cm² largest, 39 cm² smaller: 39 is under the 40 cm² threshold, so 8(2)(iv) is out
        // and the note is worth what the largest piece alone earns.
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(55.0), HalfMeasurement(39.0)),
        )
        assertFalse(a.qualifies)
        assertEquals(Verdict.HALF_VALUE, a.verdict)
        assertEquals(250, a.payableRupees)
    }

    @Test
    fun `exactly at the threshold qualifies`() {
        // The rule reads "equal to or more than 40 percent", so the boundary pays.
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(59.0), HalfMeasurement(40.0)),
        )
        assertTrue(a.qualifies)
        assertEquals(500, a.payableRupees)
    }

    @Test
    fun `the rule never pays less than the ladder would`() {
        // It is an exception that raises a payout. If it can ever lower one, it is wrong.
        var checked = 0
        for (largest in 40..99) {
            for (smaller in 0..(99 - largest)) {
                val a = TwoPieceNoteRules.adjudicate(
                    d,
                    listOf(
                        HalfMeasurement(largest.toDouble()),
                        HalfMeasurement(smaller.toDouble()),
                    ),
                )
                assertTrue(a.payableRupees >= a.byLargestPiece.payableRupees)
                checked++
            }
        }
        assertTrue(checked > 1000)
    }

    @Test
    fun `three pieces are not this rule`() {
        // 8(2)(iv) is written for a note composed of two pieces. More than two is rule 8(2)(i-iii)
        // on the largest piece, however large the others are.
        val a = TwoPieceNoteRules.adjudicate(
            d,
            listOf(HalfMeasurement(45.0), HalfMeasurement(42.0), HalfMeasurement(10.0)),
        )
        assertFalse(a.qualifies)
        assertEquals(a.byLargestPiece.payableRupees, a.payableRupees)
    }

    @Test
    fun `a single piece is not this rule`() {
        val a = TwoPieceNoteRules.adjudicate(d, listOf(HalfMeasurement(85.0)))
        assertFalse(a.qualifies)
        assertEquals(Verdict.FULL_VALUE, a.verdict)
        assertEquals(500, a.payableRupees)
    }

    @Test
    fun `pieces are ordered largest first regardless of input order`() {
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(41.0), HalfMeasurement(56.0)),
        )
        assertEquals(56.0, a.pieces[0].areaCm2)
        assertEquals(41.0, a.pieces[1].areaCm2)
        // and the ladder reads the larger of the two, not whichever arrived first
        assertEquals(56.0, a.byLargestPiece.measuredAreaCm2)
    }

    @Test
    fun `the smaller piece percentage is the figure the rule turns on`() {
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(59.4), HalfMeasurement(39.6)),
        )
        // 39.6 of 99.00 is exactly 40% of the note, but the published threshold is rounded up to
        // 40 cm², so this does not qualify. The percentage is reported all the same.
        assertEquals(40.0, a.smallerPiecePercent)
        assertFalse(a.qualifies)
    }

    @Test
    fun `the threshold used is the published one, not a freshly derived forty percent`() {
        // 40% of 99.00 is 39.6; the rules round to the next complete square centimetre, so the
        // table says 40. A piece at 39.6 must fail, or the app disagrees with the printed table.
        assertEquals(40, d.halfValueMinCm2)
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(59.0), HalfMeasurement(39.6)),
        )
        assertFalse(a.qualifies)
    }

    @Test
    fun `a verdict is uncertain when a piece straddles forty percent`() {
        // The smaller piece measures 40.5 but could be anywhere in 39.5..41.5: on the low reading
        // the rule does not apply and the note pays half. That is a boundary the operator must be
        // told about, not a number to present as settled.
        val a = TwoPieceNoteRules.adjudicate(
            d,
            listOf(
                HalfMeasurement(55.0, 54.0, 56.0),
                HalfMeasurement(40.5, 39.5, 41.5),
            ),
        )
        assertTrue(a.qualifies)
        assertFalse(a.verdictCertain)
        assertTrue(a.borderline)
    }

    @Test
    fun `a verdict is certain when both pieces clear forty percent across their whole band`() {
        val a = TwoPieceNoteRules.adjudicate(
            d,
            listOf(
                HalfMeasurement(52.0, 51.0, 53.0),
                HalfMeasurement(46.0, 45.0, 47.0),
            ),
        )
        assertTrue(a.qualifies)
        assertTrue(a.verdictCertain)
    }

    @Test
    fun `pieces that cannot have come from one note are flagged`() {
        // Two pieces summing to well over a whole note means they overlapped or ran outside the
        // frame. The figure is still computed, but the fault is reported rather than hidden.
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(80.0), HalfMeasurement(60.0)),
        )
        assertTrue(a.exceedsOneNote)
    }

    @Test
    fun `two halves of one note stay within one note's area`() {
        val a = TwoPieceNoteRules.adjudicate(
            d, listOf(HalfMeasurement(50.0), HalfMeasurement(47.0)),
        )
        assertFalse(a.exceedsOneNote)
    }

    @Test
    fun `every in-circulation denomination of fifty and above can reach full value in two pieces`() {
        for (denomination in Denominations.all.filter { it.paysHalfValue }) {
            val half = (denomination.halfValueMinCm2 ?: continue).toDouble()
            val a = TwoPieceNoteRules.adjudicate(
                denomination, listOf(HalfMeasurement(half + 1.0), HalfMeasurement(half)),
            )
            assertTrue(a.qualifies)
            assertEquals(denomination.faceValue, a.payableRupees)
            // and on the ladder alone the same note would not have paid in full
            assertTrue(a.byLargestPiece.payableRupees < denomination.faceValue)
        }
    }

    @Test
    fun `the ordinary ladder is untouched by this rule`() {
        // A whole-ish note in one piece must still go through the ordinary rules unchanged.
        val ordinary = NoteRefundRules.adjudicate(d, 85.0)
        assertEquals(Verdict.FULL_VALUE, ordinary.verdict)
        assertEquals(500, ordinary.payableRupees)
    }
}
