package com.noteadjudicator.rules

import com.noteadjudicator.ml.Flatness
import com.noteadjudicator.vision.BanknoteCheck
import com.noteadjudicator.vision.Quality

/**
 * The three outcomes the Rules provide. Which areas reach them depends on the denomination's
 * table: rule 8(2) (₹50 and above) has all three, rule 8(1) (below ₹50) has only two.
 */
enum class Verdict {
    /**
     * The single largest undivided piece is greater than 80% of the note under rule 8(2), or
     * greater than 50% of it under rule 8(1).
     */
    FULL_VALUE,

    /**
     * The single largest undivided piece is between 40% and 80% of the note. Rule 8(2) only —
     * below ₹50 the Rules provide no half value, and this verdict must never be returned.
     */
    HALF_VALUE,

    /** The single largest undivided piece falls short of the lowest band its table provides. */
    REJECTED,
}

data class Adjudication(
    val denomination: Denomination,
    val measuredAreaCm2: Double,
    val verdict: Verdict,
    val payableRupees: Int,
    /** Measured area as a percentage of the note's full area. */
    val percentOfNote: Double,
    /**
     * Percentage of the note's area that is *not* part of the largest undivided piece, which is
     * the loss the adjudication scale is actually reading. For a note in several pieces this
     * counts the other pieces too: under the rules they earn nothing on this note's valuation.
     */
    val damagePercent: Double,
    /** Extra area in cm2 that would be needed to reach the next tier up, or null if already full value. */
    val shortfallToNextTierCm2: Double?,
    /**
     * True when the measurement sits within [BORDERLINE_CM2] of a threshold, i.e. close enough that
     * ordinary alignment error could flip the verdict. Such notes should go to an officer.
     */
    val borderline: Boolean,
    /**
     * True when the measurement's own uncertainty band lands entirely inside one tier, so the
     * verdict holds even at both extremes of what was measured. False means the reading is not
     * merely fuzzy but fuzzy *across a statutory boundary*, which is the only kind of fuzziness
     * that changes what a person is paid.
     */
    val verdictCertain: Boolean,
)

object NoteRefundRules {

    /** Half of a typical alignment error; used only to flag results that need a human. */
    const val BORDERLINE_CM2 = 2.0

    /**
     * @param areaLowCm2 lower end of the measurement's uncertainty band; defaults to the measured
     *   value, i.e. treat the reading as exact.
     * @param areaHighCm2 upper end of the same band.
     */
    fun adjudicate(
        denomination: Denomination,
        measuredAreaCm2: Double,
        areaLowCm2: Double = measuredAreaCm2,
        areaHighCm2: Double = measuredAreaCm2,
        /**
         * True when part of the note lay outside the frame, so the measured area is short by an
         * amount the app cannot know. Not an error bar — an admission that the figure is a floor.
         */
        areaMayBeIncomplete: Boolean = false,
    ): Adjudication {
        val full = denomination.fullValueMinCm2.toDouble()
        // Null below fifty rupees, where rule 8(1) has no half-value band at all.
        val half = denomination.halfValueMinCm2?.toDouble()

        val verdict = when {
            measuredAreaCm2 >= full -> Verdict.FULL_VALUE
            half != null && measuredAreaCm2 >= half -> Verdict.HALF_VALUE
            else -> Verdict.REJECTED
        }

        val payable = when (verdict) {
            Verdict.FULL_VALUE -> denomination.faceValue
            Verdict.HALF_VALUE -> denomination.faceValue / 2
            Verdict.REJECTED -> 0
        }

        val shortfall = when (verdict) {
            Verdict.FULL_VALUE -> null
            Verdict.HALF_VALUE -> full - measuredAreaCm2
            // Below ₹50 the only tier above "rejected" is full value, so that is the gap to quote.
            Verdict.REJECTED -> (half ?: full) - measuredAreaCm2
        }

        // The band is produced by re-thresholding the same pixels, so it describes how much the
        // answer moves when the edge is nudged. It cannot describe area the camera never saw.
        //
        // An intact ₹100 overflowing the rectangle at 0.337 measured 56.00 cm2 of 93.72, reported
        // HALF VALUE, 50 with a band of 54.72 to 56.80 and verdictCertain true. Every one of those
        // numbers is consistent; the note was whole and worth 100. The band was tight because the
        // pixels inside the frame were crisp, and it had nothing to say about the third of the
        // note outside it.
        //
        // So an incomplete measurement is never certain, whatever the band says.
        val certain = !areaMayBeIncomplete &&
            tierOf(denomination, areaLowCm2) == verdict &&
            tierOf(denomination, areaHighCm2) == verdict

        val nearestThreshold = minOf(
            kotlin.math.abs(measuredAreaCm2 - full),
            half?.let { kotlin.math.abs(measuredAreaCm2 - it) } ?: Double.MAX_VALUE,
        )

        return Adjudication(
            denomination = denomination,
            measuredAreaCm2 = measuredAreaCm2,
            verdict = verdict,
            payableRupees = payable,
            percentOfNote = measuredAreaCm2 / denomination.areaCm2 * 100.0,
            damagePercent = (1.0 - measuredAreaCm2 / denomination.areaCm2) * 100.0,
            shortfallToNextTierCm2 = shortfall,
            borderline = nearestThreshold <= BORDERLINE_CM2,
            verdictCertain = certain,
        )
    }

