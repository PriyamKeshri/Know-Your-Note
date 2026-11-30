package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.StatutoryBar
import com.noteadjudicator.rules.StatutoryBarRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertNotEquals
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * Rule 6(3) rejects a claim outright on grounds that have nothing to do with area. A note may be
 * whole and still be worth nothing.
 */
class StatutoryBarRulesTest {

    private val d = Denominations.R500

    @Test
    fun `a barred claim pays nothing even on an intact note`() {
        val intact = NoteRefundRules.adjudicate(d, 99.0)
        assertEquals(Verdict.FULL_VALUE, intact.verdict)
        assertEquals(500, intact.payableRupees)

        val barred = StatutoryBarRules.apply(intact, StatutoryBar.POLITICAL_OR_RELIGIOUS_MESSAGE)
        assertEquals(Verdict.REJECTED, barred.verdict)
        assertEquals(0, barred.payableRupees)
    }

    @Test
    fun `no bar leaves the adjudication exactly as it was`() {
        val a = NoteRefundRules.adjudicate(d, 62.0)
        assertEquals(a, StatutoryBarRules.apply(a, null))
    }

    @Test
    fun `a bar never raises a payout, at any area`() {
        var area = 0.0
        while (area <= d.areaCm2) {
            val a = NoteRefundRules.adjudicate(d, area)
            for (bar in StatutoryBar.entries) {
                assertTrue(StatutoryBarRules.apply(a, bar).payableRupees <= a.payableRupees)
                assertEquals(0, StatutoryBarRules.apply(a, bar).payableRupees)
            }
            area += 0.5
        }
    }

    @Test
    fun `the measurement survives the bar`() {
        // The rule rejects the claim; it does not unmeasure the note. A report that dropped the
        // figure would be harder to check afterwards, not easier.
        val a = NoteRefundRules.adjudicate(d, 62.0)
        val barred = StatutoryBarRules.apply(a, StatutoryBar.DELIBERATELY_DEFACED)
        assertEquals(a.measuredAreaCm2, barred.measuredAreaCm2)
        assertEquals(a.percentOfNote, barred.percentOfNote)
        assertEquals(a.damagePercent, barred.damagePercent)
    }

    @Test
    fun `a barred claim is not reported as borderline`() {
        // 80.5 cm² sits within 2 cm² of the full-value threshold, so unbarred it is borderline.
        val near = NoteRefundRules.adjudicate(d, 80.5)
        assertTrue(near.borderline)
        val barred = StatutoryBarRules.apply(near, StatutoryBar.POLITICAL_OR_RELIGIOUS_MESSAGE)
        assertTrue(!barred.borderline)
        assertTrue(barred.verdictCertain)
    }

    @Test
    fun `each bar names the rule it comes from`() {
        assertEquals("rule 6(3)(iii)", StatutoryBar.POLITICAL_OR_RELIGIOUS_MESSAGE.rule)
        assertEquals("rule 6(3)(ii)", StatutoryBar.DELIBERATELY_DEFACED.rule)
        assertNotEquals(StatutoryBar.POLITICAL_OR_RELIGIOUS_MESSAGE.rule,
                        StatutoryBar.DELIBERATELY_DEFACED.rule)
    }

    @Test
    fun `no shortfall is offered on a barred claim`() {
        // "How much more would have to survive" is a meaningless question once area has stopped
        // deciding anything.
        val a = NoteRefundRules.adjudicate(d, 45.0)
        assertTrue(a.shortfallToNextTierCm2 != null)
        assertTrue(StatutoryBarRules.apply(a, StatutoryBar.DELIBERATELY_DEFACED)
                       .shortfallToNextTierCm2 == null)
    }
}
