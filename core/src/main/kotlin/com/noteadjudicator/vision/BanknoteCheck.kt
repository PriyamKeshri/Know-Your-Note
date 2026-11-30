package com.noteadjudicator.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Is the thing being measured shaped like the banknote it is claimed to be?
 *
 * ## What went wrong
 *
 * A capture of a plain sheet was measured as 84.5% of a ₹500 and paid ₹500. The segmenter has no
 * concept of a banknote: it finds the largest region inside the frame that differs from the
 * margin, divides its area by the denomination's area, and reports a percentage. Any object large
 * enough produces a number, and the number looks exactly like a real one.
 *
 * Every existing guard misses this. [Quality.NO_NOTE_DETECTED] only fires when almost nothing is
 * in frame — a sheet filling it is the opposite case. Contrast reads healthy, because a sheet on a
 * mat contrasts beautifully. The uncertainty band is tight, because a clean-edged rectangle
 * thresholds identically at every cut.
 *
 * ## The signal that was sitting unused
 *
 * The frame on screen is drawn at the note's real published dimensions — that is what makes it a
 * scale. So an object that fills most of the frame has to be *shaped like the frame*, and the
 * connected component already carries the bounding box needed to check it. Nothing looked.
 *
 * Two questions, both cheap:
 *
 * - **Aspect.** Is the object's bounding box the shape of this denomination?
 * - **Fill.** Does the object actually occupy its own bounding box, or is it a sprawling thing
 *   whose extremes merely happen to span one?
 *
 * ## Why only at high coverage
 *
 * A mutilated note is not a rectangle. A note with 45% surviving can be any shape at all, and
 * demanding a rectangle of it would refuse exactly the claims this app exists to process.
 *
 * But a note claiming to be *most* of a note must be shaped like most of a note. That is the
 * asymmetry this check rests on, and it is also where the money is: the top of the ladder is where
 * a false positive costs the full face value. Below [SHAPE_CHECKED_ABOVE] this says nothing and
 * lets the other gates work.
 */
object BanknoteCheck {

    /**
     * Coverage above which the object's shape must match the denomination's.
     *
     * This began at 0.55, on the argument that an object wrongly measured at 60% still costs half
     * the face value. The corpus refused it: `100_new_ragged_tear_35.png` is a real note with a
     * third torn out of one side, and the piece that survives has a bounding box of 1.56 against
     * the denomination's 2.27. It is not note-shaped, and it is not supposed to be.
     *
     * That is the whole constraint. Shape can only be demanded where the note must be nearly
     * whole, and 0.80 is exactly where the rules say that: above it the note is paid in full, so
     * it has to be almost all there, so its outline has to be almost the rectangle. Below it a
     * surviving piece may be any shape at all and this says nothing.
     *
     * It still catches what it was built for. The capture that paid ₹500 on a plain sheet measured
     * 84.5%.
     */
    const val SHAPE_CHECKED_ABOVE = 0.80

    /** Relative tolerance on the aspect ratio. Covers alignment error and a ragged edge or two. */
    const val ASPECT_TOLERANCE = 0.22

    /** Share of its own bounding box the object must occupy. */
    const val MIN_FILL = 0.62

    data class Finding(
        /** False when coverage was too low for shape to mean anything. */
        val shapeWasChecked: Boolean,
        val coverage: Double,
        val observedAspect: Double,
        val expectedAspect: Double,
        val fill: Double,
        val reason: String?,
    ) {
        /** True only when the shape was checked and failed. */
        val notShapedLikeANote: Boolean get() = shapeWasChecked && reason != null

        companion object {
            val notChecked = Finding(false, 0.0, 0.0, 0.0, 0.0, null)
        }
    }

    /**
     * @param mask the segmenter's mask for the frame.
     * @param expectedAspect the denomination's own width-to-height ratio.
     * @param coverage the measured share of the whole note, i.e. `largestPieceFraction`.
     */
    fun assess(mask: PixelMask?, expectedAspect: Double, coverage: Double): Finding {
        if (mask == null || coverage < SHAPE_CHECKED_ABOVE) return Finding.notChecked

        val largest = mask.connectedComponents().components.maxByOrNull { it.area }
            ?: return Finding.notChecked

        val w = (largest.maxX - largest.minX + 1).toDouble()
        val h = (largest.maxY - largest.minY + 1).toDouble()
        if (w < 8 || h < 8) return Finding.notChecked

        val observed = w / h
        val fill = largest.area / (w * h)

        // The frame fixes the note's orientation, but comparing both ways costs nothing and stops
        // a rotated capture being called a forgery of a shape.
        val aspectError = min(
            abs(observed - expectedAspect) / expectedAspect,
            abs(observed - 1.0 / expectedAspect) / (1.0 / expectedAspect),
        )

        val reason = when {
            aspectError > ASPECT_TOLERANCE ->
                "covers %.0f%% of the note but its shape is %.2f against the denomination's %.2f"
                    .format(coverage * 100, observed, expectedAspect)
            fill < MIN_FILL ->
                "covers %.0f%% of the note but fills only %.0f%% of its own outline"
                    .format(coverage * 100, fill * 100)
            else -> null
        }
        return Finding(true, coverage, observed, expectedAspect, fill, reason)
    }

    /** The largest component's bounding box, for callers that want to draw it. */
    fun boundsOf(mask: PixelMask?): IntArray? {
        val largest = mask?.connectedComponents()?.components?.maxByOrNull { it.area } ?: return null
        return intArrayOf(largest.minX, largest.minY, largest.maxX, largest.maxY)
    }

    private fun min(a: Double, b: Double) = if (a < b) a else b
}