    private fun tierOf(denomination: Denomination, areaCm2: Double): Verdict {
        val half = denomination.halfValueMinCm2
        return when {
            areaCm2 >= denomination.fullValueMinCm2 -> Verdict.FULL_VALUE
            half != null && areaCm2 >= half -> Verdict.HALF_VALUE
            else -> Verdict.REJECTED
        }
    }
}

/** One measured piece and the uncertainty around it, ready to be adjudicated on its own. */
data class HalfMeasurement(
    val areaCm2: Double,
    val areaLowCm2: Double = areaCm2,
    val areaHighCm2: Double = areaCm2,
)

/**
 * A mismatched note, adjudicated as what it actually is: two notes, not one.
 */
data class MismatchedAdjudication(
    val denomination: Denomination,
    /** Each surviving half as its own note, largest first. */
    val halves: List<Adjudication>,
    /** What was measured for each half, index-aligned with [halves], including its band. */
    val measurements: List<HalfMeasurement>,
    /** Sum of what each half earns in its own right. Not capped at one note's face value. */
    val payableRupees: Int,
    /** Combined surviving area of both halves, as a percentage of one whole note. */
    val combinedPercentOfNote: Double,
    val borderline: Boolean,
    val verdictCertain: Boolean,
    /**
     * True when the halves together cover appreciably more than one note's area. Two halves cannot
     * physically do that, so it means the pieces overlapped or ran outside the frame — a framing
     * fault, not a valuable note. Reported rather than silently corrected.
     */
    val exceedsOneNote: Boolean,
)

object MismatchedNoteRules {

    /** How much over one note's area the two halves may sum to before it is treated as a fault. */
    private const val AREA_TOLERANCE = 1.02

