package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/** What margin overflow actually reads on real photographs versus synthetic ones. */
class OverflowCalibrationTest {

    private fun overflowOf(file: String, denomId: String): Double? {
        val d = Denominations.byId(denomId)!!
        val stream = javaClass.getResourceAsStream("/notes/$file") ?: return null
        val im = ImageIO.read(stream)
        val px = IntArray(im.width * im.height)
        im.getRGB(0, 0, im.width, im.height, px, 0, im.width)
        val fr = FrameGeometry.frame(im.width.toDouble() / im.height, d.aspectRatio, true)
            .toPixels(im.width, im.height)
        return NoteSegmenter.measure(px, im.width, im.height, fr, d.areaCm2).overflow
    }

    @Test
    fun `a correctly framed note never trips the overflow warning`() {
        // Including one with a drop shadow hugging its edge and a textured surface, since the
        // warning fires on the margin just outside the frame and that is where a shadow lands.
        listOf(
            "framed_500_with_shadow.png" to "500",
            "real_500_on_dark_mat.png" to "500",
            "100_new_soiled_00.png" to "100_new",
            "100_new_corner_loss_08.png" to "100_new",
            "200_soiled_00.png" to "200",
            "500_corner_loss_10.png" to "500",
        ).forEach { (file, denom) ->
            val overflow = overflowOf(file, denom) ?: return@forEach
            assertTrue("$file read overflow $overflow", overflow < 0.08)
        }
    }

    private fun report(file: String, denomId: String) {
        val d = Denominations.byId(denomId)!!
        val stream = javaClass.getResourceAsStream("/notes/$file") ?: return
        val im = ImageIO.read(stream)
        val px = IntArray(im.width * im.height)
        im.getRGB(0, 0, im.width, im.height, px, 0, im.width)
        val fr = FrameGeometry.frame(im.width.toDouble() / im.height, d.aspectRatio, true)
            .toPixels(im.width, im.height)
        val m = NoteSegmenter.measure(px, im.width, im.height, fr, d.areaCm2)
        println(
            "%-34s overflow=%.3f  quality=%-17s area=%6.2f".format(
                file, m.overflow, m.quality, m.largestPieceCm2,
            ),
        )
    }

    @Test
    fun `overflow readings across every fixture`() {
        println("--- correctly framed, with a real drop shadow ---")
        report("framed_500_with_shadow.png", "500")
        println("--- real photographs ---")
        report("real_500_on_dark_mat.png", "500")
        report("real_500_damaged.png", "500")
        println("--- deliberately misframed ---")
        report("overflow_200_viewfinder.png", "200")
        println("--- synthetic, correctly framed ---")
        listOf(
            "100_new_soiled_00.png" to "100_new",
            "100_new_corner_loss_08.png" to "100_new",
            "200_soiled_00.png" to "200",
            "500_soiled_00.png" to "500",
            "500_corner_loss_10.png" to "500",
        ).forEach { (f, d) -> report(f, d) }
    }
}
