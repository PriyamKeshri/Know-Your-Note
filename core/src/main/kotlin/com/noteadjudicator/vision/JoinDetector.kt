package com.noteadjudicator.vision

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Finds a join in the pixels that the mask never separated.
 *
 * ## The problem this solves
 *
 * A note in two or three pieces, taped back together with a hairline gap still visible along each
 * join, is measured by the segmenter as one undivided piece. A person looking at the note sees the
 * gap immediately.
 *
 * The morphological close was the obvious suspect and was cleared: re-run at radius 2, at radius 1
 * and removed altogether, both real fixtures still came back as one piece. Nothing is welding the
 * pieces — they were never separated. The gap shows one to three pixels of mat differing from the
 * paper by less than the hysteresis low threshold, and any threshold low enough to carve it also
 * carves the note's own dark printing, which is the failure the reclaim path exists to undo.
 *
 * The mistake was looking in the mask. By the time the mask exists the evidence has been
 * thresholded away. The join is still plainly there in the luminance, as a narrow line a little
 * darker than the paper on either side of it, and that is where this looks.
 *
 * ## Why a line and not a dark pixel
 *
 * Dark pixels are everywhere on a banknote — that is what printing is. What distinguishes a join
 * is not its darkness but its *shape*: a join that separates two pieces has to cross the whole
 * note, or the pieces would still be attached. So every candidate line is scored by how
 * consistently pixels along it sit darker than their own flanks, and rejected outright unless it
 * runs most of the way across the note's interior. Printed detail and the portrait score in
 * patches and average out over that length; the seam scores along its entire run.
 *
 * The note's own outline against the mat is the strongest ridge in any of these photographs by a
 * wide margin, and it is the one line that is never a join — hence the erosion in [interiorOf].
 *
 * ## What it measures, on the four notes there are
 *
 * ```
 * taped ₹500            51.0
 * ₹500 in three pieces  29.6
 * intact soiled ₹500     7.3
 * intact ₹500, dark mat  3.9
 * ```
 *
 * Four notes is not a calibration and [JOIN_SCORE] is not a calibrated threshold. It sits at 15,
 * which is a factor of two below the weaker of the two joins and a factor of two above the
 * stronger of the two intact notes, and it should be re-derived the moment there are enough real
 * captures to derive it from. The figure in force is written into every record that depends on it.
 */
object JoinDetector {

    /**
     * Score above which a line is taken to be a join.
     *
     * See the class documentation: provisional, from four notes, with a factor of two of margin
     * either side. Raising it misses joins and overpays; lowering it invents joins, which — on a
     * note declared to be in more than two pieces — releases a payout the app is currently
     * withholding. Neither direction is safe to guess at, which is why nothing acts on this
     * without an operator confirming the line it drew.
     */
    const val JOIN_SCORE = 15.0

    /** Longest side the scan runs at. The cost is O(angles x rho x length); full resolution is not affordable. */
    private const val WORK_SIZE = 480

    /** How far either side of a candidate pixel the paper is sampled. */
    private const val FLANK = 4

    /** A join must run at least this share of the note's shorter side. */
    private const val MIN_LENGTH_FRACTION = 0.55

    /** Erosion of the note's own outline, as a share of the shorter side. */
    private const val INTERIOR_ERODE_FRACTION = 0.035

    private const val ANGLE_STEP_DEG = 3

    /**
     * Per-pixel darkness a point must reach to count towards [Join.continuity].
     *
     * Deliberately much lower than [JOIN_SCORE]. The question here is not "is this point strongly
     * a join" but "is the gap present at all at this point", and a hairline gap one pixel wide,
     * downscaled, is faint everywhere along its run.
     */
    private const val PRESENT_AT = 3.0

    /**
     * Share of a line's length that must be individually dark before it is believed.
     *
     * Was 0.80, raised after a sweep over 36 combinations of this, the erosion and the length
     * floor, measured against MobileSAM masks on six fixtures. 0.90 scored the joint best at
     * *every* erosion and every length floor — flat across the neighbourhood rather than a single
     * lucky cell, which is the only kind of optimum worth taking from six images.
     *
     * MobileSAM has since been removed (see [com.noteadjudicator.ml.NoteLocator]), and the value
     * stands on its own on the classical masks the app now runs: the taped ₹500's two real joins
     * measure 0.99 and 0.93 and the strongest false line 0.77, so 0.90 sits in the gap with margin
     * on both sides rather than clipping a real join.
     */
    private const val MIN_CONTINUITY = 0.90

