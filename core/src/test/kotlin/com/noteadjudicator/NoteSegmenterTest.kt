package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.PixelMask
import com.noteadjudicator.vision.Quality
import com.noteadjudicator.vision.RectI
import com.noteadjudicator.vision.connectedComponents
import com.noteadjudicator.vision.fillSmallHoles
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertNotEquals
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Synthetic notes on a synthetic background. Because the frame defines the scale, a rectangle
 * covering a known fraction of the frame must come back as that same fraction of the note's
 * published area, whatever the pixel dimensions are.
 */
class NoteSegmenterTest {

    private val background = 0xFF101010.toInt()
    private val noteColour = 0xFFD8C7E8.toInt()

    private fun canvas(w: Int, h: Int) = IntArray(w * h) { background }

    private fun argb(r: Double, g: Double, b: Double): Int {
        fun c(v: Double) = v.roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
    }

    private fun fill(px: IntArray, w: Int, rect: RectI, colour: Int) {
        for (y in rect.top until rect.bottom) {
            for (x in rect.left until rect.right) px[y * w + x] = colour
        }
    }

    @Test
    fun `an intact note filling the frame measures the full published area`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val frame = FrameGeometry
            .frame(w.toDouble() / h, Denominations.R500.aspectRatio, true)
            .toPixels(w, h)
        fill(px, w, frame, noteColour)

        val m = NoteSegmenter.measure(px, w, h, frame, Denominations.R500.areaCm2)

