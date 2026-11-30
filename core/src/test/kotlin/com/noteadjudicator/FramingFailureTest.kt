package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.Quality
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * From a real miss in the field: a ₹200 note framed to fill the viewfinder instead of aligned to
 * the rectangle. The note overruns the region the surface model is fitted from, so the model
 * becomes the note's own paper colour and only the dark printed features — thread, numerals,
 * serial — stand out from it. The app reported 4.76 cm² of 96.36, called it 95% damaged, rejected
 * a perfectly good note, and graded the reading OK.
 *
 * Being wrong here is survivable; being *confidently* wrong is not.
 */
class FramingFailureTest {

    @Test
    fun `a note framed to fill the viewfinder is never reported as a clean reading`() {
        val d = Denominations.R200
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/overflow_200_viewfinder.png"))
        val px = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, px, 0, image.width)

        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)

        val m = NoteSegmenter.measure(px, image.width, image.height, frame, d.areaCm2)
        val a = NoteRefundRules.adjudicate(d, m.largestPieceCm2, m.areaLowCm2, m.areaHighCm2)

        println("note filling the viewfinder")
        println("  quality        ${m.quality}")
        println("  largest piece  %.2f cm² of %.2f".format(m.largestPieceCm2, d.areaCm2))
        println("  pieces         ${m.pieceCount}")
        println("  band           %.2f – %.2f cm²".format(m.areaLowCm2, m.areaHighCm2))
        println("  band ratio     %.2fx".format(m.areaHighCm2 / m.areaLowCm2.coerceAtLeast(0.01)))
        println("  sensitivity    %.3f".format(m.sensitivity))
        println("  overflow       %.3f".format(m.overflow))
        println("  verdict        ${a.verdict} ₹${a.payableRupees}, certain=${a.verdictCertain}")

        assertNotEquals(
            "a badly framed note must not come back as a clean reading",
            Quality.OK,
            m.quality,
        )
        assertTrue("must not be presented as reliable", !m.reliable)
    }
}
