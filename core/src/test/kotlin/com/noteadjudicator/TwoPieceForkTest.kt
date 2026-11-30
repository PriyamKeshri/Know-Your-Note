package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.rules.TwoPieceFork
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * The fork decides which rule values a note in two pieces, so the wrong answer here pays the wrong
 * amount. It is tested apart from the camera for that reason.
 */
class TwoPieceForkTest {

    private val d = Denominations.R500

    @Test
    fun `two pieces of a note not declared mismatched reaches the fork`() {
        assertTrue(TwoPieceFork.applies(MutilatedType.PORTION_MISSING, 2, d))
        assertTrue(TwoPieceFork.applies(MutilatedType.MORE_THAN_TWO_PIECES, 2, d))
    }

    @Test
    fun `a note already declared mismatched is not asked twice`() {
        // Type III has its own confirmation before the camera opens; asking again after would be
        // asking the same question in the opposite direction.
        assertFalse(TwoPieceFork.applies(MutilatedType.MISMATCHED, 2, d))
    }

    @Test
    fun `one piece is not a fork`() {
        assertFalse(TwoPieceFork.applies(MutilatedType.PORTION_MISSING, 1, d))
    }

    @Test
    fun `three or more pieces are not a fork`() {
        // 8(2)(iv) is written for a note composed of two pieces.
        assertFalse(TwoPieceFork.applies(MutilatedType.PORTION_MISSING, 3, d))
        assertFalse(TwoPieceFork.applies(MutilatedType.PORTION_MISSING, 7, d))
    }

    @Test
    fun `nothing measured is not a fork`() {
        assertFalse(TwoPieceFork.applies(MutilatedType.PORTION_MISSING, 0, d))
    }

    @Test
    fun `the fork is offered for Table 2 denominations and withheld below fifty rupees`() {
        // Rule 8(2)(iv) belongs to Table 2. When ₹10 and ₹20 were added, the earlier form of this
        // test failed — which is what it was written to do — because those notes are governed by
        // rule 8(1) and have no two-piece provision at all.
        for (denomination in Denominations.all) {
            val offered = TwoPieceFork.applies(MutilatedType.PORTION_MISSING, 2, denomination)
            if (denomination.paysHalfValue) {
                assertTrue("${denomination.id} should reach the fork", offered)
            } else {
                assertFalse("${denomination.id} is rule 8(1) and has no two-piece rule", offered)
            }
        }
    }
}