        assertEquals(Quality.OK, m.quality)
        assertEquals(99.0, m.largestPieceCm2, 1.0)
        assertEquals(100.0, m.largestPieceFraction * 100, 0.5)
    }

    @Test
    fun `a note spilling past the frame is flagged rather than measured`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)

        // Note overruns the frame by 5% of its width, which is wider than the detection margin.
        val grow = (frame.width * 0.05).toInt()
        fill(
            px,
            w,
            RectI(frame.left - grow, frame.top - grow, frame.right + grow, frame.bottom + grow)
                .clampTo(w, h),
            noteColour,
        )

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)

        assertEquals(Quality.FRAME_OVERFILLED, m.quality)
        assertTrue("margin overflow was ${m.overflow}", m.overflow > 0.9)
    }

    @Test
    fun `a note barely distinguishable from the surface is flagged as low contrast`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)

        // Distance from the 0x101010 background works out to 28, just under the contrast floor.
        fill(px, w, frame, 0xFF2C2C2C.toInt())

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)

        assertEquals(Quality.LOW_CONTRAST, m.quality)
        assertTrue("contrast was ${m.contrast}", m.contrast < 30.0)
    }

    @Test
    fun `a note torn to sixty percent measures sixty percent of the area`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)

        val keptWidth = (frame.width * 0.60).toInt()
        fill(px, w, RectI(frame.left, frame.top, frame.left + keptWidth, frame.bottom), noteColour)

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)

        assertEquals(Quality.OK, m.quality)
        // 60% of 99.00 cm2, allowing a little for the morphological open/close eroding the edge.
        assertEquals(59.4, m.largestPieceCm2, 1.5)
        assertEquals(1, m.pieceCount)
    }

    @Test
    fun `only the largest undivided piece counts`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)

        // Two separated pieces: 45% and 25% of the frame, with a clear gap between them.
        val big = (frame.width * 0.45).toInt()
        val small = (frame.width * 0.25).toInt()
        fill(px, w, RectI(frame.left, frame.top, frame.left + big, frame.bottom), noteColour)
        fill(px, w, RectI(frame.right - small, frame.top, frame.right, frame.bottom), noteColour)

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)

        assertEquals(2, m.pieceCount)
        assertTrue(m.fragmented)
        assertEquals(0.45 * 99.0, m.largestPieceCm2, 1.5)
        // The total is larger, but the rules act on the largest piece alone.
        assertTrue(m.totalDetectedCm2 > m.largestPieceCm2)
    }

    @Test
    fun `an empty frame reports no note`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val frame = FrameGeometry
            .frame(w.toDouble() / h, Denominations.R500.aspectRatio, true)
            .toPixels(w, h)

        val m = NoteSegmenter.measure(px, w, h, frame, Denominations.R500.areaCm2)

        assertEquals(Quality.NO_NOTE_DETECTED, m.quality)
        assertEquals(0.0, m.largestPieceCm2, 1e-9)
    }

    @Test
    fun `a hole in the note is excluded from the measured area`() {
        val w = 600
        val h = 800
        val px = canvas(w, h)
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)

        fill(px, w, frame, noteColour)
        // Punch out a hole worth roughly a quarter of the frame.
        val holeW = frame.width / 2
        val holeH = frame.height / 2
        val hx = frame.left + (frame.width - holeW) / 2
        val hy = frame.top + (frame.height - holeH) / 2
        fill(px, w, RectI(hx, hy, hx + holeW, hy + holeH), background)

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)

        // 75% of the note remains; a large hole is missing paper and must not be filled back in.
        assertEquals(0.75 * 99.0, m.largestPieceCm2, 2.0)
    }

    @Test
    fun `a hard shadow across a pale surface is flagged as an unstable edge`() {
        val w = 600
        val h = 800
        val d = Denominations.R500
        val frame = FrameGeometry.frame(w.toDouble() / h, d.aspectRatio, true).toPixels(w, h)

        // Pale desk, stone-grey note, a 45% brightness ramp across the frame and some print
        // texture. The measurement stays close, but the edge is soft enough that it must be
        // reported as unreliable rather than acted on.
        val px = IntArray(w * h)
        val keptWidth = (frame.width * 0.60).toInt()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val onNote = y >= frame.top && y < frame.bottom &&
                    x >= frame.left && x < frame.left + keptWidth
                val texture = if (onNote) 20.0 * sin(x / 3.0) * cos(y / 5.0) else 0.0
                val base = if (onNote) doubleArrayOf(196.0, 190.0, 176.0) else doubleArrayOf(240.0, 240.0, 240.0)
                val ramp = 0.55 + 0.90 * (x.toDouble() / (w - 1))
                px[y * w + x] = argb(
                    (base[0] + texture) * ramp,
                    (base[1] + texture) * ramp,
                    (base[2] + texture) * ramp,
                )
            }
        }

        val m = NoteSegmenter.measure(px, w, h, frame, d.areaCm2)

        assertNotEquals(
            "a surface that blows out to white cannot yield a clean reading",
            Quality.OK,
            m.quality,
        )
        assertFalse("must not be reported as reliable", m.reliable)
        // The band must at least bracket the figure it describes, however wrong that figure is.
        assertTrue(
            "band ${m.areaLowCm2}-${m.areaHighCm2} does not contain ${m.largestPieceCm2}",
            m.largestPieceCm2 in m.areaLowCm2..m.areaHighCm2,
        )
        // The measured area is deliberately not asserted. This surface blows out to pure white on
        // the lit side, so it cannot be modelled; the pipeline's job is to refuse the reading.
        // The measured area is deliberately not asserted. This surface blows out to pure white on
        // the lit side, so it cannot be modelled and the note stands only ~29 apart from it in the
        // shade; the pipeline's job here is to refuse the reading, not to get it right.
    }

    @Test
    fun `frame geometry keeps the note aspect ratio`() {
        val norm = FrameGeometry.frame(0.75, Denominations.R500.aspectRatio, true)
        val rect = norm.toPixels(600, 800)
        assertEquals(Denominations.R500.aspectRatio, rect.width.toDouble() / rect.height, 0.02)
    }

    @Test
    fun `rotating the frame flips the aspect ratio`() {
        val portrait = FrameGeometry.frame(0.75, Denominations.R500.aspectRatio, false).toPixels(600, 800)
        assertEquals(1.0 / Denominations.R500.aspectRatio, portrait.width.toDouble() / portrait.height, 0.02)
        assertTrue(portrait.height > portrait.width)
    }

    @Test
    fun `connected components finds eight connected blobs`() {
        val mask = PixelMask(10, 10)
        mask[1, 1] = true
        mask[2, 2] = true // diagonal neighbour, same component under 8-connectivity
        mask[8, 8] = true

        val labels = mask.connectedComponents()

        assertEquals(2, labels.components.size)
        assertEquals(2, labels.largest!!.area)
    }

    @Test
    fun `small enclosed gaps are filled but large ones are not`() {
        val mask = PixelMask(40, 40)
        for (y in 5 until 35) for (x in 5 until 35) mask[x, y] = true
        mask[28, 28] = false                                    // 1 px speckle
        for (y in 10 until 20) for (x in 10 until 20) mask[x, y] = false  // 100 px hole

        val filled = mask.fillSmallHoles(maxHolePx = 10)

        assertTrue("speckle should be filled", filled[28, 28])
        assertTrue("a real hole is missing paper and must stay excluded", !filled[12, 12])
    }
}
