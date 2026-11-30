package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO
import kotlin.system.measureTimeMillis

/**
 * A capture that takes seconds looks like a hang to someone standing at a counter. This pins the
 * cost of one measurement at the resolution the app actually captures at.
 */
class PerformanceTest {

    private fun scaled(width: Int, height: Int): Triple<IntArray, Int, Int> {
        val src = ImageIO.read(javaClass.getResourceAsStream("/notes/real_500_on_dark_mat.png"))
        val out = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        out.createGraphics().apply {
            drawImage(src.getScaledInstance(width, height, java.awt.Image.SCALE_SMOOTH), 0, 0, null)
            dispose()
        }
        val px = IntArray(width * height)
        out.getRGB(0, 0, width, height, px, 0, width)
        return Triple(px, width, height)
    }

    private fun timeOne(width: Int, height: Int, buildMask: Boolean): Long {
        val (px, w, h) = scaled(width, height)
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)
        // warm the JIT
        repeat(2) { NoteSegmenter.measure(px, w, h, frame, d.areaCm2, buildMask) }
        val runs = 5
        return measureTimeMillis {
            repeat(runs) { NoteSegmenter.measure(px, w, h, frame, d.areaCm2, buildMask) }
        } / runs
    }

    @Test
    fun `a full-resolution capture measures quickly enough to feel instant`() {
        val capture = timeOne(1080, 1440, buildMask = true)
        val preview = timeOne(300, 400, buildMask = false)
        println("capture 1080x1440 : $capture ms")
        println("preview  300x400  : $preview ms")

        // A desktop JVM is a few times faster than a mid-range phone, so leave real headroom.
        assertTrue("capture took $capture ms", capture < 400)
        assertTrue("preview frame took $preview ms", preview < 40)
    }
}