    /**
     * Smallest share of the mask a cut may leave on either side.
     *
     * A real join separates two *pieces*. A line that shaves a sliver off an edge is the note's
     * own printed border, whatever it scored.
     *
     * This constant was written with the rest of the design and then never applied, and the gap
     * refused a claim. An intact ₹100 — one piece, no damage, quality OK, contrast 146, threshold
     * sensitivity 0.000 — was withheld because the scan returned two lines at rho 373 and -362,
     * scoring 21.9 and 15.5. Those are the note's top and bottom borders. Continuity could not
     * reject them: a printed border is perfectly continuous, which is exactly what continuity
     * rewards. Only geometry separates a border from a join, and this is the geometry.
     */
    private const val MIN_SIDE_FRACTION = 0.05

    /**
     * A line the detector believes is a join.
     *
     * Carried in the record and drawn on screen. The operator confirms a line they can see rather
     * than a number they cannot check, exactly as they already do for a mismatched note's seam.
     */
    data class Join(
        /** Orientation in degrees, 0 until 180. */
        val angleDeg: Int,
        /** Signed distance from the frame's centre, in the working resolution's pixels. */
        val rho: Int,
        /** Mean flank-minus-centre luminance along the line. Compare with [JOIN_SCORE]. */
        val score: Double,
        /** How many pixels of the line fell inside the note. */
        val length: Int,
        /**
         * Share of the line's length that is *individually* darker than its flanks.
         *
         * This is the discriminator [score] is not. A score is a mean, and a mean cannot tell a
         * line that is faintly dark everywhere from one that is strongly dark over a third of its
         * run and neutral elsewhere. A join that separates two pieces is dark along its *entire*
         * length, because the gap exists along its entire length. Printed detail — a border, the
         * portrait's edge, a security thread — is dark in patches and averages up to the same
         * figure.
         */
        val continuity: Double = 0.0,
    ) {
        /** Two points spanning the frame, as fractions of width and height, for drawing. */
        fun endpoints(): Pair<Pair<Float, Float>, Pair<Float, Float>> {
            val th = Math.toRadians(angleDeg.toDouble())
            val nx = cos(th); val ny = sin(th)
            val dx = -sin(th); val dy = cos(th)
            val t = 2.0
            val cx = 0.5 + nx * rho / WORK_SIZE
            val cy = 0.5 + ny * rho / WORK_SIZE
            return Pair(
                Pair((cx - dx * t).toFloat(), (cy - dy * t).toFloat()),
                Pair((cx + dx * t).toFloat(), (cy + dy * t).toFloat()),
            )
        }
    }

    data class Result(
        val joins: List<Join>,
        /** Best score found, whether or not it crossed the threshold. Always recorded. */
        val bestScore: Double,
        val threshold: Double = JOIN_SCORE,
        /** Why the scan did not run, when it did not. Null means it ran. */
        val declined: String? = null,
        /** Resolution the scan ran at. [Join.rho] is measured in these pixels, from the centre. */
        val workWidth: Int = 0,
        val workHeight: Int = 0,
    ) {
        /**
         * How many pieces the joins imply: one more than the number of believed cuts.
         *
         * This became meaningful once lines were filtered on continuity rather than ranked by
         * score. Before that the scan returned three lines on a note with two joins, and a count
         * one too high on both of the only two examples is not a count.
         *
         * It is still not something to pay on unchallenged. Two fixtures are two fixtures, and on
         * a note declared Type II a count that is one too high releases a payout the app would
         * otherwise withhold. [com.noteadjudicator.ml.PieceSeparation] still requires an operator
         * to confirm the lines before any of this may raise what is paid.
         */
        val impliedPieces: Int get() = joins.size + 1
        val foundAJoin: Boolean get() = joins.isNotEmpty()

        companion object {
            val none = Result(emptyList(), 0.0)

            fun declined(why: String) = Result(emptyList(), 0.0, declined = why)
        }
    }

