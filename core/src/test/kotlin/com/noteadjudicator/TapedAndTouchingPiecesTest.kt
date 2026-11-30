package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertTrue
import com.noteadjudicator.vision.Measurement
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.RectI
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Two real ₹500 notes in more than two pieces, and what the segmenter can and cannot see.
 *
 * Both are captures from the app itself, so the saved image *is* the frame.
 *
 * The honest finding, recorded here because it is easy to assume otherwise: the segmenter cannot
 * see these joins. It was not a tuning problem. The morphological close was the obvious suspect —
 * a radius of three bridges gaps of six pixels — but dropping it to two, to one, and removing it
 * altogether leaves both notes reading as a single piece. The pieces are genuinely connected in
 * the mask: a butt joint under transparent tape leaves nothing for a background-distance
 * threshold to find, and pressing the point only fragments a good capture into noise.
 *
 * So the protection is not detection. It is the contradiction between what the operator declares
 * and what the camera sees, and the app refusing to put a figure on a note whose largest undivided
 * piece it has not observed.
 */
class TapedAndTouchingPiecesTest {

    private val d = Denominations.R500

    private fun measure(name: String): Measurement {
        val img = ImageIO.read(javaClass.getResourceAsStream("/notes/$name"))
        val w = img.width
        val h = img.height
        val px = IntArray(w * h)
        img.getRGB(0, 0, w, h, px, 0, w)
        return NoteSegmenter.measure(px, w, h, RectI(0, 0, w, h), d.areaCm2, false)
    }

    @Test
    fun `a note taped across a join still measures as one piece`() {
        // Not an aspiration that it should — a record of what it does, so that if a future change
        // makes the joins visible, this test says so instead of passing silently.
        assertEquals(1, measure("real_500_taped.png").pieceCount)
    }

    @Test
    fun `the taped note is refused a value when declared as more than two pieces`() {
        // This is the protection that matters. 73% of a note would otherwise be a half-value
        // payout on an assembly whose largest undivided piece was never measured.
        val m = measure("real_500_taped.png")
        assertTrue("would otherwise have paid out", m.largestPieceFraction > 0.40)
        assertTrue(
            MeasurementFitness.piecesNotSeparated(MutilatedType.MORE_THAN_TWO_PIECES, m.pieceCount),
        )
    }

    @Test
    fun `the three-piece note is refused a value when the pieces read as too few`() {
        val m = measure("real_500_three_pieces.png")
        // On the device this capture read as a single piece at 91.5% and paid ₹500 in full.
        // Whatever the piece count comes to here, the guard must hold whenever it is under three.
        if (m.pieceCount < 3) {
            assertTrue(
                MeasurementFitness.piecesNotSeparated(
                    MutilatedType.MORE_THAN_TWO_PIECES, m.pieceCount,
                ),
            )
        }
    }
}
