package com.noteadjudicator

import com.noteadjudicator.ml.Flatness
import com.noteadjudicator.ml.ModelEvidence
import com.noteadjudicator.ml.ModelReport
import com.noteadjudicator.ml.NoteLocator
import com.noteadjudicator.ml.PieceSeparation
import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.PixelMask
import com.noteadjudicator.vision.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * The seam between a model and the arithmetic.
 *
 * These tests do not check that any model is any good — no model exists yet, and one cannot exist
 * until there are labelled captures to train it on. They check the property that has to hold
 * whatever the model turns out to be: that a model changes *which pixels are paper* and changes
 * nothing else, and that the paths which withhold a payout still withhold it.
 */
class LearnedLocatorTest {

    private val d = Denominations.R500

    /** A locator that returns a rectangle covering a known share of the frame. */
    private class FixedMask(private val fraction: Double) : NoteLocator {
        override val name = "fixed-$fraction"
        override fun locate(argb: IntArray, width: Int, height: Int, frame: com.noteadjudicator.vision.RectI): NoteLocator.Result {
            // The segmenter asks for a frame-sized mask, which is narrower than the whole image.
            val f = FrameGeometry
                .frame(width.toDouble() / height, Denominations.R500.aspectRatio, noteLandscape = true)
                .toPixels(width, height)
            val mask = PixelMask(f.width, f.height)
            val rows = (f.height * fraction).toInt()
            for (y in 0 until rows) for (x in 0 until f.width) mask.data[y * f.width + x] = true
            return NoteLocator.Result.Located(
                mask = mask,
                maskLoose = mask,
                maskTight = mask,
                evidence = listOf(
                    ModelEvidence(
                        model = "fixed", weightsSha256 = "0".repeat(64),
                        question = ModelEvidence.Question.WHERE_IS_THE_NOTE,
                        score = 1f, threshold = 0.5f, elapsedMs = 0,
                    ),
                ),
            )
        }
    }

    private class AlwaysDeclines : NoteLocator {
        override val name = "declines"
        override fun locate(argb: IntArray, width: Int, height: Int, frame: com.noteadjudicator.vision.RectI) =
            NoteLocator.Result.Declined("no weights in this build")
    }

    private fun measure(locator: NoteLocator?): com.noteadjudicator.vision.Measurement {
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/real_500_on_dark_mat.png"))
        val px = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, px, 0, image.width)
        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)
        return NoteSegmenter.measure(px, image.width, image.height, frame, d.areaCm2, locator = locator)
    }

    @Test
    fun `the arithmetic follows the model's mask and not the colours`() {
        // Half the frame, so half the note's area — computed by the same code that has always
        // computed it, from a mask that owes nothing to colour distance.
        val m = measure(FixedMask(0.5))
        assertEquals(d.areaCm2 * 0.5, m.largestPieceCm2, d.areaCm2 * 0.02)
    }

    @Test
    fun `a locator that declines leaves the measurement exactly as it was`() {
        val classical = measure(null)
        val declined = measure(AlwaysDeclines())
        assertEquals(classical.largestPieceCm2, declined.largestPieceCm2, 0.0001)
        assertEquals(classical.quality, declined.quality)
        assertEquals(classical.pieceCount, declined.pieceCount)
    }

    @Test
    fun `a note that is not flat is not valued`() {
        val notFlat = Flatness.Assessment.NotFlat(
            ModelEvidence(
                model = "flatness", weightsSha256 = "a".repeat(64),
                question = ModelEvidence.Question.IS_IT_FLAT,
                score = 0.91f, threshold = Flatness.NOT_FLAT_THRESHOLD, elapsedMs = 12,
            ),
        )
        assertTrue(
            "a lifted edge hides real paper, so no figure follows from this capture",
            MeasurementFitness.verdictUnsupported(
                Quality.OK, MutilatedType.PORTION_MISSING, pieceCount = 1,
                textElementsSeen = 150, flatness = notFlat,
            ),
        )
    }

    @Test
    fun `an answer too close to its own threshold is not an answer`() {
        val onTheFence = Flatness.Assessment.AskTheOperator(
            ModelEvidence(
                model = "flatness", weightsSha256 = "a".repeat(64),
                question = ModelEvidence.Question.IS_IT_FLAT,
                score = Flatness.NOT_FLAT_THRESHOLD + 0.01f,
                threshold = Flatness.NOT_FLAT_THRESHOLD, elapsedMs = 12,
            ),
        )
        assertTrue(
            MeasurementFitness.verdictUnsupported(
                Quality.OK, MutilatedType.PORTION_MISSING, pieceCount = 1,
                textElementsSeen = 150, flatness = onTheFence,
            ),
        )
    }

    @Test
    fun `with no flatness model the app behaves as it did before one existed`() {
        assertFalse(
            MeasurementFitness.verdictUnsupported(
                Quality.OK, MutilatedType.PORTION_MISSING, pieceCount = 1, textElementsSeen = 150,
            ),
        )
    }

    @Test
    fun `finding the third piece may not release a payout on its own`() {
        // Declared in more than two pieces, the camera saw one sheet, so the verdict is currently
        // withheld. A model finding the taped joins turns that into a payout — which is the one
        // direction a model must not move a capture by itself.
        val report = ModelReport(
            listOf(
                ModelEvidence(
                    model = "seams", weightsSha256 = "b".repeat(64),
                    question = ModelEvidence.Question.HOW_MANY_PIECES,
                    score = 0.88f, threshold = PieceSeparation.SEAM_THRESHOLD, elapsedMs = 20,
                ),
            ),
        )
        val finding = PieceSeparation.assess(
            report = report,
            classicalPieceCount = 1,
            modelPieceCount = 3,
            seams = listOf(
                PieceSeparation.Seam(PieceSeparation.Seam.Orientation.VERTICAL, 0.34f, 0.88f),
                PieceSeparation.Seam(PieceSeparation.Seam.Orientation.VERTICAL, 0.67f, 0.81f),
            ),
            declaredMoreThanTwo = true,
        )
        finding as PieceSeparation.Finding.FoundMorePieces
        assertTrue(
            "raising the count here lifts a refusal and pays out, so a person must confirm it",
            finding.needsConfirmation,
        )
        assertEquals(2, finding.seams.size)
    }

    @Test
    fun `finding extra pieces that only shrink the largest one needs no confirmation`() {
        val report = ModelReport(
            listOf(
                ModelEvidence(
                    model = "seams", weightsSha256 = "b".repeat(64),
                    question = ModelEvidence.Question.HOW_MANY_PIECES,
                    score = 0.88f, threshold = PieceSeparation.SEAM_THRESHOLD, elapsedMs = 20,
                ),
            ),
        )
        val finding = PieceSeparation.assess(
            report = report,
            classicalPieceCount = 1,
            modelPieceCount = 2,
            seams = listOf(PieceSeparation.Seam(PieceSeparation.Seam.Orientation.VERTICAL, 0.5f, 0.9f)),
            declaredMoreThanTwo = false,
        )
        finding as PieceSeparation.Finding.FoundMorePieces
        assertFalse(finding.needsConfirmation)
    }

    @Test
    fun `an empty model report never claims a check that did not run`() {
        assertTrue(ModelReport.none.unanswered(ModelEvidence.Question.IS_IT_FLAT))
        assertFalse(ModelReport.none.consulted)
        assertEquals(Flatness.Assessment.Flat, Flatness.assess(ModelReport.none))
    }
}
