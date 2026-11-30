package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * Printing as dark as the surface must still count as paper, while a real hole of the same
 * darkness must not.
 *
 * This came from the field twice. On a ₹200 the intaglio block, the bleed lines and the maroon
 * "रुपये" were being read as missing paper; on a ₹100, "RESERVE" and the "100" numeral were.
 * Colour alone cannot separate near-black ink from a near-black table, so shape does the rest:
 * letterforms are thin strokes that erode away, a hole is a blob that survives.
 *
 * The fixture carries ink at (30,28,32) on a mat at (26,24,28) — four levels apart — plus one
 * round hole worth 1.1% of the note.
 */
class DarkPrintingTest {

    private val truthCm2 = 95.30      // 98.90% of a ₹200: everything but the hole

    @Test
    fun `near-black printing is counted and a real hole is not`() {
        val d = Denominations.R200
        val image = ImageIO.read(javaClass.getResourceAsStream("/notes/darkink_200_on_dark_mat.png"))
        val px = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, px, 0, image.width)
        val frame = FrameGeometry
            .frame(image.width.toDouble() / image.height, d.aspectRatio, noteLandscape = true)
            .toPixels(image.width, image.height)

        val m = NoteSegmenter.measure(px, image.width, image.height, frame, d.areaCm2)

        println("near-black ink on a near-black mat")
        println("  measured %.2f cm² (true %.2f)".format(m.largestPieceCm2, truthCm2))
        println("  damage   %.1f %% (true %.1f %%)".format(
            100 - m.largestPieceCm2 / d.areaCm2 * 100, 100 - truthCm2 / d.areaCm2 * 100))
        println("  quality  ${m.quality}")

        // Most of the printing comes back. What does not is the solid numeral block: it is a blob,
        // so the shape rule rejects it, and here it sits four levels from the mat, so the colour
        // rule rejects it too. That combination — a solid, enclosed block of ink as dark as the
        // surface — is genuinely ambiguous from a photograph, and the app leans towards leaving it
        // out, because reclaiming it wrongly is the direction that overpays.
        //
        // The fixture is deliberately harsher than reality, and it should not be read as a case
        // against dark mats. It is built at four levels of separation to stress the reclaim path;
        // a real black mat does not do this, because the exposure that renders the mat black
        // lifts the note well clear of it. On real_500_on_dark_mat.png the margin sits at
        // luminance 24 — black by any practical measure — and the note reads 67.17 cm² of a true
        // 71.72 at contrast 104.6 against a threshold of 30, quality OK, correct verdict. That
        // photograph is the app's reference good case.
        //
        // So the shooting guidance names a pale surface and not a black one: pale is the failure
        // that shows up in real captures, and it is the one the operator will reach for anyway.
        assertTrue(
            "most of the dark printing should be reclaimed, measured %.2f of a true %.2f"
                .format(m.largestPieceCm2, truthCm2),
            m.largestPieceCm2 > truthCm2 - 6.0,
        )

        // ...and the hole must still be missing. If it were filled too the note would measure the
        // full 96.36 and the app would be overpaying.
        assertTrue(
            "the hole was filled in as well: measured %.2f".format(m.largestPieceCm2),
            m.largestPieceCm2 < d.areaCm2 - 0.4,
        )
    }
}
