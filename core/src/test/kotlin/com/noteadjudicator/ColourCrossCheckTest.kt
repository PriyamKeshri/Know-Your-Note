package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.ColourCrossCheck
import com.noteadjudicator.vision.Measurement
import com.noteadjudicator.vision.NoteCrop
import com.noteadjudicator.vision.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import javax.imageio.ImageIO
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter

/**
 * The operator picked ₹100 while holding a ₹200 and the app paid out ₹100 without a murmur. This
 * is the check that catches it — and the checks that stop it becoming the old classifier, which
 * answered confidently about everything and was wrong about ₹200 whenever white balance drained
 * the orange out of it.
 */
class ColourCrossCheckTest {

    private fun reading(hue: Float, saturation: Float, quality: Quality = Quality.OK) = Measurement(
        largestPieceCm2 = 80.0, largestPieceFraction = 0.8, pieces = emptyList(),
        quality = quality, contrast = 100.0, separability = 0.8, overflow = 0.0,
        surfaceOutliers = 0.0, sensitivity = 0.0, areaLowCm2 = 80.0, areaHighCm2 = 80.0,
        threshold = 40, lowThreshold = 20,
        meanHue = hue, meanSaturation = saturation, meanValue = 0.7f,
        maskArgb = null, maskWidth = 0, maskHeight = 0,
    )

    @Test
    fun `an orange note selected as a rupees 100 is contradicted`() {
        val looksLike = ColourCrossCheck.contradicts(Denominations.R100_NEW, reading(44f, 0.55f))
        assertEquals("200", looksLike?.id)
    }

    @Test
    fun `a lavender note selected as a rupees 200 is contradicted`() {
        val looksLike = ColourCrossCheck.contradicts(Denominations.R200, reading(272f, 0.28f))
        assertEquals("100_new", looksLike?.id)
    }

    @Test
    fun `a correctly selected note is left alone`() {
        assertNull(ColourCrossCheck.contradicts(Denominations.R100_NEW, reading(272f, 0.28f)))
        assertNull(ColourCrossCheck.contradicts(Denominations.R200, reading(44f, 0.55f)))
        assertNull(ColourCrossCheck.contradicts(Denominations.R500, reading(52f, 0.13f)))
    }

    @Test
    fun `white balance draining an orange note does not trigger it`() {
        // The exact failure that sank the classifier: a ₹200 whose saturation collapses. Hue is
        // what is being tested, and white balance does not move hue by 70 degrees.
        for (s in listOf(0.55f, 0.40f, 0.30f, 0.22f, 0.16f)) {
            assertNull(
                "a washed-out ₹200 at saturation $s must not be contradicted",
                ColourCrossCheck.contradicts(Denominations.R200, reading(44f, s)),
            )
        }
    }

    @Test
    fun `a reading too grey to judge says nothing`() {
        assertNull(ColourCrossCheck.contradicts(Denominations.R100_NEW, reading(44f, 0.05f)))
        assertNull(
            ColourCrossCheck.contradicts(Denominations.R200, reading(272f, 0.30f, Quality.NO_NOTE_DETECTED)),
        )
    }

    @Test
    fun `denominations without a distinctive colour are never contradicted`() {
        // The old and new ₹100 differ in area by 17 cm² but not usefully in colour, so the app
        // must not offer an opinion about which is which.
        assertNull(ColourCrossCheck.contradicts(Denominations.R100_OLD, reading(44f, 0.55f)))
        assertNull(ColourCrossCheck.contradicts(Denominations.R50_OLD, reading(272f, 0.40f)))
    }

    @Test
    fun `every real fixture agrees with its own denomination`() {
        val manifest = javaClass.getResourceAsStream("/notes/expected.csv")!!
            .bufferedReader().readText()
        var checked = 0
        manifest.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .forEach { line ->
                val f = line.split(",")
                val d = Denominations.byId(f[1]) ?: return@forEach
                val stream = javaClass.getResourceAsStream("/notes/${f[0]}") ?: return@forEach
                val im = ImageIO.read(stream) ?: return@forEach
                val px = IntArray(im.width * im.height)
                im.getRGB(0, 0, im.width, im.height, px, 0, im.width)
                val frame = FrameGeometry
                    .frame(im.width.toDouble() / im.height, d.aspectRatio, true)
                    .toPixels(im.width, im.height)
                val m = NoteSegmenter.measure(px, im.width, im.height, frame, d.areaCm2)
                val contradiction = ColourCrossCheck.contradicts(d, m)
                assertNull(
                    "${f[0]} was wrongly contradicted as ${contradiction?.id}",
                    contradiction,
                )
                checked++
            }
        println("no false contradictions across $checked fixtures")
    }
}
