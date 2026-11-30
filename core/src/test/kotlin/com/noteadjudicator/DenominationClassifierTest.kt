package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.ColourHeuristicClassifier
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.DenominationGuess
import com.noteadjudicator.vision.Measurement
import com.noteadjudicator.vision.NoteCrop
import com.noteadjudicator.vision.Quality
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertNull
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

/**
 * The colour heuristic run end to end: segment a synthetic note, take its mean hue and saturation,
 * and see which denomination comes back. Colours are approximate mid-tones of the paper as
 * photographed, not the exact spot colours.
 */
class DenominationClassifierTest {

    private val width = 600
    private val height = 800
    private val background = 0xFF101010.toInt()
    private val classifier = ColourHeuristicClassifier()

    private fun classifyNote(colour: Int, denominationId: String): Pair<String?, Float> {
        val d = Denominations.byId(denominationId)!!
        val px = IntArray(width * height) { background }
        val frame = FrameGeometry
            .frame(width.toDouble() / height, d.aspectRatio, true)
            .toPixels(width, height)
        for (y in frame.top until frame.bottom) {
            for (x in frame.left until frame.right) px[y * width + x] = colour
        }

        val m = NoteSegmenter.measure(px, width, height, frame, d.areaCm2)
        assertEquals(Quality.OK, m.quality)

        val crop = NoteSegmenter.crop(px, width, height, frame)
        val guess = classifier.classify(crop, m)
        return guess?.denomination?.id to (guess?.confidence ?: 0f)
    }

    @Test
    fun `lavender reads as the new rupees 100`() {
        val (id, confidence) = classifyNote(0xFFC6B2D8.toInt(), "100_new")
        assertEquals("100_new", id)
        assertTrue("confidence was $confidence", confidence > 0.9f)
    }

    @Test
    fun `bright yellow reads as rupees 200`() {
        val (id, confidence) = classifyNote(0xFFE8BA60.toInt(), "200")
        assertEquals("200", id)
        assertTrue("confidence was $confidence", confidence > 0.9f)
    }

    @Test
    fun `stone grey reads as rupees 500`() {
        val (id, confidence) = classifyNote(0xFFC4BEB0.toInt(), "500")
        assertEquals("500", id)
        assertTrue("confidence was $confidence", confidence > 0.9f)
    }

    @Test
    fun `a worn rupees 200 still reads as rupees 200`() {
        val (id, _) = classifyNote(0xFFC6A468.toInt(), "200")
        assertEquals("200", id)
    }

    @Test
    fun `a greyscale frame yields no guess at all`() {
        // Live analysis on a colourless source must decline rather than invent a denomination.
        val d = Denominations.R500
        val px = IntArray(width * height) { background }
        val frame = FrameGeometry
            .frame(width.toDouble() / height, d.aspectRatio, true)
            .toPixels(width, height)
        for (y in frame.top until frame.bottom) {
            for (x in frame.left until frame.right) px[y * width + x] = 0xFFB4B4B4.toInt()
        }

        val m = NoteSegmenter.measure(px, width, height, frame, d.areaCm2)
        val crop = NoteSegmenter.crop(px, width, height, frame)

        assertNull(classifier.classify(crop, m))
    }

    @Test
    fun `a rupees 200 note flips to rupees 500 once white balance drains its colour`() {
        // Why the suggestion was taken out of the app. The two classes are separated by saturation
        // far more than by hue, and a phone's auto white balance treats an orange note filling the
        // viewfinder as a cast to be corrected. As the orange drains away the classifier does not
        // hesitate — it switches to ₹500 and grows more certain.
        val orange = classifyHueSat(hue = 44f, saturation = 0.58f)
        assertEquals("200", orange?.denomination?.id)

        val neutralised = classifyHueSat(hue = 44f, saturation = 0.18f)
        assertEquals(
            "a washed-out ₹200 is read as ₹500",
            "500",
            neutralised?.denomination?.id,
        )
        assertTrue(
            "and confidently so, which is what made it dangerous",
            (neutralised?.confidence ?: 0f) > 0.9f,
        )
    }

    @Test
    fun `the classifier almost never declines to answer`() {
        var opinions = 0
        var total = 0
        var hue = 0
        while (hue < 360) {
            var s = 3
            while (s < 100) {
                total++
                if (classifyHueSat(hue.toFloat(), s / 100f) != null) opinions++
                s++
            }
            hue += 2
        }
        // Over 95% of all possible colours get a confident denomination out of it, which is why it
        // could not be trusted to stay quiet when it had nothing useful to say.
        assertTrue("it answered $opinions of $total", opinions.toDouble() / total > 0.95)
    }

    /** Runs the prototype scoring directly, bypassing segmentation. */
    private fun classifyHueSat(hue: Float, saturation: Float): DenominationGuess? {
        val measurement = Measurement(
            largestPieceCm2 = 50.0, largestPieceFraction = 0.5, pieces = emptyList(),
            quality = Quality.OK, contrast = 100.0, separability = 0.8, overflow = 0.0,
            surfaceOutliers = 0.0, sensitivity = 0.0, areaLowCm2 = 50.0, areaHighCm2 = 50.0,
            threshold = 40, lowThreshold = 20,
            meanHue = hue, meanSaturation = saturation, meanValue = 0.7f,
            maskArgb = null, maskWidth = 0, maskHeight = 0,
        )
        return classifier.classify(NoteCrop(IntArray(0), 0, 0), measurement)
    }
}
