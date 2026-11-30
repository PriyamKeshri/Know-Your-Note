package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.Quality
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * Two captures from the field, both of which produced a payout they had no business producing.
 *
 * The first reported SURFACE_TOO_PALE and paid FULL VALUE, 500 on a ₹500 with the pale-surface
 * warning printed underneath the figure. The second returned no text at all, on a plain sheet that
 * matched no banknote's colour, and was measured and valued exactly like a note.
 *
 * They are different faults with the same shape: the app had the evidence, showed it, and paid
 * anyway.
 */
class PaleSurfacePayoutTest {

    private val declared = MutilatedType.PORTION_MISSING

    @Test
    fun `a pale surface supports no verdict`() {
        // areaLow 82.91, areaHigh 83.68 — a band under a centimetre wide, and firm certainty,
        // because re-thresholding the same pixels reproduces the same loss of unprinted paper.
        assertTrue(
            "the capture that paid ₹500 under a pale-surface warning must be refused a verdict",
            MeasurementFitness.verdictUnsupported(
                Quality.SURFACE_TOO_PALE, declared, pieceCount = 1, textElementsSeen = 40,
            ),
        )
    }

    @Test
    fun `a capture with no printing in it supports no verdict`() {
        assertTrue(
            "a frame with no text anywhere in it must not be valued as a banknote",
            MeasurementFitness.verdictUnsupported(
                Quality.OK, declared, pieceCount = 1, textElementsSeen = 0,
            ),
        )
    }

    @Test
    fun `a real note's printing clears the check`() {
        // A ₹100 in the field returned 150 text elements. The check is there to catch nothing at
        // all, not to demand a legible denomination — a mutilated note often has none.
        assertFalse(
            MeasurementFitness.verdictUnsupported(
                Quality.OK, declared, pieceCount = 1, textElementsSeen = 1,
            ),
        )
    }

    @Test
    fun `noise is not bias`() {
        // The uncertainty band prices in an edge that wobbles, and verdictCertain reports whether
        // it still lands clear of a tier. Withholding on these too would make the app unusable.
        for (quality in listOf(Quality.LOW_CONTRAST, Quality.UNSTABLE_EDGE)) {
            assertFalse("$quality is noise, not bias", MeasurementFitness.measurementBiased(quality))
        }
        for (quality in listOf(Quality.SURFACE_TOO_PALE, Quality.FRAME_OVERFILLED, Quality.NO_NOTE_DETECTED)) {
            assertTrue("$quality is bias", MeasurementFitness.measurementBiased(quality))
        }
    }

    @Test
    fun `the pale desk fixture reaches the gate rather than a payout`() {
        val d = Denominations.R500
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/real_500_damaged.png"))
        val px = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, px, 0, image.width)
        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)

        val m = NoteSegmenter.measure(px, image.width, image.height, frame, d.areaCm2)

        println("a real ₹500 on a pale desk")
        println("  quality       ${m.quality}")
        println("  largest piece %.2f cm²".format(m.largestPieceCm2))
        println("  band          %.2f – %.2f cm²".format(m.areaLowCm2, m.areaHighCm2))

        assertTrue("the fixture must still read pale: ${m.quality}", m.quality == Quality.SURFACE_TOO_PALE)
        assertTrue(
            "a pale-surface capture must not reach a payout",
            MeasurementFitness.verdictUnsupported(m.quality, declared, m.pieceCount, textElementsSeen = 40),
        )
    }
}