    /**
     * Adjudicates a mismatched note.
     *
     * Each half is put through the ordinary refund rules against the *full* denomination, because
     * each half is a claim against a whole note of its own. Two halves surviving at 40-80% each
     * therefore pay half value twice, coming to the note's full face value — and the two remaining
     * halves, wherever they are, can still be presented for half value each without anyone being
     * paid more than the two notes are worth.
     *
     * The total is deliberately not capped. A cap would be right if this were one note; it is not.
     * What guards against a runaway figure instead is [MismatchedAdjudication.exceedsOneNote],
     * which fires when the measured halves cannot physically have come from one note-sized object.
     */
    /**
     * Denominations at or above which the two halves are two claims.
     *
     * Rule 9 splits mismatched notes by denomination and the app applied only half of it:
     *
     *   (a) "in case of notes upto rupees twenty denomination notes, the area of the larger of the
     *       two pieces presented may be measured and adjudicated as per the provisions of sub-rule
     *       (1) of Rule 8, ignoring the smaller half."
     *   (c) "in case of rupees fifty and above denominations, the two pieces may be treated as two
     *       separate claims and dealt with accordingly."
     *
     * Only (c) was implemented, and it was applied to every denomination. A mismatched ₹10 or ₹20
     * was therefore paid on both halves where the rule pays on the larger one alone — the
     * overpaying direction, and on the table that has no half value to fall back on.
     *
     * Rule 9 names "upto rupees twenty" and "rupees fifty and above" with nothing in between,
     * which is the same boundary Table 1 and Table 2 already divide on.
     */
    private const val TWO_CLAIMS_AT_OR_ABOVE = 50

    fun adjudicate(
        denomination: Denomination,
        halves: List<HalfMeasurement>,
    ): MismatchedAdjudication {
        // Rule 9(a): below fifty rupees the smaller half is ignored, not claimed.
        val effective = if (denomination.faceValue < TWO_CLAIMS_AT_OR_ABOVE && halves.size > 1) {
            listOf(halves.maxBy { it.areaCm2 })
        } else {
            halves
        }
        val adjudicated = effective.map {
            NoteRefundRules.adjudicate(
                denomination = denomination,
                measuredAreaCm2 = it.areaCm2,
                areaLowCm2 = it.areaLowCm2,
                areaHighCm2 = it.areaHighCm2,
            )
        }
        val combinedArea = effective.sumOf { it.areaCm2 }
        return MismatchedAdjudication(
            denomination = denomination,
            halves = adjudicated,
            measurements = effective,
            payableRupees = adjudicated.sumOf { it.payableRupees },
            combinedPercentOfNote = combinedArea / denomination.areaCm2 * 100.0,
            // One shaky half is enough to make the whole figure shaky.
            borderline = adjudicated.any { it.borderline },
            verdictCertain = adjudicated.isNotEmpty() && adjudicated.all { it.verdictCertain },
            exceedsOneNote = combinedArea > denomination.areaCm2 * AREA_TOLERANCE,
        )
    }
}

/**
 * A note of ₹50 or above presented in two pieces of the *same* note, adjudicated under rule
 * 8(2)(iv) of the Reserve Bank of India (Note Refund) Rules, 2009:
 *
 * > if the claim of mutilated notes of rupees fifty and above denominations consist of a note
 * > composed of two pieces of the same note and the two pieces, individually have an area equal
 * > to or more than 40 percent of the total area of the note in that denomination, then the claim
 * > may be refunded for full value of the note
 *
 * This is a genuine exception to the largest-undivided-piece ladder, not a restatement of it. A
 * ₹500 torn cleanly in half leaves no piece anywhere near 80%, so the ordinary ladder pays half
 * value; the rule above pays the note in full. Reading only the largest piece therefore underpays
 * the commonest damage there is.
 *
 * [byLargestPiece] is kept alongside the result so the report can show what the ordinary ladder
 * would have said, and so the difference the rule makes is visible rather than implicit.
 */
data class TwoPieceAdjudication(
    val denomination: Denomination,
    /** The two pieces as measured, largest first. */
    val pieces: List<HalfMeasurement>,
    /** What the note is worth on the ordinary ladder, reading the largest piece alone. */
    val byLargestPiece: Adjudication,
    /** True when both pieces reach 40% and the rule applies. */
    val qualifies: Boolean,
    val verdict: Verdict,
    val payableRupees: Int,
    /** Area of the smaller piece as a percentage of the whole note — the figure the rule turns on. */
    val smallerPiecePercent: Double,
    val borderline: Boolean,
    val verdictCertain: Boolean,
    /**
     * True when the two pieces together cover appreciably more than one note. They cannot, so it
     * means the pieces overlapped or ran outside the frame. Reported, never silently corrected.
     */
    val exceedsOneNote: Boolean,
)

