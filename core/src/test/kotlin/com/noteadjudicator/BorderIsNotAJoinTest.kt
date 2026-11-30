package com.noteadjudicator

import com.noteadjudicator.vision.JoinDetector
import com.noteadjudicator.vision.PixelMask
import com.noteadjudicator.vision.RectI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A banknote's own printed border is not a join.
 *
 * From the field, 29 September. An intact ₹100 — one piece, no damage, quality OK, contrast 146.0,
 * threshold sensitivity 0.000, margin overflow 0.009 — was refused a verdict because the scan
 * returned two lines:
 *
 * ```
 * {"angleDeg": 0, "rho":  373, "score": 21.91}
 * {"angleDeg": 3, "rho": -362, "score": 15.45}
 * ```
 *
 * Those rho values sit at the extremes of the frame. They are the note's top and bottom borders.
 *
 * Neither of the two filters could catch them. Score could not: a printed border really is darker
 * than the paper either side of it. Continuity could not, and this is the instructive part — a
 * printed border is *perfectly* continuous along its whole length, which is exactly the property
 * continuity was added to reward. The two filters that worked on the taped note were both blind to
 * this, because both ask what the line looks like and neither asks where it is.
 *
 * Only geometry separates them: a join divides a note into two pieces, and a border leaves nothing
 * on one side of itself.
 */
class BorderIsNotAJoinTest {

    /** A pale note on a dark mat, with a dark line drawn across it at a chosen height. */
    private fun noteWithLine(lineAtFraction: Double): Triple<IntArray, Int, Int> {
        val w = 600
        val h = 280
        val px = IntArray(w * h) { 0xFF101010.toInt() }      // dark mat
        val inset = 8
        for (y in inset until h - inset) {
            for (x in inset until w - inset) px[y * w + x] = 0xFFD8D4C8.toInt()   // paper
        }
        val lineY = (h * lineAtFraction).toInt()
        for (y in lineY - 1..lineY + 1) {
            if (y <= inset || y >= h - inset) continue
            for (x in inset until w - inset) px[y * w + x] = 0xFF4A4A44.toInt()   // ink
        }
        return Triple(px, w, h)
    }

    private fun scan(lineAtFraction: Double): JoinDetector.Result {
        val (px, w, h) = noteWithLine(lineAtFraction)
        val mask = PixelMask(w, h)
        for (y in 8 until h - 8) for (x in 8 until w - 8) mask.data[y * w + x] = true
        return JoinDetector.detect(px, w, h, mask, frame = RectI(0, 0, w, h))
    }

    @Test
    fun `a line across the middle is a join`() {
        val r = scan(0.50)
        println("middle line: best=%.1f joins=%d".format(r.bestScore, r.joins.size))
        assertTrue("a line dividing the note in two must be reported", r.foundAJoin)
    }

    @Test
    fun `a line hugging the top edge is a border, not a join`() {
        val r = scan(0.055)
        println("top border:  best=%.1f joins=%d".format(r.bestScore, r.joins.size))
        assertEquals(
            "a line that leaves almost nothing on one side of it cannot separate two pieces " +
                "(scored %.1f)".format(r.bestScore),
            0, r.joins.size,
        )
    }

    @Test
    fun `a line hugging the bottom edge is a border too`() {
        val r = scan(0.945)
        println("bottom border: best=%.1f joins=%d".format(r.bestScore, r.joins.size))
        assertEquals(0, r.joins.size)
    }
}