    /**
     * Cuts a mask along the lines the scan found, so the pieces can be counted.
     *
     * This is the step between "there is a join here" and "this note is in three pieces". The scan
     * locates a seam the colour threshold never carved; this draws that seam back into the mask as
     * background and lets the existing connected-component labelling do the rest. No new
     * segmentation, no second threshold — the same labelling that has always counted pieces, given
     * a mask that now has the gap in it.
     *
     * **Cutting on a wrong line invents a piece.** Measured on the two real fixtures:
     *
     * ```
     * real_500_taped         mask=1  cut(1)=2  cut(2)=3  cut(3)=3   <- recovers the right answer
     * real_500_three_pieces  mask=3  cut(1)=4  cut(2)=5  cut(3)=7   <- shatters a correct mask
     * ```
     *
     * The first is the case this was built for and it works: a mask the segmenter called one
     * undivided piece falls into the three pieces that are really there. The second was already
     * counted correctly, and every cut makes it worse.
     *
     * So cutting helps only where the mask under-counts, and how many lines to cut is not
     * something the scan can decide — on a note declared Type II, cutting one line too many turns
     * a withheld verdict into a payout. Nothing consumes this automatically. It exists to be put
     * in front of an operator with the lines drawn on the photograph, which is what
     * [com.noteadjudicator.ml.PieceSeparation] requires before any of it may raise what is paid.
     *
     * @param widthPx how wide a cut to draw. A join is one to three pixels at capture resolution
     *   and the scan runs downscaled, so the cut has to be at least a pixel either side of the
     *   line to sever a mask that is fully connected across it.
     */
    fun cutAlong(
        mask: PixelMask,
        result: Result,
        joins: List<Join> = result.joins,
        widthPx: Int = 2,
    ): PixelMask {
        val out = PixelMask(mask.width, mask.height)
        System.arraycopy(mask.data, 0, out.data, 0, mask.data.size)
        if (joins.isEmpty() || result.workWidth <= 0 || result.workHeight <= 0) return out

        val ww = result.workWidth
        val wh = result.workHeight
        val span = hypot(ww.toDouble(), wh.toDouble()).toInt()
        for (join in joins) {
            val th = Math.toRadians(join.angleDeg.toDouble())
            val nx = cos(th); val ny = sin(th)
            val dx = -sin(th); val dy = cos(th)
            val ox = ww / 2.0 + nx * join.rho
            val oy = wh / 2.0 + ny * join.rho
            var t = -span
            while (t <= span) {
                val wx = ox + dx * t
                val wy = oy + dy * t
                t++
                // Work space maps onto the mask by ratio; the scan and the mask both cover the
                // frame, only at different resolutions.
                val mx = (wx * mask.width / ww).roundToInt()
                val my = (wy * mask.height / wh).roundToInt()
                for (ey in -widthPx..widthPx) {
                    val yy = my + ey
                    if (yy < 0 || yy >= mask.height) continue
                    for (ex in -widthPx..widthPx) {
                        val xx = mx + ex
                        if (xx < 0 || xx >= mask.width) continue
                        out.data[yy * mask.width + xx] = false
                    }
                }
            }
        }
        return out
    }

    /**
     * How many pieces the mask falls into once the given joins are cut, ignoring specks.
     *
     * @param minFraction pieces below this share of the frame are debris from the cut itself, not
     *   pieces of a banknote. It matches `NoteSegmenter.MIN_PIECE_FRACTION` on purpose: at 0.02,
     *   four times stricter, this discarded a genuine third piece and reported a three-piece note
     *   as two. Two counts of the same note that disagree because they used different floors is a
     *   defect, not a tuning choice.
     */
    fun piecesAfterCut(
        mask: PixelMask,
        result: Result,
        joins: List<Join> = result.joins,
        minFraction: Double = 0.005,
    ): Int {
        val cut = cutAlong(mask, result, joins)
        val floor = minFraction * mask.width * mask.height
        return cut.connectedComponents().components.count { it.area >= floor }
    }

    /** Builds the interior mask from a [Measurement]'s own mask bitmap. Null when it has none. */
    fun maskFrom(maskArgb: IntArray?, maskWidth: Int, maskHeight: Int): PixelMask? {
        if (maskArgb == null || maskWidth <= 0 || maskHeight <= 0) return null
        return PixelMask(maskWidth, maskHeight).also {
            for (i in it.data.indices) it.data[i] = (maskArgb[i] ushr 24) != 0
        }
    }

