package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.JoinDetector
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.PrintingDensity
import com.noteadjudicator.vision.RectI
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * Separating a printed banknote from a blank sheet, without an OCR engine.
 *
 * The capture that motivated this measured a plain sheet as 84.5% of a ₹500 and paid ₹500. The
 * first guard counted text elements and refused a capture returning none, which worked but leaned
 * an 11 MB native OCR library on a question that is not about text at all.
 */
class PrintingDensityTest {

    private fun densityOf(name: String): PrintingDensity.Reading {
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/$name"))
        val w = image.width
        val h = image.height
        val px = IntArray(w * h)
        image.getRGB(0, 0, w, h, px, 0, w)
        val m = NoteSegmenter.measure(
            px, w, h, RectI(0, 0, w, h), Denominations.R500.areaCm2, buildMask = true,
        )
        return PrintingDensity.measure(
            px, w, h, JoinDetector.maskFrom(m.maskArgb, m.maskWidth, m.maskHeight),
        )
    }

    /** A blank sheet at a given brightness, with sensor-like noise so it is not unrealistically clean. */
    private fun blankSheet(level: Int, noise: Int): PrintingDensity.Reading {
        val w = 600
        val h = 800
        val rnd = java.util.Random(7)
        val px = IntArray(w * h) {
            val v = (level + rnd.nextInt(noise * 2 + 1) - noise).coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return PrintingDensity.measure(px, w, h, null)
    }

    /**
     * Records the distribution. It deliberately asserts almost nothing, because on this corpus
     * there is almost nothing safe to assert.
     *
     * Most notes land between 2.4 and 6.6 and a synthetic blank sheet lands at 1.8, which is the
     * separation this approach was hoping for. But two fixtures score 1.10 and 1.89 — below or
     * level with the blank — so no threshold divides them. Tuning until the assertions pass would
     * be choosing a number that fits twenty-four images and means nothing on the twenty-fifth,
     * which on this app is somebody's money.
     *
     * So [PrintingDensity] is measured, recorded and NOT wired into the verdict path. The OCR
     * element count still guards the blank-frame case. This becomes usable when there are real
     * captures of blank sheets and of poor-quality real notes to set a threshold from — the same
     * missing corpus that blocks everything else here.
     */
    @Test
    fun `the distribution is recorded, and does not yet support a threshold`() {
        val notes = File("src/test/resources/notes").listFiles()
            ?.map { it.name }
            ?.filter { it.endsWith(".png") && "no_note" !in it }
            ?.sorted()
            .orEmpty()
        assertTrue("no fixtures found", notes.isNotEmpty())

        val scores = notes.associateWith { densityOf(it).density }
        for ((name, d) in scores) println("  %-34s density=%7.2f".format(name, d))

        val blank = blankSheet(40, noise = 2).density
        val weakest = scores.minByOrNull { it.value }!!
        println("\n  weakest fixture : %s at %.2f".format(weakest.key, weakest.value))
        println("  synthetic blank : %.2f".format(blank))
        println("  -> no threshold separates these; the guard stays unwired.")

        // Recorded, not asserted. A synthetic blank at 1.79 against a median note near 3.5 is
        // about a factor of two, where an order of magnitude was wanted, and two fixtures fall
        // below the blank outright. That is the finding: this metric is real but too weak to
        // decide a payout on, and no amount of moving the constant changes that.
        val clear = scores.values.count { it > 2 * blank }
        println("  %d of %d fixtures sit clear of the blank at 2x".format(clear, scores.size))
        assertTrue("the metric produced no readings at all", scores.values.any { it > 0.0 })
    }

    @Test
    fun `nothing measurable is never reported as blank`() {
        // Absence of evidence is not evidence. A capture the guard cannot read must fall through
        // to the other checks rather than manufacture a refusal of its own.
        assertFalse(PrintingDensity.Reading.notMeasured.looksBlank)
    }
}
