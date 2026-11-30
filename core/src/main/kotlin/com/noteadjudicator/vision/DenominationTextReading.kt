package com.noteadjudicator.vision

/**
 * Decides what denomination a note's printing claims, given the text tokens a recogniser found.
 *
 * Colour cannot identify every denomination and never will: the old and new ₹100 are the same
 * lavender but differ by 17 cm² in area, and ₹200 and ₹500 are separated mainly by saturation,
 * which a phone's white balance flattens. Aspect ratio cannot either — ₹100, ₹200 and ₹500 sit
 * about 2.8% apart, closer than the error in fitting a footprint to a real photograph.
 *
 * What does identify a note is the number printed on it in large type. This reads that and nothing
 * else. It never selects the denomination; it only disagrees with the operator when the note
 * plainly says something different, and it stays silent whenever the printing is unreadable —
 * which on a badly mutilated note it often will be.
 *
 * The recogniser itself is platform code: ML Kit on Android, Vision on iOS. Only the tokens cross
 * into here, so both platforms reach the same verdict from the same evidence by construction
 * rather than by two developers remembering the same rules.
 */
object DenominationTextReading {

    /** Face values that appear as plain numerals on Indian banknotes. */
    private val faceValues = setOf(50, 100, 200, 500, 2000)

    /**
     * How many times the number must appear before the reading is trusted.
     *
     * One. It was two, which blocked every note: on a ₹200 the numeral appears horizontally only
     * once, at the bottom right. The other "₹200" is printed down the left edge, rotated ninety
     * degrees, and text recognition does not read it. Requiring a second sighting meant requiring
     * something that is not there.
     *
     * A single sighting is safe enough because only whole tokens count and the value must match a
     * face value exactly — a serial number like "2NR 354473" yields "354473", not "500".
     */
    private const val REQUIRED_SIGHTINGS = 1

    /**
     * What the recogniser made of the note. [faceValue] is a face value, not a denomination: the
     * printing cannot separate the old ₹100 from the new one, because both are simply marked 100.
     * The rest is carried so a report from the field says why it read what it did.
     */
    data class Reading(
        val faceValue: Int?,
        /** Face values seen and how often, e.g. {200=1}. */
        val sightings: Map<Int, Int>,
        /** How many text elements the recogniser found at all, denomination or not. */
        val elementsSeen: Int,
    )

    val empty = Reading(null, emptyMap(), 0)

    /**
     * @param tokens every text element the recogniser returned, in any order. Tokens are counted
     *   whole: a token is only a denomination sighting if *all* of its alphanumeric characters are
     *   digits and those digits spell a face value exactly. A substring match inside a serial
     *   number would invent denominations that are not there.
     */
    fun decide(tokens: List<String>): Reading {
        val sightings = HashMap<Int, Int>()
        for (token in tokens) {
            val digits = token.filter { it.isDigit() }
            if (digits.isEmpty()) continue
            if (digits.length != token.count { it.isLetterOrDigit() }) continue
            val value = digits.toIntOrNull() ?: continue
            if (value in faceValues) sightings[value] = (sightings[value] ?: 0) + 1
        }

        val best = sightings.maxByOrNull { it.value }
        val decided = when {
            best == null -> null
            best.value < REQUIRED_SIGHTINGS -> null
            // A clear winner, or nothing: two different face values seen equally often means
            // something is wrong with the reading, not that the note has two values.
            sightings.count { it.value == best.value } > 1 -> null
            else -> best.key
        }
        return Reading(decided, sightings, tokens.size)
    }
}
