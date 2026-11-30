package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.Quality
import kotlin.test.Test
import javax.imageio.ImageIO

/**
 * A capture whose subject runs past the scale rectangle must not be valued.
 *
 * From a real record, declared ₹100 new, portion missing:
 *
 *     "quality": "FRAME_OVERFILLED", "marginOverflow": 0.748,
 *     "outcome": "HALF_VALUE", "payableRupees": 50, "verdictCertain": true
 *
 * The threshold is 0.08, so the frame overflowed nine times over, the app said so on the screen,
 * and it printed ₹50 underneath saying so. The warning is furniture; the figure is what a reader
 * takes away. Nothing in that record was a banknote at all — 150 text elements were recognised and
 * not one of them was a face value — but the app never asks that question, and does not need to
 * here: the rectangle is the scale, so an object that is not inside it has not been scaled, and
 * every percentage downstream divides a numerator short by an unknown amount.
 */
class OverfilledFrameTest {

    @Test
    fun `an overfilled frame supports no verdict`() {
        assertTrue(
            "the capture that paid ₹50 on an unbounded object must be refused a verdict",
            MeasurementFitness.verdictUnsupported(
                Quality.FRAME_OVERFILLED, MutilatedType.PORTION_MISSING, pieceCount = 1,
                textElementsSeen = 40,
            ),
        )
    }

    @Test
    fun `nothing in the frame supports no verdict either`() {
        // The screen already withheld this one; the report did not, and wrote an outcome anyway.
        assertTrue(
            MeasurementFitness.verdictUnsupported(
                Quality.NO_NOTE_DETECTED, MutilatedType.PORTION_MISSING, pieceCount = 1,
                textElementsSeen = 40,
            ),
        )
    }

    @Test
    fun `advisory qualities still carry a verdict`() {
        // These say the reading is less trustworthy, not that it is meaningless. Withholding a
        // payout on every imperfect capture would make the app unusable at a counter.
        for (quality in listOf(Quality.OK, Quality.LOW_CONTRAST, Quality.UNSTABLE_EDGE)) {
            assertFalse(
                "$quality must not withhold the verdict",
                MeasurementFitness.verdictUnsupported(
                    quality, MutilatedType.PORTION_MISSING, pieceCount = 1,
                    textElementsSeen = 40,
                ),
            )
        }
    }

    @Test
    fun `the overflow fixture reaches the gate rather than a payout`() {
        val d = Denominations.R200
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/overflow_200_viewfinder.png"))
        val px = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, px, 0, image.width)
        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)

        val m = NoteSegmenter.measure(px, image.width, image.height, frame, d.areaCm2)

        println("a note spilling past the frame")
        println("  quality        ${m.quality}")
        println("  marginOverflow %.3f".format(m.overflow))
        println("  largest piece  %.2f cm²".format(m.largestPieceCm2))

        assertTrue("the fixture must still overflow: ${m.quality}", m.quality == Quality.FRAME_OVERFILLED)
        assertTrue(
            "an overflowing capture must not reach a payout",
            MeasurementFitness.verdictUnsupported(
                m.quality, MutilatedType.PORTION_MISSING, m.pieceCount, textElementsSeen = 40,
            ),
        )
    }
}
