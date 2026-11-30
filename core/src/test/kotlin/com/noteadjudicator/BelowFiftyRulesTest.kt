package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.RefundLadder
import com.noteadjudicator.rules.TwoPieceNoteRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.rules.ladder
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.math.ceil
import kotlin.test.Test

/**
 * Rule 8(1), Table 1: a note below fifty rupees is paid in full where the single largest undivided
 * piece exceeds 50% of its area, and the claim is otherwise rejected. There is no half value.
 *
 * The whole point of these tests is that this ladder is NOT the 80/40 one. A ₹20 run down rule
 * 8(2) would report half value on a note that the Rules say is either paid in full or refused —
 * a wrong payout carrying a plausible-looking number.
 */
class BelowFiftyRulesTest {

    private val ten = Denominations.R10_NEW    // 77.49 cm², full >= 39
    private val twenty = Denominations.R20_OLD // 92.61 cm², full >= 47

    @Test
    fun `a note below fifty rupees has no half-value threshold at all`() {
        for (d in listOf(Denominations.R10_OLD, Denominations.R10_NEW,
                         Denominations.R20_OLD, Denominations.R20_NEW)) {
            assertTrue("${d.id} should have no half band", d.halfValueMinCm2 == null)
            assertFalse(d.paysHalfValue)
            assertEquals(RefundLadder.BELOW_FIFTY, d.ladder)
        }
    }

    @Test
    fun `above the threshold pays full value`() {
        val a = NoteRefundRules.adjudicate(ten, 40.0)
        assertEquals(Verdict.FULL_VALUE, a.verdict)
        assertEquals(10, a.payableRupees)
    }

    @Test
    fun `below the threshold is rejected, never half`() {
        val a = NoteRefundRules.adjudicate(ten, 38.0)
        assertEquals(Verdict.REJECTED, a.verdict)
        assertEquals(0, a.payableRupees)
    }

    @Test
    fun `half value never occurs at any area below fifty rupees`() {
        // The failure this guards against: running Table 1 notes down the 80/40 ladder. On a ₹20
        // that would pay ₹10 on a note the Rules say is worth ₹20 or nothing.
        for (d in listOf(Denominations.R10_OLD, Denominations.R10_NEW,
                         Denominations.R20_OLD, Denominations.R20_NEW)) {
            var area = 0.0
            while (area <= d.areaCm2 + 2.0) {
                val v = NoteRefundRules.adjudicate(d, area).verdict
                assertTrue("${d.id} returned HALF_VALUE at $area cm²", v != Verdict.HALF_VALUE)
                area += 0.25
            }
        }
    }

    @Test
    fun `the payout is only ever face value or nothing`() {
        for (d in listOf(Denominations.R10_NEW, Denominations.R20_NEW)) {
            var area = 0.0
            while (area <= d.areaCm2 + 2.0) {
                val pay = NoteRefundRules.adjudicate(d, area).payableRupees
                assertTrue("${d.id} paid $pay at $area", pay == 0 || pay == d.faceValue)
                area += 0.25
            }
        }
    }

    @Test
    fun `the published threshold is the next whole square centimetre above half the area`() {
        // Table 1's footnote: "the next complete higher square centimetre after half of the area".
        for (d in listOf(Denominations.R10_OLD, Denominations.R10_NEW,
                         Denominations.R20_OLD, Denominations.R20_NEW)) {
            assertEquals(ceil(d.areaCm2 / 2.0).toInt(), d.fullValueMinCm2)
        }
    }

    @Test
    fun `exactly at the threshold pays in full`() {
        // The rule reads "more than 50 percent", and the published figure is already the next
        // whole centimetre above that, so the tabulated value itself is payable.
        assertEquals(Verdict.FULL_VALUE, NoteRefundRules.adjudicate(twenty, 47.0).verdict)
        assertEquals(Verdict.REJECTED, NoteRefundRules.adjudicate(twenty, 46.0).verdict)
    }

    @Test
    fun `a rejected note is told what it needed, not a phantom half band`() {
        val a = NoteRefundRules.adjudicate(twenty, 30.0)
        assertEquals(Verdict.REJECTED, a.verdict)
        assertEquals(17.0, a.shortfallToNextTierCm2)   // 47 - 30, the gap to full value
    }

    @Test
    fun `rule 8(2)(iv) does not reach below fifty rupees`() {
        // Two pieces each over half the note. Under Table 2 that would be a full-value claim;
        // Table 1 has no such provision, so the note is valued on its largest piece alone.
        val a = TwoPieceNoteRules.adjudicate(
            ten, listOf(HalfMeasurement(40.0), HalfMeasurement(37.0)),
        )
        assertFalse(a.qualifies)
        assertEquals(a.byLargestPiece.payableRupees, a.payableRupees)
    }

    @Test
    fun `fifty and above still runs the three-band ladder`() {
        // The new path must not have disturbed the old one.
        val d = Denominations.R500
        assertEquals(RefundLadder.FIFTY_AND_ABOVE, d.ladder)
        assertEquals(Verdict.FULL_VALUE, NoteRefundRules.adjudicate(d, 85.0).verdict)
        assertEquals(Verdict.HALF_VALUE, NoteRefundRules.adjudicate(d, 60.0).verdict)
        assertEquals(Verdict.REJECTED, NoteRefundRules.adjudicate(d, 30.0).verdict)
    }

    @Test
    fun `both tens and both twenties are offered for exchange`() {
        val ids = Denominations.exchangeable.map { it.id }
        for (id in listOf("10_old", "10_new", "20_old", "20_new")) {
            assertTrue("$id missing from the picker", ids.contains(id))
        }
    }
}
