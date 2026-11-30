package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * A photograph of a genuinely spoiled ₹500 note, taken free-hand on a pale grey desk and then
 * aligned so its footprint sits on the frame.
 *
 * It is here as a *negative* case. The note's unprinted paper reads (211,206,186) against a desk
 * of (184,179,186) — a colour distance of 22, below the 30 the pipeline demands. Half the note is
 * therefore indistinguishable from the surface it is lying on, and no amount of thresholding can
 * recover it honestly. The requirement is that the app says so rather than inventing a figure,
 * because a fabricated area here decides how much money a person is handed.
 */
class RealPhotographTest {

    /** Writes the pipeline's own mask to core/build/diagnostics for eyeballing. */
    private fun dumpMask(m: com.noteadjudicator.vision.Measurement, name: String) {
        val argb = m.maskArgb ?: return
        val out = java.io.File("build/diagnostics").apply { mkdirs() }
        val img = java.awt.image.BufferedImage(
            m.maskWidth, m.maskHeight, java.awt.image.BufferedImage.TYPE_INT_ARGB,
        )
        img.setRGB(0, 0, m.maskWidth, m.maskHeight, argb, 0, m.maskWidth)
        ImageIO.write(img, "png", java.io.File(out, "$name-mask.png"))
    }

    private fun measure(file: String): Pair<com.noteadjudicator.vision.Measurement, com.noteadjudicator.rules.Adjudication> {
        val d = Denominations.R500
        val stream = requireNotNull(javaClass.getResourceAsStream("/notes/$file"))
        val image = ImageIO.read(stream)
        val pixels = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, pixels, 0, image.width)
        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)
        val m = NoteSegmenter.measure(
            pixels, image.width, image.height, frame, d.areaCm2, buildMask = true,
        )
        dumpMask(m, file.removeSuffix(".png"))
        return m to NoteRefundRules.adjudicate(d, m.largestPieceCm2, m.areaLowCm2, m.areaHighCm2)
    }

    /**
     * The same note, the same damage and the same alignment, re-shot on a dark mat. Only the
     * surface changes. This is the evidence behind the app telling operators to use one.
     */
    @Test
    fun `the same note on a dark mat measures correctly`() {
        val (m, a) = measure("real_500_on_dark_mat.png")

        println("real ₹500, re-shot on a dark mat")
        println("  quality        ${m.quality}")
        println("  contrast       %.1f".format(m.contrast))
        println("  sensitivity    %.3f".format(m.sensitivity))
        println("  pieces         ${m.pieceCount}")
        println("  largest piece  %.2f cm² (true 71.72)".format(m.largestPieceCm2))
        println("  uncertainty    %.1f – %.1f cm²".format(m.areaLowCm2, m.areaHighCm2))
        println("  verdict firm   ${a.verdictCertain}")
        println("  damage         %.1f %%".format(a.damagePercent))
        println("  verdict        ${a.verdict}, payable ₹${a.payableRupees}")

        assertEquals(Quality.OK, m.quality)
        assertTrue("the uncertainty band must not straddle a tier", a.verdictCertain)
        assertEquals(71.72, m.largestPieceCm2, 5.0)
        assertEquals(Verdict.HALF_VALUE, a.verdict)
        assertEquals(250, a.payableRupees)
    }

    @Test
    fun `a pale note on a pale desk is refused rather than guessed`() {
        val d = Denominations.R500
        val stream = requireNotNull(javaClass.getResourceAsStream("/notes/real_500_damaged.png"))
        val image = ImageIO.read(stream)
        val pixels = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, pixels, 0, image.width)

        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)

        val m = NoteSegmenter.measure(
            pixels, image.width, image.height, frame, d.areaCm2, buildMask = true,
        )
        dumpMask(m, "real_500_damaged")
        // Must pass the uncertainty band, as the app does. Without it the reading is treated as
        // exact and verdictCertain comes back true for free, which is exactly the reassurance this
        // case does not deserve.
        val a = NoteRefundRules.adjudicate(d, m.largestPieceCm2, m.areaLowCm2, m.areaHighCm2)

        println("real ₹500 photograph on a pale desk")
        println("  quality          ${m.quality}")
        println("  contrast         %.1f  (needs 30)".format(m.contrast))
        println("  sensitivity      %.3f".format(m.sensitivity))
        println("  uncertainty      %.1f – %.1f cm²".format(m.areaLowCm2, m.areaHighCm2))
        println("  verdict firm     ${a.verdictCertain}")
        println("  margin overflow  %.3f".format(m.overflow))
        println("  thresholds       high ${m.threshold}, low ${m.lowThreshold}")
        println("  pieces           ${m.pieceCount}")
        println("  largest piece    %.1f cm² of %.2f".format(m.largestPieceCm2, d.areaCm2))
        println("  damage           %.1f %%".format(a.damagePercent))
        println("  would report     ${a.verdict}, payable ₹${a.payableRupees}")

        // The pale-desk shot is no longer unusable — the chroma channel and hysteresis recover
        // most of the note — but it must still not claim to be a clean reading, because a quarter
        // of the note sits within a few units of the surface it is lying on.
        // My alignment of this free-hand shot was imperfect and the note does spill past the
        // frame. The app now says so instead of quietly measuring it anyway.
        assertNotEquals(
            "a shot this marginal must not come back as a clean reading",
            Quality.OK,
            m.quality,
        )
        assertFalse("must not be presented as reliable", m.reliable)
        assertFalse(
            "the band spans the full-value threshold, so the verdict is not firm",
            a.verdictCertain,
        )
    }
}