object TwoPieceNoteRules {

    /** Rule 8(2)(iv) is written for notes of fifty rupees and above; below that, rule 8(1) governs. */
    const val MIN_FACE_VALUE = 50

    private const val AREA_TOLERANCE = 1.02

    /**
     * Adjudicates a note presented as two pieces of the same note.
     *
     * The 40% test is applied against [Denomination.halfValueMinCm2], which is the published
     * threshold already rounded up to the next complete square centimetre — the rounding the rules
     * themselves prescribe. Deriving 40% afresh here would round differently and could disagree
     * with the printed tables at the boundary.
     *
     * Where the rule does not apply — a piece short of 40%, a denomination below ₹50, or anything
     * other than exactly two pieces — the ordinary largest-piece result stands unchanged. The rule
     * can only ever raise a payout, never lower one.
     */
    fun adjudicate(
        denomination: Denomination,
        pieces: List<HalfMeasurement>,
    ): TwoPieceAdjudication {
        val ordered = pieces.sortedByDescending { it.areaCm2 }
        val largest = ordered.firstOrNull()
            ?: HalfMeasurement(0.0)

        val byLargestPiece = NoteRefundRules.adjudicate(
            denomination = denomination,
            measuredAreaCm2 = largest.areaCm2,
            areaLowCm2 = largest.areaLowCm2,
            areaHighCm2 = largest.areaHighCm2,
        )

        // Rule 8(2)(iv) is a rule of Table 2, so a denomination with no half-value threshold is
        // not eligible for it — MIN_FACE_VALUE already excludes them, and this keeps the
        // arithmetic total rather than relying on that alone.
        val threshold = denomination.halfValueMinCm2?.toDouble() ?: Double.MAX_VALUE
        val eligible = ordered.size == 2 && denomination.faceValue >= MIN_FACE_VALUE &&
            denomination.halfValueMinCm2 != null
        val qualifies = eligible && ordered.all { it.areaCm2 >= threshold }

        // The rule is a threshold test on each piece, so the verdict is only as certain as the
        // shakiest piece: it holds when every piece lands the same side of 40% at both ends of
        // its band.
        val certain = if (!eligible) {
            byLargestPiece.verdictCertain
        } else {
            ordered.all { it.areaLowCm2 >= threshold } == qualifies &&
                ordered.all { it.areaHighCm2 >= threshold } == qualifies
        }

        val nearestToThreshold = ordered.minOfOrNull {
            kotlin.math.abs(it.areaCm2 - threshold)
        } ?: Double.MAX_VALUE

        val combined = ordered.sumOf { it.areaCm2 }
        val smaller = ordered.lastOrNull()?.areaCm2 ?: 0.0

        return TwoPieceAdjudication(
            denomination = denomination,
            pieces = ordered,
            byLargestPiece = byLargestPiece,
            qualifies = qualifies,
            verdict = if (qualifies) Verdict.FULL_VALUE else byLargestPiece.verdict,
            payableRupees = if (qualifies) denomination.faceValue else byLargestPiece.payableRupees,
            smallerPiecePercent = smaller / denomination.areaCm2 * 100.0,
            borderline = if (qualifies) {
                nearestToThreshold <= NoteRefundRules.BORDERLINE_CM2
            } else {
                byLargestPiece.borderline ||
                    (eligible && nearestToThreshold <= NoteRefundRules.BORDERLINE_CM2)
            },
            verdictCertain = certain,
            exceedsOneNote = combined > denomination.areaCm2 * AREA_TOLERANCE,
        )
    }
}

/**
 * Which of the two published tables governs a denomination, and therefore how many outcomes its
 * adjudication can have. Exposed so the screens can describe the right ladder rather than assuming
 * every note has three bands.
 */
enum class RefundLadder(val rule: String) {
    /** Rule 8(1), Table 1: more than half the note survives, or nothing is paid. */
    BELOW_FIFTY("rule 8(1)"),

