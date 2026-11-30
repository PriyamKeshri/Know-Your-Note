package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.BanknoteCheck
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.JoinDetector
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.PixelMask
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * An object that fills the frame must be shaped like the note it claims to be.
 *
 * The capture behind this measured a plain sheet as 84.5% of a ₹500 and paid the face value. Every
 * other gate passed it: contrast was 102.3, the band was under a centimetre wide, and the frame
 * was not overfilled. Nothing asked whether the object was note-shaped.
 */
class BanknoteCheckTest {

    private val d = Denominations.R500

    private fun maskOf(name: String): Pair<PixelMask?, Double> {
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/$name"))
        val w = image.width
        val h = image.height
        val px = IntArray(w * h)
        image.getRGB(0, 0, w, h, px, 0, w)
        val frame = FrameGeometry
            .frame(w.toDouble() / h, d.aspectRatio, noteLandscape = true)
            .toPixels(w, h)
        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2, buildMask = true)
        return JoinDetector.maskFrom(m.maskArgb, m.maskWidth, m.maskHeight) to m.largestPieceFraction
    }

    /** A solid rectangle of a chosen aspect, filling a chosen share of the frame. */
    private fun rectangle(aspect: Double, coverage: Double): PixelMask {
        val w = 600
        val h = 400
        val mask = PixelMask(w, h)
        val area = coverage * w * h
        var rw = kotlin.math.sqrt(area * aspect)
        var rh = area / rw
        rw = rw.coerceAtMost(w.toDouble() - 2)
        rh = rh.coerceAtMost(h.toDouble() - 2)
        val x0 = ((w - rw) / 2).toInt()
        val y0 = ((h - rh) / 2).toInt()
        for (y in y0 until (y0 + rh).toInt()) {
            for (x in x0 until (x0 + rw).toInt()) mask.data[y * w + x] = true
        }
        return mask
    }

    @Test
    fun `no real note in the corpus is refused for its shape`() {
        val notes = File("src/test/resources/notes").listFiles()
            ?.map { it.name }
            ?.filter { it.endsWith(".png") && "no_note" !in it }
            ?.sorted()
            .orEmpty()
        assertTrue("no fixtures found", notes.isNotEmpty())

        for (name in notes) {
            val (mask, coverage) = maskOf(name)
            val f = BanknoteCheck.assess(mask, d.aspectRatio, coverage)
            println("  %-34s coverage=%5.1f%% aspect=%.2f fill=%.2f %s".format(
                name, coverage * 100, f.observedAspect, f.fill,
                if (!f.shapeWasChecked) "(below the shape threshold)"
                else if (f.notShapedLikeANote) "<- REFUSED: ${f.reason}" else "ok",
            ))
            assertFalse(
                "$name is a real banknote and must not be refused: ${f.reason}",
                f.notShapedLikeANote,
            )
        }
    }

    @Test
    fun `a square object filling the frame is not a banknote`() {
        val f = BanknoteCheck.assess(rectangle(aspect = 1.0, coverage = 0.85), d.aspectRatio, 0.85)
        println("  square    aspect=%.2f fill=%.2f -> %s".format(f.observedAspect, f.fill, f.reason))
        assertTrue("a square measured at 85% of a ₹500 must be refused", f.notShapedLikeANote)
    }

    @Test
    fun `an A4 sheet filling the frame is not a banknote`() {
        // A4 is 1.41; a ₹500 is 2.27. A sheet of office paper is the object most likely to be
        // photographed by mistake, and it is nowhere near note-shaped.
        val f = BanknoteCheck.assess(rectangle(aspect = 1.41, coverage = 0.85), d.aspectRatio, 0.85)
        println("  A4        aspect=%.2f fill=%.2f -> %s".format(f.observedAspect, f.fill, f.reason))
        assertTrue("a sheet of A4 measured at 85% of a ₹500 must be refused", f.notShapedLikeANote)
    }

    @Test
    fun `a note-shaped object at the right aspect is allowed through`() {
        val f = BanknoteCheck.assess(rectangle(d.aspectRatio, 0.85), d.aspectRatio, 0.85)
        println("  note-shaped aspect=%.2f fill=%.2f".format(f.observedAspect, f.fill))
        assertFalse("the correct shape must pass", f.notShapedLikeANote)
    }

    @Test
    fun `a badly mutilated note is never judged on its shape`() {
        // A real fixture, 100_new_ragged_tear_35.png, sits at 65% with a bounding box of
        // 1.56. A surviving piece can be any shape at all. Demanding a rectangle here would refuse the
        // claims this app exists to process.
        val f = BanknoteCheck.assess(rectangle(aspect = 1.0, coverage = 0.65), d.aspectRatio, 0.65)
        assertFalse("shape must not be checked at low coverage", f.shapeWasChecked)
        assertFalse(f.notShapedLikeANote)
    }
}
