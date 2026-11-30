package com.noteadjudicator.vision

import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.Denominations

/**
 * Checks the note's colour against the denomination the operator selected, and speaks up only when
 * the two plainly disagree.
 *
 * This is deliberately not the classifier that was removed. That one had to *choose* a
 * denomination, which meant answering even when it had nothing to go on, and it failed on exactly
 * the case it was worst at: ₹200 and ₹500 differ mainly in saturation, and a phone's white balance
 * drains saturation out of an orange note until it reads as grey.
 *
 * Contradiction is a much weaker claim. It fires only on a difference far larger than white balance
 * can produce — a ₹200 selected as a ₹100 is 130° apart in hue, orange against lavender — and it
 * never changes the verdict or the face value. The operator's choice stands; the app just says the
 * note does not look like it.
 */
object ColourCrossCheck {

    /**
     * What each denomination should look like. Only the notes with a colour distinctive enough to
     * be sure about are listed; the rest are never contradicted.
     */
    private class Profile(
        val denomination: Denomination,
        /** Nominal hue in degrees, or null where the paper is too neutral for hue to mean much. */
        val hue: Float?,
        /** Upper bound on saturation, for the notes whose whole character is being unsaturated. */
        val maxSaturation: Float? = null,
    )

    private val profiles = listOf(
        Profile(Denominations.R100_NEW, hue = 272f),
        Profile(Denominations.R200, hue = 44f),
        Profile(Denominations.R50_NEW, hue = 200f),
        Profile(Denominations.R500, hue = null, maxSaturation = 0.40f),
    )

    /** Below this the reading is too grey for its hue to carry any information. */
    private const val MIN_TRUSTWORTHY_SATURATION = 0.14f

    /**
     * How far the hue must be off before the app will contradict the operator. Wide on purpose:
     * the denominations that matter sit 130° or more apart, and a narrow band would start firing
     * on lighting rather than on a genuine mismatch.
     */
    private const val MISMATCH_DEGREES = 70f

    /**
     * Returns the denomination the note looks more like, or null when the colour is consistent
     * with what was selected, or too uncertain to say anything at all.
     */
    fun contradicts(selected: Denomination, measurement: Measurement): Denomination? {
        if (measurement.quality == Quality.NO_NOTE_DETECTED) return null
        if (measurement.meanSaturation < MIN_TRUSTWORTHY_SATURATION) return null

        val profile = profiles.firstOrNull { it.denomination.id == selected.id } ?: return null
        val hue = measurement.meanHue
        val saturation = measurement.meanSaturation

        val consistent = when {
            profile.hue != null -> hueDistance(hue, profile.hue) <= MISMATCH_DEGREES
            profile.maxSaturation != null -> saturation <= profile.maxSaturation
            else -> true
        }
        if (consistent) return null

        // Only name an alternative when one fits clearly; otherwise say nothing rather than guess.
        val better = profiles
            .filter { it.denomination.id != selected.id && it.hue != null }
            .filter { hueDistance(hue, it.hue!!) <= MISMATCH_DEGREES / 2 }
            .minByOrNull { hueDistance(hue, it.hue!!) }

        return better?.denomination ?: selected.takeIf { false }
    }
}
