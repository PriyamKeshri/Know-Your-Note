package com.noteadjudicator.rules

/**
 * The RBI's classification of banknotes eligible for exchange, and the sub-types it lists under
 * each. Definitions follow the Reserve Bank's own wording.
 *
 * The classification is not cosmetic: it decides whether the adjudication scale applies at all.
 * Only two of the eight sub-types here are measured by area. Getting a note into the wrong bucket
 * is a worse error than measuring it imprecisely, which is why the app asks before it photographs.
 */
enum class NoteCategory(val id: String) {
    /** Dirty from normal use, or two pieces of the same note pasted back together. Still whole. */
    SOILED("soiled"),

    /** A portion missing, more than two pieces, or halves of two different notes joined. */
    MUTILATED("mutilated"),

    /** Obliterated, shrunk, washed, altered or indecipherable — but not mutilated. */
    IMPERFECT("imperfect"),

    /** Brittle, badly burnt, charred, or inseparably stuck together. Cannot be handled. */
    SPECIAL_PROCEDURE("special"),
}

enum class SoiledType(val id: String) {
    /** A banknote that has become dirty due to wear and tear on account of normal usage. */
    DIRTY_FROM_USE("soiled_i"),

    /**
     * A banknote that has two pieces pasted together, wherein both the pieces presented belong to
     * the same note and form the entire note.
     */
    TWO_PIECES_SAME_NOTE("soiled_ii"),
}

/**
 * The conditions that make a note mutilated, in the words the Rules use for them.
 *
 * Rule 2(g) of the Reserve Bank of India (Note Refund) Rules, 2009 as amended in 2018:
 *
 *   "mutilated note" means a note of which a portion is missing or which is composed of more than
 *   two pieces
 *
 * and rule 2(h):
 *
 *   "mismatched note" means a mutilated note which has been formed by joining a half note of any
 *   one note to a half note of another note
 *
 * The Rules do not number these — "Type I", "Type II" and "Type III" are this app's own
 * shorthand and appear nowhere in the statute. They are kept because they are what the operators
 * using this app already say, and a screen that renames the categories out from under them costs
 * more than the imprecision does.
 *
 * The record therefore carries both: the shorthand the operator saw, and the rule it answers to,
 * so a report and the screen behind it name the same thing and an auditor can still find the
 * provision.
 *
 * [label] is what the report writes. It stays one stable English string whatever language the
 * operator reads the screen in.
 */
enum class MutilatedType(val id: String, val label: String) {
    /** A banknote of which a portion is missing. */
    PORTION_MISSING("mutilated_i", "Type I — a portion is missing (rule 2(g))"),

    /** A banknote which is composed of more than two pieces. */
    MORE_THAN_TWO_PIECES("mutilated_ii", "Type II — more than two pieces (rule 2(g))"),

    /**
     * A mutilated note formed by joining a half note of one note to a half note of another —
     * a mismatched banknote, identified by serial number, signature or other security features.
     */
    MISMATCHED("mutilated_iii", "Type III — mismatched banknote (rule 2(h))"),
}

/** What the app should do with a note once it has been classified. */
enum class Handling {
    /** Exchange at full face value. Nothing to measure. */
    FULL_VALUE,

    /** The adjudication scale applies: measure the largest undivided piece. */
    MEASURE_BY_AREA,

    /**
     * Two halves of two *different* notes. Each half is measured and adjudicated as a note in its
     * own right, so two halves that each survive at 40-80% come to full face value between them.
     *
     * This is only sound once the operator has confirmed the two halves carry different serial
     * numbers — that is what makes them two notes rather than one. The app cannot read serial
     * numbers, so it asks, and it keeps saying so on the result.
     */
    MEASURE_AS_TWO_NOTES,

    /** Not something this app can decide. Hand the note to an authorised officer. */
    REFER_TO_OFFICER,

    /**
     * Do not handle the note further at all — no flattening, no pressing, no photographing
     * against a scale. Send it to an RBI issue office under the special procedure.
     */
    DO_NOT_HANDLE,
}

object NoteHandling {

    fun forSoiled(): Handling = Handling.FULL_VALUE

    /**
     * A mismatched note is measured differently from the other two types rather than not at all.
     *
     * The halves come from two different notes, so the largest-undivided-piece rule does not
     * apply to the assembly: there is no single note here to take the largest piece of. Each half
     * is instead adjudicated as its own note, which is why two halves surviving at 40-80% each
     * come to full face value between them, and why the other halves of those two notes can still
     * be presented separately without anyone being paid twice.
     *
     * What the app still cannot do is establish that the halves *are* two notes. That turns on
     * serial numbers and security features, so the operator confirms it before the camera opens
     * and the result says so plainly.
     */
    fun forMutilated(type: MutilatedType): Handling = when (type) {
        MutilatedType.PORTION_MISSING,
        MutilatedType.MORE_THAN_TWO_PIECES,
        -> Handling.MEASURE_BY_AREA

        MutilatedType.MISMATCHED -> Handling.MEASURE_AS_TWO_NOTES
    }

    fun forImperfect(): Handling = Handling.REFER_TO_OFFICER

    fun forSpecialProcedure(): Handling = Handling.DO_NOT_HANDLE

    /** True only where photographing the note against the scale is the right next step. */
    fun opensCamera(handling: Handling): Boolean =
        handling == Handling.MEASURE_BY_AREA || handling == Handling.MEASURE_AS_TWO_NOTES

    /** True where each piece in the frame is a separate note rather than part of one. */
    fun measuresEachPieceSeparately(handling: Handling): Boolean =
        handling == Handling.MEASURE_AS_TWO_NOTES
}

/**
 * What a bank pays for a soiled note.
 *
 * Soiling is a cosmetic condition, not a loss of area, so the note is worth its face value however
 * dirty it is. Kept beside the mutilated-note rules so that all of the refund policy lives in one
 * place and none of it is hardcoded in the UI.
 */
fun soiledNoteValue(denomination: Denomination): Int = denomination.faceValue
