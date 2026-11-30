package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test
import kotlin.math.ceil

class NoteRefundRulesTest {

    @Test
    fun `published thresholds match the arithmetic of the table each denomination belongs to`() {
        // The two tables round different fractions. Table 2 (rule 8(2), ₹50 and above) publishes
        // 80% and 40% of the area; Table 1 (rule 8(1), below ₹50) publishes one figure, "the next
        // complete higher square centimetre after half of the area". Asserting 80% across both is
        // what caught ₹10 and ₹20 being added without their own ladder.
        for (d in Denominations.all) {
            if (d.paysHalfValue) {
                assertEquals(
                    "full value threshold for ${d.id}",
                    ceil(d.areaCm2 * 0.80).toInt(),
                    d.fullValueMinCm2,
                )
                assertEquals(
                    "half value threshold for ${d.id}",
                    ceil(d.areaCm2 * 0.40).toInt(),
                    d.halfValueMinCm2,
                )
            } else {
                assertEquals(
                    "full value threshold for ${d.id}",
                    ceil(d.areaCm2 * 0.50).toInt(),
                    d.fullValueMinCm2,
                )
            }
        }
    }

    @Test
    fun `stated area matches length times width`() {
        for (d in Denominations.all) {
            assertEquals(d.id, d.lengthCm * d.widthCm, d.areaCm2, 0.005)
        }
    }

    @Test
    fun `rupees 500 tiers`() {
        val d = Denominations.R500
        assertEquals(Verdict.FULL_VALUE, NoteRefundRules.adjudicate(d, 99.0).verdict)
        assertEquals(Verdict.FULL_VALUE, NoteRefundRules.adjudicate(d, 80.0).verdict)
        assertEquals(Verdict.HALF_VALUE, NoteRefundRules.adjudicate(d, 79.99).verdict)
        assertEquals(Verdict.HALF_VALUE, NoteRefundRules.adjudicate(d, 40.0).verdict)
        assertEquals(Verdict.REJECTED, NoteRefundRules.adjudicate(d, 39.99).verdict)
        assertEquals(Verdict.REJECTED, NoteRefundRules.adjudicate(d, 0.0).verdict)
    }

    @Test
    fun `payouts follow the verdict`() {
        assertEquals(500, NoteRefundRules.adjudicate(Denominations.R500, 90.0).payableRupees)
        assertEquals(250, NoteRefundRules.adjudicate(Denominations.R500, 50.0).payableRupees)
        assertEquals(0, NoteRefundRules.adjudicate(Denominations.R500, 10.0).payableRupees)
        assertEquals(100, NoteRefundRules.adjudicate(Denominations.R200, 50.0).payableRupees)
        assertEquals(50, NoteRefundRules.adjudicate(Denominations.R100_NEW, 40.0).payableRupees)
    }

    @Test
    fun `shortfall points at the next tier up`() {
        val half = NoteRefundRules.adjudicate(Denominations.R500, 70.0)
        assertEquals(10.0, half.shortfallToNextTierCm2!!, 1e-9)

        val rejected = NoteRefundRules.adjudicate(Denominations.R500, 30.0)
        assertEquals(10.0, rejected.shortfallToNextTierCm2!!, 1e-9)

        assertEquals(null, NoteRefundRules.adjudicate(Denominations.R500, 95.0).shortfallToNextTierCm2)
    }

    @Test
    fun `results near a threshold are flagged borderline`() {
        assertTrue(NoteRefundRules.adjudicate(Denominations.R500, 80.5).borderline)
        assertTrue(NoteRefundRules.adjudicate(Denominations.R500, 39.0).borderline)
        assertFalse(NoteRefundRules.adjudicate(Denominations.R500, 95.0).borderline)
        assertFalse(NoteRefundRules.adjudicate(Denominations.R500, 60.0).borderline)
    }

    @Test
    fun `percentage is relative to the full note`() {
        val a = NoteRefundRules.adjudicate(Denominations.R500, 49.5)
        assertEquals(50.0, a.percentOfNote, 1e-9)
    }

    @Test
    fun `damage is the share of the note the scale does not count`() {
        val half = NoteRefundRules.adjudicate(Denominations.R500, 49.5)
        assertEquals(50.0, half.damagePercent, 1e-9)
        assertEquals(100.0, half.percentOfNote + half.damagePercent, 1e-9)

        val intact = NoteRefundRules.adjudicate(Denominations.R200, Denominations.R200.areaCm2)
        assertEquals(0.0, intact.damagePercent, 1e-9)
        assertEquals(200, intact.payableRupees)

        // 30% damage on a Rs 500 leaves 69.3 cm2: over 40, under 80, so half value.
        val worn = NoteRefundRules.adjudicate(Denominations.R500, Denominations.R500.areaCm2 * 0.70)
        assertEquals(30.0, worn.damagePercent, 1e-9)
        assertEquals(Verdict.HALF_VALUE, worn.verdict)
        assertEquals(250, worn.payableRupees)
    }
}
