package com.noteadjudicator.ml

import com.noteadjudicator.vision.PixelMask
import com.noteadjudicator.vision.RectI

/**
 * Decides which pixels inside the frame are banknote.
 *
 * This is the seam the whole design turns on. Everything downstream of a mask — piece labelling,
 * the largest undivided piece, area in square centimetres against the scale rectangle, the
 * uncertainty band, the ladder, the payout — is unchanged classical arithmetic that has tests
 * over it and fixtures behind it. Swapping how the mask is produced does not touch any of it.
 *
 * That is what makes a model safe to introduce here. It is not asked for an area, a percentage or
 * an outcome. It is asked which pixels are paper, and the same arithmetic as before turns its
 * answer into a figure. If the model is absent, wrong, or refuses, the classical implementation
 * answers the identical question and the arithmetic does not know the difference.
 *
 * ## What the learned implementation is for
 *
 * Colour distance from a fitted background fails in three recorded ways, and all three are
 * failures of *thresholding a colour*, not of the arithmetic:
 *
 * - **Pale surface.** The note's unprinted paper matches the desk and is dropped with it. A real
 *   capture measured 65.4 cm² against 71.72, and the mask lost the note's whole right third,
 *   while contrast read 76.8 against a threshold of 30 and the reading looked healthy.
 * - **Hairline joins.** Pieces separated by one to three pixels of visible mat are merged. No
 *   global threshold separates them and keeps the note's dark printing. See [PieceSeparation].
 * - **Dark printing.** Near-black ink on a dark surface is reclaimed by a shape heuristic that
 *   rescues strokes and cannot rescue solid blocks.
 *
 * A segmentation model trained on labelled captures answers all three from the same weights,
 * because paper-versus-not is a texture question and it has only ever been asked as a colour one.
 */
/*
 * MOBILESAM WAS WIRED IN HERE AND REMOVED. 24-29 September 2026.
 *
 * What it did well, measured in Python on six fixtures at the app's framing, prompted with the
 * scale rectangle as a box: 4 of 4 intact notes right where the colour mask got 2 of 4, one clean
 * outline where the colour mask fragmented a three-piece note into five, IoU 0.88 to 0.97. The
 * decoder quantised to INT8 losslessly (mean IoU 0.992); the encoder did not — at INT8 it moved one
 * fixture from 21.7% of the note to 78.1%, so only the decoder was ever quantised.
 *
 * What it could not do: count pieces. A box prompt returns one object by construction, and
 * everything-mode scored 0 of 6, segmenting the portrait and the thread rather than the pieces.
 *
 * Why it was removed: on a real capture of an intact ₹100 on dark cloth, the on-device path
 * returned a horizontal band covering 28.2% of the note, with an uncertainty band of 13.22 to
 * 31.94 cm2, and the app paid nothing on a whole note. The same weights on the laptop had scored
 * IoU 0.88 or better on every fixture. The Kotlin path and the Python harness were never checked
 * against each other on the same image, so the divergence was never located — the suspicion is
 * the pixels reaching the encoder (decode, rotation or channel order), not the box.
 *
 * Before trying again: write the test that was missing. Same image, same box, the Android code
 * path and the reference implementation, and assert the masks agree before the model is allowed
 * anywhere near a payout.
 */
interface NoteLocator {

    /** Human-readable identity, written into the audit record. */
    val name: String

    /**
     * @param argb the whole capture, row-major.
     * @param frame the scale rectangle. The returned mask must be exactly this size, because every
     *   figure downstream is an area measured against this rectangle. It is also the prompt: a
     *   model that segments whatever object sits inside a box is handed this box.
     * @return the mask plus whatever the locator wishes to assert about it. A locator that cannot
     *   answer returns [Result.Declined]; the caller falls back and records that it did.
     */
    fun locate(argb: IntArray, width: Int, height: Int, frame: RectI): Result

    sealed interface Result {
        data class Located(
            val mask: PixelMask,
            /**
             * The same mask at a looser and a tighter decision boundary, for the uncertainty band.
             *
             * The classical band is produced by re-thresholding the colour distance at +/-25%,
             * which is meaningless for a learned mask: it does not move when a colour threshold
             * moves. A segmentation model has its own equivalent — threshold the probability map
             * either side of 0.5 — and it must supply it.
             *
             * Null means no band could be formed. That is not a small omission: the band is what
             * [com.noteadjudicator.rules.Adjudication.verdictCertain] is computed from, so a
             * capture without one cannot be shown to sit clear of a statutory threshold, and the
             * caller treats it as uncertain rather than treating the point estimate as exact.
             */
            val maskLoose: PixelMask? = null,
            val maskTight: PixelMask? = null,
            /** Per-question evidence, empty for the classical locator. */
            val evidence: List<ModelEvidence> = emptyList(),
        ) : Result

        /**
         * The locator will not answer: no weights present, the input is outside what it was
         * trained on, or inference failed.
         *
         * Declining is a first-class outcome, not an error. A model that has never seen a capture
         * like this one should say so rather than produce a confident mask of nothing, and the
         * caller records the decline so the report shows the classical path was used.
         */
        data class Declined(val why: String) : Result
    }
}

/**
 * Chooses between locators and records which one answered.
 *
 * The learned locator is tried first and the classical one is the floor. There is deliberately no
 * configuration to turn the classical path off: a build whose model file is missing or corrupt
 * must still measure notes, because the alternative is a counter that stops working.
 *
 * What it must never do is blend them. Averaging a learned mask with a threshold mask produces a
 * third mask that neither implementation has ever been tested against and that no fixture covers.
 * One of them answers, and the record says which.
 */
class LocatorChain(
    private val preferred: NoteLocator?,
    private val fallback: NoteLocator,
) {
    data class Outcome(
        val mask: PixelMask,
        val locatorUsed: String,
        val report: ModelReport,
        /** Set when [preferred] existed and refused, so the report can say why. */
        val declineReason: String? = null,
    )

    fun locate(argb: IntArray, width: Int, height: Int, frame: RectI): Outcome {
        val attempt = preferred?.locate(argb, width, height, frame)
        return when (attempt) {
            is NoteLocator.Result.Located -> Outcome(
                mask = attempt.mask,
                locatorUsed = preferred.name,
                report = ModelReport(attempt.evidence),
            )
            is NoteLocator.Result.Declined -> classical(argb, width, height, frame, attempt.why)
            null -> classical(argb, width, height, frame, null)
        }
    }

    private fun classical(argb: IntArray, width: Int, height: Int, frame: RectI, why: String?): Outcome {
        val result = fallback.locate(argb, width, height, frame)
        val mask = (result as? NoteLocator.Result.Located)?.mask
            ?: error("the classical locator must never decline: ${(result as NoteLocator.Result.Declined).why}")
        return Outcome(mask, fallback.name, ModelReport.none, why)
    }
}
