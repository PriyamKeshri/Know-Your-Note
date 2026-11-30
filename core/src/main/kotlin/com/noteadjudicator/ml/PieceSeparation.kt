package com.noteadjudicator.ml

/**
 * How many pieces is this note in, when the gap between them is thinner than colour can resolve?
 *
 * ## The case
 *
 * A note in three pieces, taped back together, presented with a hairline gap still visible along
 * each join. A person sees three pieces. The classical pipeline sees one, measures the outline as
 * a single undivided piece, and — before the guard went in — paid the full ladder on it.
 *
 * The first suspicion was the morphological close: a dilate-then-erode welds anything separated by
 * less than the structuring element. It was not that. Re-run at radius 2, at radius 1, and with
 * the close removed altogether, both fixtures still came back as one piece. The join is not being
 * closed in post-processing; it was never opened.
 *
 * The reason is that the pieces are separated by a gap one to three pixels wide showing a mat that
 * differs from the paper by less than the hysteresis low threshold. Lowering that threshold to
 * carve the gap also carves the note's own dark printing, which is the failure the reclaim path
 * exists to undo. There is no global colour threshold that separates these pieces and keeps the
 * printing, because at this width the two are the same measurement.
 *
 * A learned boundary does separate them, because the question it answers is not "is this pixel
 * darker than its neighbours" but "does this line look like where two sheets of paper meet" — and
 * a thin dark line running the width of the note, with paper texture ending on both sides of it,
 * looks like exactly that and nothing else.
 *
 * ## Why a found piece cannot pay out on its own
 *
 * The direction of error here is the opposite of the usual one, and it is easy to get wrong.
 *
 * Finding *more* pieces normally means paying *less*: the largest undivided piece gets smaller.
 * But a note declared as Type II — more than two pieces — is currently *refused a verdict* when
 * the camera sees fewer than three, precisely because the pieces were touching. A model that
 * finds the third piece lifts that refusal. The capture goes from "cannot be valued" to a payout,
 * on the strength of a model output.
 *
 * So a model may **withhold** on its own, and it may **reduce** on its own, but it may not turn a
 * withheld capture into a paid one without the operator confirming what it found. That is the
 * same posture the app already takes towards a mismatched note's seam: the app draws where it
 * thinks the join is, and a person says yes or no before it changes what is paid.
 */
object PieceSeparation {

    const val SEAM_THRESHOLD = 0.50f

    /**
     * A join the model believes it found, as a fraction of the frame's width or height.
     *
     * Carried in the record and drawn on screen so the operator confirms a seam they can see,
     * not a number they cannot check.
     */
    data class Seam(
        val orientation: Orientation,
        /** Position across the frame, 0..1. */
        val at: Float,
        val confidence: Float,
    ) {
        enum class Orientation { VERTICAL, HORIZONTAL }
    }

    sealed interface Finding {
        /** No model, or the model agrees with the classical piece count. Nothing changes. */
        data object AgreesWithPixels : Finding

        /**
         * The model found joins the colour threshold missed.
         *
         * [needsConfirmation] is true when acting on this would *raise* what is paid — see the
         * class documentation. When it is true the caller must put [seams] to the operator and
         * must not adjust the verdict until they answer.
         */
        data class FoundMorePieces(
            val modelPieceCount: Int,
            val classicalPieceCount: Int,
            val seams: List<Seam>,
            val evidence: ModelEvidence,
            val needsConfirmation: Boolean,
        ) : Finding
    }

    /**
     * @param declaredMoreThanTwo the operator's own declaration. When true, a model that finds the
     *   missing pieces would lift a refusal and release a payout, so its finding is returned as
     *   needing confirmation rather than applied.
     */
    fun assess(
        report: ModelReport,
        classicalPieceCount: Int,
        modelPieceCount: Int,
        seams: List<Seam>,
        declaredMoreThanTwo: Boolean,
    ): Finding {
        val evidence = report.answering(ModelEvidence.Question.HOW_MANY_PIECES)
            ?: return Finding.AgreesWithPixels
        if (modelPieceCount <= classicalPieceCount) return Finding.AgreesWithPixels

        // Raising the count satisfies the Type II cross-check and releases a payout that is
        // currently withheld. Everywhere else, more pieces can only shrink the largest one.
        val releasesAPayout = declaredMoreThanTwo && modelPieceCount >= 3 && classicalPieceCount < 3
        return Finding.FoundMorePieces(
            modelPieceCount = modelPieceCount,
            classicalPieceCount = classicalPieceCount,
            seams = seams,
            evidence = evidence,
            needsConfirmation = releasesAPayout,
        )
    }
}