    /** Rule 8(2), Table 2: above 80% full, 40–80% half, below 40% rejected. */
    FIFTY_AND_ABOVE("rule 8(2)"),
}

val Denomination.ladder: RefundLadder
    get() = if (paysHalfValue) RefundLadder.FIFTY_AND_ABOVE else RefundLadder.BELOW_FIFTY

/**
 * Whether a finished measurement lands on the two-piece fork — the point where the app must ask
 * the operator whether the pieces are one note or two, because rule 8(2)(iv) and the mismatched
 * rules both apply to exactly two pieces and only the serial numbers separate them.
 *
 * Kept here rather than in the screen because it decides which rule values the note, and a
 * decision that changes a payout should be testable without a camera.
 */
object TwoPieceFork {

    /**
     * @param declaredType what the operator said the note was before photographing it. A note
     *   already declared mismatched has been through its own confirmation and is not asked again.
     * @param pieceCount how many separate pieces the segmenter found.
     */
    fun applies(
        declaredType: MutilatedType?,
        pieceCount: Int,
        denomination: Denomination,
    ): Boolean =
        declaredType != MutilatedType.MISMATCHED &&
            pieceCount == 2 &&
            denomination.faceValue >= TwoPieceNoteRules.MIN_FACE_VALUE
}

/**
 * Grounds on which rule 6(3) of the Reserve Bank of India (Note Refund) Rules, 2009 requires a
 * claim to be rejected outright, whatever the note measures.
 *
 * These are the two grounds an operator can establish by looking at the note in front of them.
 * The other grounds in rule 6(3) — unlawful import, information not furnished within three
 * months, a fraudulent intention in the Prescribed Officer's opinion — turn on facts outside the
 * note itself and outside anything this app could sensibly ask about, so they are not offered
 * here. Their absence is not a claim that they do not exist.
 */
enum class StatutoryBar(val rule: String, val label: String) {

    /**
     * Rule 6(3)(iii): carries any extrinsic words or visible representations intended to convey
     * or capable of conveying any message of a political or religious character or furthering the
     * interest of any person or entity.
     */
    POLITICAL_OR_RELIGIOUS_MESSAGE(
        "rule 6(3)(iii)",
        "Carries a political or religious message",
    ),

    /**
     * Rule 6(3)(ii): deliberately cut, torn, defaced, altered or dealt with in any other manner,
     * not necessarily by the claimant, enabling a false claim. Note the "not necessarily by the
     * claimant": the person presenting the note need not be the person who defaced it.
     */
    DELIBERATELY_DEFACED(
        "rule 6(3)(ii)",
        "Deliberately cut, defaced or altered to enable a false claim",
    ),
}

/**
 * Whether a capture can establish the thing the Rules ask for.
 *
 * Rule 8(2) values a note on its single largest *undivided* piece. When the operator declares a
 * note in more than two pieces and the segmenter finds fewer than three, the pieces are lying
 * against each other: the camera sees one continuous sheet, measures the whole assembly, and the
 * largest undivided piece is not something the app has observed at all.
 *
 * Tape does not undivide a piece either. A note taped back into a whole still measures as one
 * sheet, and valuing that assembly is the error that pays out money which is not owed — a real
 * capture of a ₹500 in three pieces measured 91.5% and returned FULL VALUE, ₹500, when its largest
 * piece was closer to half the note.
 *
 * The app warned about this and issued the verdict anyway. It must not: with the divisions
 * invisible there is no basis for a figure, so no figure is offered. The operator separates the
 * pieces so the gaps show, and photographs it again.
 */
object MeasurementFitness {

