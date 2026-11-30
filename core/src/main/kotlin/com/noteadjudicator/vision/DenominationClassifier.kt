package com.noteadjudicator.vision

import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.Denominations
import kotlin.math.exp

data class DenominationGuess(
    val denomination: Denomination,
    /** 0..1, normalised across the candidate set. Treat anything below ~0.6 as a weak guess. */
    val confidence: Float,
)

interface DenominationClassifier {
    val isAvailable: Boolean
    fun classify(crop: NoteCrop, measurement: Measurement): DenominationGuess?
}

/**
 * Colour-prototype classifier over the three denominations the app targets.
 *
 * **Not wired into the app.** It is kept because it documents the approach and carries the
 * TensorFlow Lite upgrade path, but nothing in the UI calls it, and the denomination is chosen by
 * the operator instead. Two findings put it here, both from real captures rather than fixtures:
 *
 * 1. It cannot say "I don't know". Across the whole hue/saturation space only 3.3% returns no
 *    opinion, and it clears the 55% confidence bar over 95% of it. Pointed at a living room it
 *    reported ₹500 at 99% confidence.
 *
 * 2. The ₹200 and ₹500 prototypes sit 12° apart in hue and are separated almost entirely by
 *    saturation — 0.58 against 0.13. A phone's automatic white balance, faced with an orange note
 *    filling the viewfinder, reads that orange as a colour cast and neutralises it. As the
 *    saturation of a real ₹200 falls below about 0.28 the classifier flips to ₹500 and grows more
 *    confident the further it falls: 77% at 0.25, 93% at 0.20, 98% at 0.15. That is exactly what
 *    happened in the field.
 *
 * Absolute colour from an auto-white-balanced camera is not a sound basis for deciding a face
 * value, and a face value decides a payout. Replacing the prototypes with a trained model
 * ([AssetModelClassifier]) would be a real fix; retuning these numbers would not.
 */
class ColourHeuristicClassifier : DenominationClassifier {

    private class Prototype(
        val denomination: Denomination,
        val hue: Float,
        val saturation: Float,
        val hueTolerance: Float,
        val saturationTolerance: Float,
    )

    private val prototypes = listOf(
        Prototype(Denominations.R100_NEW, hue = 272f, saturation = 0.28f, hueTolerance = 38f, saturationTolerance = 0.22f),
        Prototype(Denominations.R200, hue = 44f, saturation = 0.58f, hueTolerance = 26f, saturationTolerance = 0.22f),
        Prototype(Denominations.R500, hue = 56f, saturation = 0.13f, hueTolerance = 60f, saturationTolerance = 0.12f),
    )

    override val isAvailable = true

    override fun classify(crop: NoteCrop, measurement: Measurement): DenominationGuess? {
        if (measurement.quality == Quality.NO_NOTE_DETECTED) return null
        // A greyscale source (or a genuinely colourless reading) carries no usable signal.
        if (measurement.meanSaturation < 0.03f) return null

        val scores = prototypes.map { p ->
            val dh = hueDistance(measurement.meanHue, p.hue) / p.hueTolerance
            val ds = (measurement.meanSaturation - p.saturation) / p.saturationTolerance
            p to exp(-(dh * dh + ds * ds).toDouble()).toFloat()
        }

        val total = scores.sumOf { it.second.toDouble() }.toFloat()
        if (total <= 1e-6f) return null

        val best = scores.maxByOrNull { it.second } ?: return null
        return DenominationGuess(best.first.denomination, best.second / total)
    }
}

/**
 * Placeholder for an on-device TensorFlow Lite classifier.
 *
 * To enable it: train a small classifier over the denominations in [Denominations.all], export it
 * to `app/src/main/assets/note_denomination.tflite` with a matching `labels.txt` whose lines are
 * [Denomination.id] values, uncomment the TensorFlow Lite dependencies in `app/build.gradle.kts`,
 * and fill in [classify]. Until then this reports itself unavailable and the app falls back to
 * [ColourHeuristicClassifier].
 */
class AssetModelClassifier : DenominationClassifier {
    override val isAvailable = false
    override fun classify(crop: NoteCrop, measurement: Measurement): DenominationGuess? = null
}

/** Uses the model when one has been shipped, otherwise the colour heuristic. */
class CompositeClassifier(
    private val model: DenominationClassifier = AssetModelClassifier(),
    private val fallback: DenominationClassifier = ColourHeuristicClassifier(),
) : DenominationClassifier {
    override val isAvailable = model.isAvailable || fallback.isAvailable

    override fun classify(crop: NoteCrop, measurement: Measurement): DenominationGuess? =
        if (model.isAvailable) model.classify(crop, measurement) else fallback.classify(crop, measurement)
}
