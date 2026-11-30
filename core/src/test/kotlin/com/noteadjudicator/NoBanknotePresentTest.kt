package com.noteadjudicator

import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.vision.BanknoteCheck
import com.noteadjudicator.vision.Quality
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One refusal survives: the app cannot establish that a banknote was photographed.
 *
 * Everything else publishes its figure with the fault stated beside it. The line is between a
 * number that is wrong in a knowable direction and a number about nothing.
 */
class NoBanknotePresentTest {

    private val wrongShape = BanknoteCheck.Finding(
        shapeWasChecked = true, coverage = 0.85, observedAspect = 1.41,
        expectedAspect = 2.27, fill = 1.0, reason = "not note-shaped",
    )

    @Test
    fun `a photograph with no printing in it is refused`() {
        // The laptop trackpad and the blank sheet both returned zero text elements. A real ₹50 in
        // the field returned eleven.
        assertTrue(MeasurementFitness.noBanknotePresent(Quality.OK, textElementsSeen = 0))
    }

    @Test
    fun `an object that is not note-shaped is refused`() {
        assertTrue(MeasurementFitness.noBanknotePresent(Quality.OK, 150, wrongShape))
    }

    @Test
    fun `nothing large enough in the frame is refused`() {
        assertTrue(MeasurementFitness.noBanknotePresent(Quality.NO_NOTE_DETECTED, 150))
    }

    @Test
    fun `an overfilled frame now reports its figure`() {
        // The ₹50 that ran nine times past the rectangle. The reading is poor and the record says
        // so, but there is a banknote there and a percentage of it means something.
        assertFalse(MeasurementFitness.noBanknotePresent(Quality.FRAME_OVERFILLED, 11))
    }

    @Test
    fun `a pale surface now reports its figure`() {
        assertFalse(MeasurementFitness.noBanknotePresent(Quality.SURFACE_TOO_PALE, 150))
    }

    @Test
    fun `pieces the camera could not separate now report a figure`() {
        // This is the overpaying direction and it is no longer withheld. The caveat beside the
        // figure is all that stands between a taped note and the full ladder.
        assertFalse(
            MeasurementFitness.noBanknotePresent(Quality.OK, 150),
        )
        assertTrue(
            "the condition is still detected and still recorded",
            MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, 1),
        )
    }
}