    /**
     * Whether a capture that cannot support a verdict withholds one.
     *
     * Briefly set to false, and set back after a photograph of a laptop trackpad came through the
     * app. That capture is the argument for this constant existing at all:
     *
     * - The shape check passed it. A MacBook trackpad measures 2.239 against a ₹200's 2.212 —
     *   within 1.2%, where the tolerance is 22%. It is, geometrically, a ₹200 note.
     * - The join detector found three lines at 55.8, 54.3 and 30.1, all above the taped ₹500's
     *   51.0. They were the trackpad's own edges.
     * - What caught it was this: the frame was overfilled, and no printing was seen. Two refusals,
     *   either of which was enough.
     *
     * With this false it measured 79.03 cm² of a ₹200's 96.36 — 82.0%, over the 78 cm² full-value
     * line — and would have paid ₹200 for a photograph of a laptop.
     *
     * The lesson is not that the individual detectors are bad. It is that each of them can be
     * defeated by an object none of them anticipated, and the refusal is what remains when they
     * all fail.
     */
    const val WITHHOLD_ON_UNSUPPORTED_CAPTURES = true


    /**
     * True when the declaration and the measurement cannot both be right, in the direction that
     * overstates value. Consulted by the result screen and by the report writer, so the two
     * cannot disagree about whether a verdict was issued.
     */
    /**
     * @param declaredPieceCount how many pieces the operator counted, when they were asked.
     *
     * Without it this is a floor — "more than two" is satisfied by three — and a note in five
     * pieces whose camera separates three passes. Two of those three are really two fragments
     * touching, so the largest measured piece is inflated and the claim is overpaid. The more
     * pieces a note is in, the more chances two of them touch, and the weaker the floor gets.
     *
     * With a count it is an equality against what the person holding the note actually counted,
     * and it works the same for three pieces or fifteen.
     *
     * Seeing *more* pieces than declared is not withheld. That direction only shrinks the largest
     * undivided piece, so it can only reduce what is paid, and an operator who miscounts downward
     * should not have the claim refused for it.
     */
    fun piecesNotSeparated(
        declared: MutilatedType?,
        pieceCount: Int,
        declaredPieceCount: Int? = null,
    ): Boolean {
        if (declared != MutilatedType.MORE_THAN_TWO_PIECES) return false
        val expected = declaredPieceCount?.coerceAtLeast(3) ?: 3
        return pieceCount < expected
    }

    /**
     * True when the object was not bounded by the scale rectangle.
     *
     * Every figure the app reports is a share: measured area over the denomination's full area.
     * That division is only meaningful if the whole object was inside the frame, because the
     * rectangle is the scale. Once the note runs past it, the app cannot know how much of the
     * object it failed to see, so the numerator is short by an unknown amount and the percentage
     * is arithmetic over an unknown denominator.
     *
     * This was found on a real capture that overflowed at 0.748 against a threshold of 0.08 —
     * nine times over — and was reported as HALF VALUE, 50, verdictCertain true, with the
     * overfilled warning printed above the figure it invalidated.
     */
    fun frameNotBounding(quality: Quality): Boolean = quality == Quality.FRAME_OVERFILLED

    /** True when nothing in the frame was large enough to be a banknote. */
    fun nothingMeasured(quality: Quality): Boolean = quality == Quality.NO_NOTE_DETECTED

