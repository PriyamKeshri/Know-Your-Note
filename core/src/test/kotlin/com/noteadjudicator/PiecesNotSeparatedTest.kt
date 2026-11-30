package com.noteadjudicator

import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * A note declared to be in more than two pieces, photographed with the pieces touching.
 *
 * This is drawn from a real capture: a ₹500 in three pieces laid against each other measured
 * 90.55 cm² of 99.00 — 91.5% — and the app returned FULL VALUE, ₹500. Its largest undivided piece
 * was nothing like that, and rule 8(2) values the note on the largest undivided piece alone. The
 * app warned about the disagreement and issued the verdict underneath the warning.
 *
 * The measurement is not wrong: 91.5% of the frame really is covered in banknote. It is measuring
 * something the Rules do not ask about. That is why the answer is to withhold a figure rather than
 * to adjust one.
 */
class PiecesNotSeparatedTest {

    @Test
    fun `the capture that overpaid is refused a verdict`() {
        assertTrue(
            "a ₹500 in three pieces, seen as one sheet, must not be valued",
            MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 1),
        )
    }

    @Test
    fun `two detected pieces is still short of the declaration`() {
        // "More than two" means at least three. Finding two means at least one join is invisible.
        assertTrue(MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 2))
    }

    @Test
    fun `three or more pieces agrees with the declaration and is valued normally`() {
        assertFalse(MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 3))
        assertFalse(MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 7))
    }

    @Test
    fun `the other damage types are untouched`() {
        // A note with a portion missing is one piece by definition; a mismatched note arrives
        // already joined and is handled by the seam the operator places. Neither is this failure.
        for (n in 1..4) {
            assertFalse(MeasurementFitness.piecesNotSeparated(MutilatedType.PORTION_MISSING, n))
            assertFalse(MeasurementFitness.piecesNotSeparated(MutilatedType.MISMATCHED, n))
            assertFalse(MeasurementFitness.piecesNotSeparated(null, n))
        }
    }

    @Test
    fun `a five-piece note whose camera separates three is refused`() {
        // The floor let this through: "more than two" is satisfied by three, so a note in five
        // pieces with two of them touching passed, and the touching pair was measured as one
        // large piece. That is the overpaying direction.
        assertTrue(
            MeasurementFitness.piecesNotSeparated(
                MutilatedType.MORE_THAN_TWO_PIECES, pieceCount = 3, declaredPieceCount = 5,
            ),
        )
    }

    @Test
    fun `a five-piece note whose camera separates five is measured`() {
        assertFalse(
            MeasurementFitness.piecesNotSeparated(
                MutilatedType.MORE_THAN_TWO_PIECES, pieceCount = 5, declaredPieceCount = 5,
            ),
        )
    }

    @Test
    fun `seeing more pieces than counted is not a refusal`() {
        // Only shrinks the largest undivided piece, so it can only reduce what is paid. An
        // operator who miscounts downward should not lose the claim for it.
        assertFalse(
            MeasurementFitness.piecesNotSeparated(
                MutilatedType.MORE_THAN_TWO_PIECES, pieceCount = 6, declaredPieceCount = 4,
            ),
        )
    }

    @Test
    fun `without a count the old floor still applies`() {
        assertTrue(MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 2))
        assertFalse(MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 3))
    }
}
