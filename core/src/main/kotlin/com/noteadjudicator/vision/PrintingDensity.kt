package com.noteadjudicator.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Is the measured object covered in printing, or is it a blank sheet?
 *
 * ## What this replaces
 *
 * A capture of a plain sheet was measured as 84.5% of a ₹500 and paid the full face value. The
 * segmenter has no concept of a banknote: it finds the largest region that differs from the
 * margin, and a sheet of paper filling the frame is exactly that.
 *
 * The first guard for this counted text elements from the on-device recogniser and refused a
 * capture that returned none. It worked, but it answered "is there printing here" by running a
 * general-purpose OCR engine — an 11 MB native library per architecture — and it answered it
 * badly at the edges. OCR returns zero tokens on a real note that is merely blurred, out of
 * focus, or photographed at an angle, and a false refusal at a counter costs a claimant their
 * money until someone re-shoots it.
 *
 * Printing is not text. It is *ink at high spatial frequency across the whole face* — the
 * guilloche lattice, the microtext, the intaglio hatching, the portrait's engraving. That survives
 * blur, angle and soiling far better than any glyph does, and measuring it needs no model, no
 * native library and no dictionary.
 *
 * ## What it measures
 *
 * Mean absolute Laplacian over the pixels the mask calls note, normalised by the local mean
 * brightness so a dark mat and a bright desk are comparable. Blank paper has almost no energy at
 * this scale; a banknote is dense with it.
 *
 * It deliberately does **not** attempt to say the note is genuine. High-frequency ink is exactly
 * what a colour photocopy of a banknote also has. This separates *printed* from *blank*, which is
 * the failure that was actually observed, and nothing more.
 */
object PrintingDensity {

    /**
     * Below this a capture is treated as carrying no printing.
     *
     * Set from the fixtures: see `PrintingDensityTest`, which prints the score for every note in
     * the corpus and for blank sheets at several brightnesses. It sits an order of magnitude below
     * the weakest real note and well above any blank surface, which is as much margin as this
     * corpus can justify. Like every threshold here it is written into the record it decides.
     */
    const val BLANK_BELOW = 1.2

    // NOT CALIBRATED, AND NOT WIRED INTO THE VERDICT PATH.
    //
    // On the 24 fixtures most notes score 2.4 to 6.6 and a synthetic blank sheet scores 1.8,
    // which is the separation this was reaching for. Two fixtures then score 1.10 and 1.89, at or
    // below the blank, and no threshold divides them. Moving the number until the tests pass
    // would be fitting 24 images and guessing on the 25th, which here is somebody's money.
    //
    // What it needs is real captures of blank sheets, and of poor-quality real notes, to set a
    // threshold from. Until then the OCR element count keeps that job.

    /** Ignore pixels this close to the mask's edge; the note's own outline is a huge gradient. */
    private const val EDGE_INSET = 3

    /**
     * Box-blur radius applied before the Laplacian.
     *
     * Sensor noise is independent from pixel to pixel; printing is not. A 3x3 mean annihilates the
     * first and barely touches the second, which is the whole basis of the separation. Without it
     * a blank sheet photographed dimly scored 13.2 — above several real notes — because random
     * per-pixel noise is, at one-pixel scale, indistinguishable from fine engraving.
     */
    private const val BLUR = 1

    /** Working resolution. Makes the metric independent of what the camera produced. */
    private const val WORK_SIZE = 600

    /** Sampling stride. Printing is dense, so every third pixel measures it as well as every one. */
    private const val STRIDE = 3

    data class Reading(
        /** Mean Laplacian energy over the note's interior, normalised by its own brightness. */
        val density: Double,
        /** How many pixels contributed. Zero means nothing could be measured. */
        val samples: Int,
        val threshold: Double = BLANK_BELOW,
    ) {
        val looksBlank: Boolean get() = samples > 0 && density < threshold

        companion object {
            /** Nothing measurable - never treated as blank: absence of evidence is not evidence. */
            val notMeasured = Reading(0.0, 0)
        }
    }

    /**
     * @param argb the frame's pixels, row-major.
     * @param mask which of them are note. Without it the surface would be measured too, and a
     *   busy desk would hide a blank note.
     */
    fun measure(argb: IntArray, width: Int, height: Int, mask: PixelMask?): Reading {
        if (width < 16 || height < 16) return Reading.notMeasured

        // Every capture is measured at the same working resolution, so that "one pixel" means the
        // same distance across the note whatever the camera produced. Without this the metric is
        // resolution-dependent and useless: the same blur that leaves engraving intact on a
        // 900x1200 capture erases it on an 842x370 one, and the smaller fixture scored below a
        // blank sheet.
        val scale = max(1, max(width, height) / WORK_SIZE)
        val w = width / scale
        val h = height / scale
        if (w < 16 || h < 16) return Reading.notMeasured

        val small = DoubleArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var acc = 0.0
                var k = 0
                for (dy in 0 until scale) {
                    val sy = y * scale + dy
                    if (sy >= height) continue
                    for (dx in 0 until scale) {
                        val sx = x * scale + dx
                        if (sx >= width) continue
                        acc += lum(argb[sy * width + sx]); k++
                    }
                }
                small[y * w + x] = if (k > 0) acc / k else 0.0
            }
        }

        val inside = interior(mask, w, h)
        val blurred = DoubleArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var acc = 0.0
                var k = 0
                for (dy in -BLUR..BLUR) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    for (dx in -BLUR..BLUR) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w) continue
                        acc += small[yy * w + xx]; k++
                    }
                }
                blurred[y * w + x] = acc / k
            }
        }

        // Normalised once, by the region's own mean brightness, rather than per pixel. Dividing
        // each pixel by its own neighbourhood turns faint noise in a dark area into a large
        // number, which is exactly how a dim blank sheet came to outscore a real banknote.
        var bright = 0.0
        var brightN = 0
        for (i in blurred.indices) {
            if (inside != null && !inside[i]) continue
            bright += blurred[i]; brightN++
        }
        if (brightN == 0) return Reading.notMeasured
        val meanBrightness = max(16.0, bright / brightN)

        var sum = 0.0
        var n = 0
        for (y in EDGE_INSET until h - EDGE_INSET step STRIDE) {
            val row = y * w
            for (x in EDGE_INSET until w - EDGE_INSET step STRIDE) {
                if (inside != null && !inside[row + x]) continue
                val c = blurred[row + x]
                sum += abs(4 * c - blurred[row + x - 1] - blurred[row + x + 1] -
                    blurred[row - w + x] - blurred[row + w + x])
                n++
            }
        }
        if (n == 0) return Reading.notMeasured
        return Reading(sum / n / meanBrightness * 100.0, n)
    }

    private fun lum(c: Int): Double =
        0.299 * ((c shr 16) and 255) + 0.587 * ((c shr 8) and 255) + 0.114 * (c and 255)

    /** The mask resampled to the frame's grid, or null when there is no mask to honour. */
    private fun interior(mask: PixelMask?, width: Int, height: Int): BooleanArray? {
        if (mask == null || mask.width <= 0 || mask.height <= 0) return null
        val out = BooleanArray(width * height)
        for (y in 0 until height) {
            val my = min(mask.height - 1, y * mask.height / height)
            for (x in 0 until width) {
                val mx = min(mask.width - 1, x * mask.width / width)
                out[y * width + x] = mask.data[my * mask.width + mx]
            }
        }
        return out
    }
}