    /**
     * True when the quality flag says the area figure is *biased*, not merely noisy.
     *
     * The distinction decides whether a verdict may still be issued, and the uncertainty band is
     * what separates them. [Measurement.areaLowCm2] and [Measurement.areaHighCm2] are produced by
     * re-thresholding the same pixels tighter and looser, so they price in an edge that wobbles.
     * A noisy reading whose band still lands clear of a tier boundary is safe, which is what
     * [Adjudication.verdictCertain] already reports. Withholding on every imperfect capture would
     * make the app unusable at a counter, and the band exists precisely so that is not necessary.
     *
     * A biased reading is different in kind. The band cannot see it, because re-thresholding the
     * same pixels reproduces the same bias: on a pale surface the note's unprinted paper is lost
     * with the desk at every threshold, so a short reading comes back with a tight band and firm
     * certainty. That is what makes it dangerous rather than merely imprecise.
     *
     * Found on a capture that reported SURFACE_TOO_PALE with contrast 102.3 and a band of
     * 82.91-83.68 cm² — under a centimetre wide — and published FULL VALUE, 500, verdictCertain
     * true, with the pale-surface warning printed below the payout it invalidated. The app knows
     * the reading comes in short on a pale surface; paying full face value on one is the app
     * contradicting itself in the claimant's favour.
     *
     * The `when` is exhaustive on purpose: a new [Quality] should not compile until someone has
     * decided which kind it is.
     */
    fun measurementBiased(quality: Quality): Boolean = when (quality) {
        Quality.NO_NOTE_DETECTED, Quality.FRAME_OVERFILLED, Quality.SURFACE_TOO_PALE -> true
        Quality.LOW_CONTRAST, Quality.UNSTABLE_EDGE, Quality.OK -> false
    }

    /**
     * True when the recogniser found no text anywhere in the capture.
     *
     * This is not a genuineness check and must never be described as one. It is the weakest
     * available answer to a question the app otherwise never asks: was the thing measured a
     * banknote at all? The segmenter finds the largest region that differs from the margin, so a
     * sheet of coloured paper filling the frame is measured exactly like a note and returns a
     * percentage with nothing behind it.
     *
     * A banknote carries dense printing across its whole face. Even a badly mutilated one, in a
     * capture good enough to measure, yields text elements — a real ₹100 in the field returned
     * 150. A capture returning none is not evidence of a forgery; it is the absence of any
     * evidence that currency was photographed, which is a different thing and is enough to
     * withhold a figure.
     *
     * The direction of the error decides this. Blocking a real claim costs a second photograph.
     * Paying on a sheet of paper costs the face value.
     */
    fun noPrintingSeen(textElementsSeen: Int): Boolean = textElementsSeen == 0

    /**
     * The single question both the screen and the record ask before publishing an outcome: does
     * this capture support a verdict at all?
     *
     * Warning about a capture and then printing a rupee figure underneath the warning is the
     * failure mode this exists to prevent. A reader takes the figure; the warning is furniture.
     */
    /**
     * True when a lifted edge means part of the paper was turned away from the camera.
     *
     * A note that is not flat is under-measured by an amount the app cannot know, which is the
     * same shape of problem as a pale surface: biased, not noisy, and invisible to the
     * uncertainty band. The response is identical — withhold, and ask for the note to be
     * photographed flat. Estimating the hidden area would be inventing area, and it would land in
     * a payout.
     *
     * [Flatness.Assessment.AskTheOperator] withholds too. A model answering within a hair of its
     * own threshold has not answered, and nothing is paid on an unanswered question.
     */
    fun noteNotFlat(flatness: Flatness.Assessment): Boolean = when (flatness) {
        is Flatness.Assessment.NotFlat -> true
        is Flatness.Assessment.AskTheOperator -> true
        Flatness.Assessment.Flat -> false
    }

    /**
     * True when the capture reads as one undivided piece but the pixels carry a join across it.
     *
     * This is the overpaying direction, and it is the one the piece-count cross-check never
     * covered. That check only fires when the operator *declared* more than two pieces. A note
     * presented as Type I — a portion missing — that has in fact been taped back together reads as
     * a single large piece, satisfies every gate, and is paid the full ladder on an outline that
     * is really two or three pieces sharing a border.
     *
     * [com.noteadjudicator.vision.JoinDetector] answers "is this note joined at all" with about a
     * fivefold margin on the fixtures there are. It does not reliably answer "how many pieces" —
     * on both three-piece fixtures it returns one line too many — so nothing here uses its count.
     * A join seen is enough to stop, and stopping is all it does: the note is photographed again
     * with the pieces separated, which is what step 3 of the shooting guidance already asks for.
     */
    fun joinSeenButNotSeparated(pieceCount: Int, foundAJoin: Boolean): Boolean =
        pieceCount == 1 && foundAJoin

