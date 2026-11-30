package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.MismatchedNoteRules
import com.noteadjudicator.rules.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rule 9 splits mismatched notes by denomination, and only half of it was implemented.
 *
 *   9(a) "in case of notes upto rupees twenty denomination notes, the area of the larger of the
 *        two pieces presented may be measured and adjudicated as per the provisions of sub-rule
 *        (1) of Rule 8, ignoring the smaller half."
 *   9(c) "in case of rupees fifty and above denominations, the two pieces may be treated as two
 *        separate claims and dealt with accordingly."
 *
 * Verbatim from the Reserve Bank of India (Note Refund) Rules, 2009 as amended in 2018.
 */
class Rule9MismatchedTest {

    private fun half(areaCm2: Double) = HalfMeasurement(areaCm2, areaCm2, areaCm2)

    @Test
    fun `below fifty rupees the smaller half is ignored`() {
        // A new ₹20 is 81.27 cm2 and needs 41 cm2 for full value under Table 1. Two halves at
        // 45 and 42 both clear it, so treating them as two claims pays ₹40 for one ₹20 note.
        val d = Denominations.R20_NEW
        val a = MismatchedNoteRules.adjudicate(d, listOf(half(45.0), half(42.0)))
        assertEquals("only the larger half may be adjudicated", 1, a.halves.size)
        assertEquals("and the record must show what was adjudicated", 1, a.measurements.size)
        assertEquals(45.0, a.measurements.first().areaCm2, 0.001)
        assertEquals(d.faceValue, a.payableRupees)
    }

    @Test
    fun `at fifty rupees and above both halves remain separate claims`() {
        val d = Denominations.R500
        val a = MismatchedNoteRules.adjudicate(d, listOf(half(45.0), half(42.0)))
        assertEquals("rule 9(c) keeps both claims", 2, a.halves.size)
        assertEquals(2, a.measurements.size)
        // 45 and 42 both sit in the 40-80 band for a ₹500, so each half pays half value.
        assertEquals(d.faceValue, a.payableRupees)
    }

    @Test
    fun `the larger half still has to clear its own threshold`() {
        // Rule 9(b): if neither piece meets the minimum, the claim is rejected.
        val d = Denominations.R20_NEW
        val a = MismatchedNoteRules.adjudicate(d, listOf(half(20.0), half(18.0)))
        assertEquals(Verdict.REJECTED, a.halves.first().verdict)
        assertEquals(0, a.payableRupees)
    }
}
