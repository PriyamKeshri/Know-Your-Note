package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.testing.assertTrue
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.RectI
import kotlin.test.Test

/**
 * The direction that must never be got wrong: area which is genuinely missing has to stay missing.
 *
 * The ink-reclaim logic exists to recover printing mistaken for a hole, and every rule of that
 * kind risks over-reaching into real damage — which pays out money that is not owed. This pins
 * the boundary at the hardest place for it to hold, a bite taken out of the note's edge, where
 * missing paper and dark printing sit directly against each other.
 */
class EdgePrintingTest {

    private val background = 0xFF101010.toInt()
    private val noteColour = 0xFFD8C7E8.toInt()

    private fun fill(px: IntArray, w: Int, rect: RectI, colour: Int) {
        for (y in rect.top until rect.bottom) {
            for (x in rect.left until rect.right) px[y * w + x] = colour
        }
    }

    @Test
    fun `a bite out of the note's edge is never reclaimed`() {
        val w = 600
        val h = 800
        val px = IntArray(w * h) { background }
        val d = Denominations.R200
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)
        fill(px, w, frame, noteColour)

        // Roughly a tenth of the note, open to the surround rather than enclosed by paper.
        val biteLeft = frame.left + frame.width / 3
        fill(
            px, w,
            RectI(biteLeft, frame.top, biteLeft + frame.width / 5, frame.top + frame.height / 2),
            background,
        )

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)
        assertTrue(
            "a missing bite was reclaimed as note: measured ${m.largestPieceFraction * 100}%",
            m.largestPieceFraction < 0.95,
        )
    }
}
