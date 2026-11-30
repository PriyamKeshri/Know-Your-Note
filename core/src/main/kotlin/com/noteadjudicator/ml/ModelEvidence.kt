package com.noteadjudicator.ml

/**
 * What a model asserted about one capture, in a form that can be written into the audit record.
 *
 * The governing rule of this app, and the reason this type exists rather than a bare `Float`:
 *
 * > A model may say **where** the note is, or that **something is wrong**. It must never produce
 * > the number or the verdict.
 *
 * The area in square centimetres and the outcome that follows from it are produced by the same
 * classical arithmetic as before, from a mask, against the scale rectangle. A model can change
 * *which pixels are in the mask* and it can *refuse* a capture. It cannot scale a figure, nudge a
 * percentage, or overrule a statutory threshold. If a future contributor finds themselves adding
 * a field here that is measured in rupees or square centimetres, the design has been lost.
 *
 * Every field is carried into the report because a refund the Reserve Bank has to defend cannot
 * rest on "the model said so" — it has to say which model, at what version, how confident, and
 * what the classical pipeline would have concluded on its own.
 */
data class ModelEvidence(
    /** Identifier of the model file that produced this, e.g. "segmenter-unet-v3". */
    val model: String,
    /** Content hash of the weights, so a record can be tied to exactly one artefact. */
    val weightsSha256: String,
    /** What the model was asked. */
    val question: Question,
    /** The model's answer, in [0,1]. Its meaning depends on [question]. */
    val score: Float,
    /** The threshold this build applies to [score], recorded so a later change is visible. */
    val threshold: Float,
    /** Milliseconds spent in inference, for the performance budget. */
    val elapsedMs: Long,
) {
    enum class Question {
        /** "Which pixels are banknote?" — replaces colour distance, not the arithmetic after it. */
        WHERE_IS_THE_NOTE,

        /** "Is this note lying flat?" — see [Flatness]. */
        IS_IT_FLAT,

        /** "Are these one piece or several?" — see [PieceSeparation]. */
        HOW_MANY_PIECES,

        /** "Is this a banknote at all?" — the check the classical pipeline never had. */
        IS_IT_A_BANKNOTE,
    }

    /** True when the model's answer crosses this build's threshold. */
    val fired: Boolean get() = score >= threshold

    /**
     * How near the decision boundary the answer fell.
     *
     * A model that answers 0.51 against a threshold of 0.50 has not really answered. Callers use
     * this to decide whether to ask the operator rather than act, in the same way the area
     * measurement uses its uncertainty band rather than its point estimate.
     */
    val margin: Float get() = kotlin.math.abs(score - threshold)
}

/**
 * The evidence from every model consulted on one capture.
 *
 * Empty is a legitimate and expected state: a build with no model files present must still run,
 * still measure, and still be honest that nothing was consulted. It must not silently behave as
 * though every model had answered "fine".
 */
data class ModelReport(val evidence: List<ModelEvidence> = emptyList()) {

    fun answering(question: ModelEvidence.Question): ModelEvidence? =
        evidence.firstOrNull { it.question == question }

    /** True when no model answered this question, whether absent, failed to load, or skipped. */
    fun unanswered(question: ModelEvidence.Question): Boolean = answering(question) == null

    val consulted: Boolean get() = evidence.isNotEmpty()

    companion object {
        val none = ModelReport()
    }
}