    /**
     * @param argb the capture, row-major.
     * @param mask the segmenter's mask for the same frame, used only to stay inside the note. When
     *   null the whole frame is scanned, which finds the note's outline and is nearly useless —
     *   pass the mask.
     */
    /**
     * @param frameOverfilled whether the object ran past the scale rectangle. When it did, this
     *   declines rather than scanning.
     *
     *   The interior in [interiorOf] is produced by eroding inward from the mask's boundary, on
     *   the assumption that the boundary is the note's own outline against the mat. An object
     *   larger than the frame breaks that assumption: the mask is clipped by the frame, so eroding
     *   from a clipped edge leaves the object's *real* edges sitting inside the region the scan
     *   treats as interior, and an edge is the strongest ridge in any photograph.
     *
     *   Found on a photograph of a laptop trackpad. It overflowed the frame at 0.139 and returned
     *   three joins scoring 55.8, 54.3 and 30.1 — all above the taped ₹500's 51.0. They were the
     *   trackpad's own edges and the seams in the aluminium around it.
     */
    fun detect(
        argb: IntArray,
        width: Int,
        height: Int,
        mask: PixelMask?,
        keep: Int = 3,
        frameOverfilled: Boolean = false,
        /**
         * The scale rectangle the mask belongs to, or null for the whole image.
         *
         * The mask the segmenter produces is frame-sized, not image-sized. Without this the mask
         * was resampled across the entire capture, so the region the scan treated as the note's
         * interior was stretched over the whole photograph — including the mat around it. The
         * tests never saw it because they pass the whole image as the frame.
         */
        frame: RectI? = null,
        /**
         * Tuning, overridable so a sweep can vary it without editing the shipping defaults.
         *
         * These were set against masks the colour threshold produced. A learned mask is a tighter
         * outline, so the erosion that kept the note's own edge out of the scan now eats further
         * into the note and can hide a seam that runs near one.
         */
        erodeFraction: Double = INTERIOR_ERODE_FRACTION,
        minLengthFraction: Double = MIN_LENGTH_FRACTION,
        minContinuity: Double = MIN_CONTINUITY,
        joinScore: Double = JOIN_SCORE,
    ): Result {
        if (frameOverfilled) {
            return Result.declined(
                "the object was not bounded by the frame, so its own edges would be scanned as joins"
            )
        }
        if (width < 32 || height < 32) return Result.none

        val f = frame?.clampTo(width, height) ?: RectI(0, 0, width, height)
        if (f.width < 32 || f.height < 32) return Result.none

        val scale = max(1, max(f.width, f.height) / WORK_SIZE)
        val w = f.width / scale
        val h = f.height / scale
        if (w < 32 || h < 32) return Result.none

        val lum = FloatArray(w * h)
        for (y in 0 until h) {
            val srcRow = (f.top + y * scale) * width + f.left
            for (x in 0 until w) {
                val c = argb[srcRow + x * scale]
                lum[y * w + x] = 0.299f * ((c shr 16) and 255) +
                    0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
            }
        }

        val inside = interiorOf(mask, w, h, erodeFraction)
        val minLen = (min(w, h) * minLengthFraction).toInt()
        val all = scan(lum, w, h, inside, minLen)
        val best = all.firstOrNull()?.score ?: 0.0
        // Score gets a line onto the list; continuity decides whether it is believed. Measured on
        // the two joined fixtures:
        //
        //   real_500_taped         0.99, 0.93  then 0.77, 0.75, 0.72, 0.69
        //   real_500_three_pieces  0.67, 0.63, 0.56, 0.56, 0.41, 0.36
        //
        // The taped note's two real joins sit clear of everything else by a wide margin, and the
        // other note — whose mask the segmenter already separated correctly — has no line the
        // filter believes at all, so nothing cuts a correct answer into a wrong one.
        val joins = distinct(all, keep)
            .filter { it.score >= joinScore && it.continuity >= minContinuity }
            .filter { separatesTwoPieces(it, mask, w, h) }
        return Result(joins, best, threshold = joinScore, workWidth = w, workHeight = h)
    }

    /**
     * The note's interior, eroded away from its own outline and resampled to the working grid.
     *
     * Without the erosion the detector finds the note's edge against the mat every time.
     */
    private fun interiorOf(
        mask: PixelMask?,
        w: Int,
        h: Int,
        erodeFraction: Double = INTERIOR_ERODE_FRACTION,
    ): BooleanArray {
        if (mask == null) return BooleanArray(w * h) { true }
        var cur = BooleanArray(mask.width * mask.height) { mask.data[it] }
        val steps = max(1, (min(mask.width, mask.height) * erodeFraction).toInt())
        repeat(steps) {
            val next = BooleanArray(cur.size)
            for (y in 1 until mask.height - 1) {
                for (x in 1 until mask.width - 1) {
                    val i = y * mask.width + x
                    next[i] = cur[i] && cur[i - 1] && cur[i + 1] &&
                        cur[i - mask.width] && cur[i + mask.width]
                }
            }
            cur = next
        }
        val out = BooleanArray(w * h)
        for (y in 0 until h) {
            val my = y * mask.height / h
            for (x in 0 until w) {
                val mx = x * mask.width / w
                out[y * w + x] = cur[my * mask.width + mx]
            }
        }
        return out
    }