    /**
     * True when the object filling the frame is not shaped like the note it is claimed to be.
     *
     * The segmenter measures the largest region that differs from the margin and divides by the
     * denomination's area. Any object produces a percentage, and a plain sheet produced 84.5% of a
     * ₹500 and was paid ₹500 with every other gate satisfied.
     *
     * See [com.noteadjudicator.vision.BanknoteCheck]. It only speaks above the full-value line,
     * because below it a surviving piece may be any shape at all.
     */
    fun notShapedLikeANote(shape: BanknoteCheck.Finding): Boolean = shape.notShapedLikeANote

    /**
     * @param flatness defaults to [Flatness.Assessment.Flat] so a build with no flatness model
     *   behaves exactly as this app did before one existed. It does not mean "checked and flat" —
     *   the report distinguishes the two, because a record that claims a check which never ran is
     *   worse than one that admits the gap.
     */
    /**
     * True when the app cannot establish that a banknote was photographed at all.
     *
     * This is the one refusal that survives. It is a different question from "is this measurement
     * any good", and it is the only one where publishing a figure is not merely optimistic but
     * meaningless: there is nothing to state a percentage *of*.
     *
     * Three ways to fail it, and each has a real capture behind it:
     *
     * - Nothing in the frame was large enough to be a note.
     * - The object filled the frame but was not the shape of the denomination — a plain sheet
     *   measured 84.5% of a ₹500.
     * - No printing was found anywhere. A photograph of a laptop trackpad returned zero text
     *   elements, and so did the blank sheet; a real ₹50 in the field returned eleven.
     *
     * Everything else — an overfilled frame, a pale surface, pieces the camera could not
     * separate — now publishes its figure with the fault stated beside it. Those captures produce
     * a number that is wrong in a knowable direction rather than a number about nothing.
     */
    fun noBanknotePresent(
        quality: Quality,
        textElementsSeen: Int,
        shape: BanknoteCheck.Finding = BanknoteCheck.Finding.notChecked,
    ): Boolean = nothingMeasured(quality) ||
        notShapedLikeANote(shape) ||
        noPrintingSeen(textElementsSeen)

    fun verdictUnsupported(
        quality: Quality,
        declared: MutilatedType?,
        pieceCount: Int,
        textElementsSeen: Int,
        flatness: Flatness.Assessment = Flatness.Assessment.Flat,
        foundAJoin: Boolean = false,
        shape: BanknoteCheck.Finding = BanknoteCheck.Finding.notChecked,
        declaredPieceCount: Int? = null,
    ): Boolean = notShapedLikeANote(shape) ||
        measurementBiased(quality) ||
        noPrintingSeen(textElementsSeen) ||
        noteNotFlat(flatness) ||
        joinSeenButNotSeparated(pieceCount, foundAJoin) ||
        piecesNotSeparated(declared, pieceCount, declaredPieceCount)
}

object StatutoryBarRules {

    /**
     * Applies a rule 6(3) bar to an adjudication that has already been measured.
     *
     * The measurement is kept rather than discarded. The rule says the claim is rejected, not
     * that the note was never measured, and a report that dropped the figure would be harder to
     * check afterwards, not easier. What changes is the verdict and the payout.
     *
     * A bar can only ever reduce a payout to nothing. It is never applied automatically: the app
     * cannot read a slogan or judge intent, so this runs only on an operator's declaration, and
     * everything that displays the result says whose declaration it was.
     */
    fun apply(adjudication: Adjudication, bar: StatutoryBar?): Adjudication =
        if (bar == null) adjudication
        else adjudication.copy(
            verdict = Verdict.REJECTED,
            payableRupees = 0,
            shortfallToNextTierCm2 = null,
            // The area is no longer near any boundary that matters, because area has stopped
            // deciding anything. Saying "borderline" of a barred claim would be misleading.
            borderline = false,
            verdictCertain = true,
        )
}
