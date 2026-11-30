package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * The uncertainty band has to describe the very figure it accompanies. If the two are computed by
 * even slightly different routes the band stops bracketing the measurement, and every check built
 * on it — whether the verdict is firm, whether the reading is stable — starts answering a question
 * about some other number.
 *
 * This went wrong in the field: a real ₹200 measured 79.34 cm² and reported a band of 77.25–77.25,
 * because the band's probe skipped the hole-filling step the measurement performs. A reading with
 * a sensitivity of exactly zero was reported as an uncertain verdict.
 */
class UncertaintyBandTest {

    private fun fixtures(): List<Pair<String, String>> {
        val manifest = javaClass.getResourceAsStream("/notes/expected.csv")!!
            .bufferedReader().readText()
        val fromCsv = manifest.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { val f = it.split(","); f[0] to f[1] }
            .toList()
        return fromCsv + listOf(
            "real_500_on_dark_mat.png" to "500",
            "real_500_damaged.png" to "500",
            "framed_500_with_shadow.png" to "500",
            "overflow_200_viewfinder.png" to "200",
        )
    }

    @Test
    fun `the band always contains the measurement it describes`() {
        var checked = 0
        for ((file, denomId) in fixtures()) {
            val d = Denominations.byId(denomId) ?: continue
            val stream = javaClass.getResourceAsStream("/notes/$file") ?: continue
            val image = ImageIO.read(stream) ?: continue
            val px = IntArray(image.width * image.height)
            image.getRGB(0, 0, image.width, image.height, px, 0, image.width)
            val frame = FrameGeometry
                .frame(image.width.toDouble() / image.height, d.aspectRatio, true)
                .toPixels(image.width, image.height)

            val m = NoteSegmenter.measure(px, image.width, image.height, frame, d.areaCm2)
            checked++

            assertTrue(
                "$file: band %.2f–%.2f does not contain its own measurement %.2f".format(
                    m.areaLowCm2, m.areaHighCm2, m.largestPieceCm2,
                ),
                m.largestPieceCm2 >= m.areaLowCm2 - 0.01 &&
                    m.largestPieceCm2 <= m.areaHighCm2 + 0.01,
            )
            assertTrue("$file: band is inverted", m.areaHighCm2 >= m.areaLowCm2)
        }
        assertTrue("no fixtures were checked", checked >= 15)
        println("band brackets its measurement on all $checked fixtures")
    }
}