    /** How much darker the centre is than the paper a short way either side, across the line. */
    private fun ridgeAt(lum: FloatArray, w: Int, h: Int, x: Int, y: Int, nx: Double, ny: Double): Float {
        val ax = (x + nx * FLANK).roundToInt(); val ay = (y + ny * FLANK).roundToInt()
        val bx = (x - nx * FLANK).roundToInt(); val by = (y - ny * FLANK).roundToInt()
        if (ax < 0 || ay < 0 || ax >= w || ay >= h) return Float.NaN
        if (bx < 0 || by < 0 || bx >= w || by >= h) return Float.NaN
        return (lum[ay * w + ax] + lum[by * w + bx]) / 2f - lum[y * w + x]
    }

    private fun scan(lum: FloatArray, w: Int, h: Int, inside: BooleanArray, minLen: Int): List<Join> {
        val cx = w / 2.0
        val cy = h / 2.0
        val span = hypot(w.toDouble(), h.toDouble()).toInt() / 2
        val out = ArrayList<Join>()
        var deg = 0
        while (deg < 180) {
            val th = Math.toRadians(deg.toDouble())
            val nx = cos(th); val ny = sin(th)
            val dx = -sin(th); val dy = cos(th)
            for (rho in -span..span) {
                val ox = cx + nx * rho
                val oy = cy + ny * rho
                var sum = 0.0
                var n = 0
                var present = 0
                var t = -span
                while (t <= span) {
                    val x = (ox + dx * t).roundToInt()
                    val y = (oy + dy * t).roundToInt()
                    t++
                    if (x < 0 || y < 0 || x >= w || y >= h) continue
                    if (!inside[y * w + x]) continue
                    val r = ridgeAt(lum, w, h, x, y, nx, ny)
                    if (r.isNaN()) continue
                    sum += r
                    n++
                    if (r >= PRESENT_AT) present++
                }
                // A join crosses the note. Length inside it is the discriminator: without this a
                // line clipping a corner scores perfectly on twenty pixels, which is what every
                // false hit in the first passes turned out to be.
                if (n < minLen) continue
                out.add(Join(deg, rho, sum / n, n, present.toDouble() / n))
            }
            deg += ANGLE_STEP_DEG
        }
        return out.sortedByDescending { it.score }
    }

    /**
     * Does cutting on this line leave a piece of banknote on both sides?
     *
     * The mask's pixels are split by which side of the line they fall on, and the smaller share
     * must reach [MIN_SIDE_FRACTION]. A border line hugging the note's edge leaves almost nothing
     * on one side and is rejected however strongly it scored.
     *
     * The erosion in [interiorOf] keeps the note's *outline against the mat* out of the scan, but
     * it cannot help here: a printed border sits inside the paper, a few millimetres in, which is
     * well within any erosion that does not also swallow a genuine join near an edge.
     */
    private fun separatesTwoPieces(join: Join, mask: PixelMask?, w: Int, h: Int): Boolean {
        if (mask == null) return true
        val th = Math.toRadians(join.angleDeg.toDouble())
        val nx = cos(th)
        val ny = sin(th)
        // The line, in the working frame: every point p with (p - centre) . n == rho.
        val cx = w / 2.0
        val cy = h / 2.0
        var above = 0
        var below = 0
        for (my in 0 until mask.height) {
            val wy = my.toDouble() * h / mask.height
            for (mx in 0 until mask.width) {
                if (!mask.data[my * mask.width + mx]) continue
                val wx = mx.toDouble() * w / mask.width
                if ((wx - cx) * nx + (wy - cy) * ny >= join.rho) above++ else below++
            }
        }
        val total = above + below
        if (total == 0) return false
        return min(above, below).toDouble() / total >= MIN_SIDE_FRACTION
    }

    /** Keeps only lines that are not near-duplicates of a better one. */
    private fun distinct(all: List<Join>, keep: Int): List<Join> {
        val out = ArrayList<Join>()
        for (f in all) {
            if (out.any { abs(it.angleDeg - f.angleDeg) < 12 && abs(it.rho - f.rho) < 40 }) continue
            out.add(f)
            if (out.size == keep) break
        }
        return out
    }
}
