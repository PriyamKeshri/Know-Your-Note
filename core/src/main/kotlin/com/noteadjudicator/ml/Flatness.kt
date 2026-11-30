package com.noteadjudicator.ml

/**
 * Is the note lying flat, or is an edge lifted off the surface?
 *
 * ## Why this is a model and not a formula
 *
 * Two hand-written detectors were built for this and both failed. The numbers are kept here
 * because they are the argument for the approach, and because someone will otherwise try the
 * cheap version again:
 *
 * | detector | curled note | intact note | verdict |
 * |---|---|---|---|
 * | boundary roughness | 13.9% | 0.0% on synthetic | signal swamped by imaging noise |
 * | edge luminance ramp | 49.5% | 49.3% | signal swamped by the note's printed border |
 *
 * The roughness figure looks promising until you notice the intact comparison was synthetic. On
 * real photographs both classes sit in the same range, because a real note's torn boundary is
 * rough whether or not the note is flat. The luminance ramp is worse: a curled edge does darken
 * towards the fold, but every Indian banknote is printed with a dark border, and the border's
 * ramp is larger than the fold's.
 *
 * Neither failure is a bug to fix. Both are single statistics trying to separate classes that a
 * single statistic does not separate. What does separate them is the *appearance* of a lifted
 * edge — the shadow cast onto the surface beside it, the foreshortening of the printing, the way
 * the edge's blur differs from the focal plane — and that is a learned function of a whole
 * neighbourhood, not a number computed from a boundary.
 *
 * ## Why it refuses rather than corrects
 *
 * A bent note is under-measured: the part of the paper turned away from the camera is real paper
 * that the app does not see. The tempting fix is to estimate the hidden area and add it back.
 *
 * That is forbidden here. Estimated area is invented area, and it lands directly in a payout. The
 * only safe response to a note that is not flat is to say so and ask for it to be photographed
 * flat — the same posture the app already takes towards a pale surface and an overfilled frame.
 * The operator can always flatten the note; the app can never know what it did not see.
 *
 * @see PieceSeparation for the other detection this app exists to add.
 */
object Flatness {

    /**
     * Above this the capture is refused.
     *
     * Deliberately low. The cost of a false alarm is one more photograph; the cost of a miss is a
     * short measurement presented with full confidence, which is the failure this whole project
     * is about. Calibrate it on the validation set, and record the value that was in force with
     * every decision — [ModelEvidence.threshold] exists for that.
     */
    const val NOT_FLAT_THRESHOLD = 0.35f

    /**
     * Below this margin the model is too close to its own boundary to be acted on alone.
     *
     * The app asks the operator instead of deciding. This mirrors what the measurement already
     * does with its uncertainty band: a point estimate near a threshold is not an answer.
     */
    const val ASK_THE_OPERATOR_BELOW = 0.10f

    sealed interface Assessment {
        /** The model saw no lifted edge, or there is no model and the question went unasked. */
        data object Flat : Assessment

        /** An edge is lifted. The capture cannot be measured; it can only be re-taken. */
        data class NotFlat(val evidence: ModelEvidence) : Assessment

        /** The model answered too near its threshold to act on. Put it to the operator. */
        data class AskTheOperator(val evidence: ModelEvidence) : Assessment
    }

    /**
     * Reads a model's answer into one of three postures.
     *
     * A missing answer is [Assessment.Flat] rather than an error: a build with no flatness model
     * behaves exactly as the app did before this existed. What it must never do is report that
     * the note *was checked and found flat* — that is why the caller receives [ModelReport] and
     * can ask [ModelReport.unanswered], and why the report writer distinguishes "flat" from "not
     * assessed".
     */
    fun assess(report: ModelReport): Assessment {
        val evidence = report.answering(ModelEvidence.Question.IS_IT_FLAT) ?: return Assessment.Flat
        return when {
            evidence.margin < ASK_THE_OPERATOR_BELOW -> Assessment.AskTheOperator(evidence)
            evidence.fired -> Assessment.NotFlat(evidence)
            else -> Assessment.Flat
        }
    }
}
