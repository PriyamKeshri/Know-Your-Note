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
 * What the app does when the thing in the frame is not a banknote.
 *
 * It cannot tell: it measures whatever lies inside the rectangle, and that is the design — the
 * operator placing the note is what makes the reading mean anything. What it must not do is dress
 * an arbitrary object in the language of an adjudication. These pin the floor below which nothing
 * is reported as a measurement, and record honestly how far that protection goes.
 */
class NoNoteInFrameTest {

    private val d = Denominations.R500

    /** A frame of plain background with one blob of the given share of the note's area. */
    private fun frameWithBlob(fractionOfNote: Double) = run {
        val w = 600
        val h = 300
        val px = IntArray(w * h) { 0xFF202020.toInt() }          // dark mat
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)
        val target = (frame.width.toLong() * frame.height * fractionOfNote).toInt()
        val side = Math.sqrt(target.toDouble()).toInt()
        for (y in 0 until side) {
            for (x in 0 until side) {
                val px0 = frame.left + frame.width / 2 - side / 2 + x
                val py0 = frame.top + frame.height / 2 - side / 2 + y
                if (px0 in 0 until w && py0 in 0 until h) px[py0 * w + px0] = 0xFFE8E4DA.toInt()
            }
        }
        NoteSegmenter.measure(px, w, h, frame, d.areaCm2, false)
    }

    @Test
    fun `a piece too small to be any note is not reported as a measurement`() {
        // Under both refund tables this can never be paid — rule 8(2) needs 40% for even half
        // value, rule 8(1) more than 50% — so a reading here can change no payout, only mislead.
        assertEquals(Quality.NO_NOTE_DETECTED, frameWithBlob(0.04).quality)
    }

    @Test
    fun `a piece large enough to matter is still measured`() {
        // The floor must not swallow real notes. The smallest largest-piece any fixture in this
        // suite produces is 27.5%, so the gap is wide, but this pins the near side of it.
        assertTrue(frameWithBlob(0.30).quality != Quality.NO_NOTE_DETECTED)
    }

    @Test
    fun `a photograph with no banknote in it is never called a sound reading`() {
        // A room, no note anywhere. The app measures something — it always will, that is what a
        // measuring instrument does — but it must not present the result as reliable. This is the
        // limit of the protection, recorded rather than glossed: a large object in frame is still
        // measured as though it were a note, and only the operator prevents that.
        val img = ImageIO.read(javaClass.getResourceAsStream("/notes/no_note_room_scene.png"))
        val w = img.width
        val h = img.height
        val px = IntArray(w * h)
        img.getRGB(0, 0, w, h, px, 0, w)
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)
        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2, false)
        assertTrue("a room was reported as a sound measurement", m.quality != Quality.OK)
    }
}
