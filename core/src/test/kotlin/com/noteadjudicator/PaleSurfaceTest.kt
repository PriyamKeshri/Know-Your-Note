package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertTrue
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.Quality
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * A banknote photographed on a white desk, which is what people actually do.
 *
 * Banknote paper is pale by design. On a pale surface the segmenter keeps the note's printed areas
 * — which stand out — and discards its unprinted paper along with the desk, so the area comes in
 * short and the claim is underpaid. Five real Type I ₹500s taken this way filled 38% to 56% of
 * their own bounding box, against 68% to 100% for the same kind of damage on a dark mat.
 *
 * [Quality.LOW_CONTRAST] could not catch it, and the reason is worth keeping: contrast is measured
 * over what was detected. On these captures that is the printing, which contrasts strongly, so
 * contrast read 73 to 80 against a threshold of 30 while the reading was quietly short. A gate
 * that inspects only what it found cannot notice what it dropped, so this one measures the surface
 * instead.
 */
class PaleSurfaceTest {

    private val d = Denominations.R500

    private fun quality(name: String): Quality {
        val img = ImageIO.read(javaClass.getResourceAsStream("/notes/$name"))
        val w = img.width
        val h = img.height
        val px = IntArray(w * h)
        img.getRGB(0, 0, w, h, px, 0, w)
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)
        return NoteSegmenter.measure(px, w, h, frame, d.areaCm2, false).quality
    }

    @Test
    fun `a note on a white desk is not reported as a sound reading`() {
        for (i in 1..2) {
            assertEquals(
                Quality.SURFACE_TOO_PALE,
                quality("real_500_type1_pale_desk_$i.png"),
            )
        }
    }

    @Test
    fun `a dark mat is left alone`() {
        // The gate must not cost anything on a capture taken as the app asks for. Every fixture
        // shot on a dark mat measures between 21 and 50 mean luminance; the threshold is 130.
        for (name in listOf("real_500_on_dark_mat.png", "500_soiled_00.png",
                            "500_ragged_tear_55.png", "darkink_200_on_dark_mat.png")) {
            assertTrue("$name was wrongly called pale", quality(name) != Quality.SURFACE_TOO_PALE)
        }
    }
}
