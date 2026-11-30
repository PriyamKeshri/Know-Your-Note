package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.vision.ColourHeuristicClassifier
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Runs the shipped measurement pipeline over rendered ₹100, ₹200 and ₹500 notes spoiled in the
 * ways real notes are: clean and ragged tears, lost corners, burnt edges, interior holes, notes
 * split in two, and heavy soiling. Each fixture carries the exact surviving area, measured from
 * the paint mask before any camera effects, so the verdicts here are checked against ground truth
 * rather than against the pipeline's own output.
 *
 * The fixtures assume a well-aligned capture: the note's original footprint coincides with the
 * frame. Operator misalignment is the dominant real-world error and is measured separately in
 * [misalignment shifts the measured area roughly in proportion].
 *
 * Regenerate with `tools/gen_notes.py`.
 */
class SpoiledNoteFixtureTest {

    private class Fixture(
        val file: String,
        val denominationId: String,
        val truthCm2: Double,
        val truthPercent: Double,
        val expected: Verdict,
    )

    private fun fixtures(): List<Fixture> {
        val text = requireNotNull(javaClass.getResourceAsStream("/notes/expected.csv")) {
            "fixture manifest missing"
        }.bufferedReader().readText()

        return text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val f = line.split(",")
                Fixture(f[0], f[1], f[2].toDouble(), f[3].toDouble(), Verdict.valueOf(f[4]))
            }
            .toList()
    }

    private fun load(name: String): Triple<IntArray, Int, Int> {
        val stream = requireNotNull(javaClass.getResourceAsStream("/notes/$name")) { "missing $name" }
        val image: BufferedImage = ImageIO.read(stream)
        val pixels = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, pixels, 0, image.width)
        return Triple(pixels, image.width, image.height)
    }

    private class Outcome(
        val fixture: Fixture,
        val measuredCm2: Double,
        val verdict: Verdict,
        val error: Double,
        val pieces: Int,
        val quality: String,
        val overflow: Double,
        val guessId: String?,
    )

    private fun run(fixture: Fixture): Outcome {
        val d = requireNotNull(Denominations.byId(fixture.denominationId))
        val (pixels, w, h) = load(fixture.file)

        val frame = FrameGeometry
            .frame(w.toDouble() / h, d.aspectRatio, noteLandscape = true)
            .toPixels(w, h)

        val m = NoteSegmenter.measure(pixels, w, h, frame, d.areaCm2)
        val adjudication = NoteRefundRules.adjudicate(d, m.largestPieceCm2, m.areaLowCm2, m.areaHighCm2)
        val crop = NoteSegmenter.crop(pixels, w, h, frame)
        val guess = ColourHeuristicClassifier().classify(crop, m)

        return Outcome(
            fixture = fixture,
            measuredCm2 = m.largestPieceCm2,
            verdict = adjudication.verdict,
            error = m.largestPieceCm2 - fixture.truthCm2,
            pieces = m.pieceCount,
            quality = m.quality.name,
            overflow = m.overflow,
            guessId = guess?.denomination?.id,
        )
    }

    @Test
    fun `spoiled notes are measured and adjudicated correctly`() {
        val outcomes = fixtures().map(::run)
        assertTrue("no fixtures found", outcomes.isNotEmpty())

        println(
            "%-30s %9s %9s %8s %7s %-17s %s".format(
                "fixture", "truth", "measured", "error", "pieces", "quality", "verdict",
            ),
        )
        outcomes.forEach {
            println(
                "%-30s %8.2f %9.2f %+8.2f %7d %-17s overflow=%.3f".format(
                    it.fixture.file, it.fixture.truthCm2, it.measuredCm2,
                    it.error, it.pieces, it.quality, it.overflow,
                ),
            )
        }
        val worst = outcomes.maxByOrNull { abs(it.error) }!!
        println("worst absolute error: %.2f cm² on %s".format(abs(worst.error), worst.fixture.file))

        val wrongVerdict = outcomes.filter { it.verdict != it.fixture.expected }
        assertTrue(
            "wrong verdict on: " + wrongVerdict.joinToString {
                "${it.fixture.file} got ${it.verdict} want ${it.fixture.expected} " +
                    "(measured %.2f vs truth %.2f)".format(it.measuredCm2, it.fixture.truthCm2)
            },
            wrongVerdict.isEmpty(),
        )

        outcomes.forEach {
            assertTrue(
                "%s measured %.2f cm² against a true %.2f cm²".format(
                    it.fixture.file, it.measuredCm2, it.fixture.truthCm2,
                ),
                abs(it.error) <= MAX_ERROR_CM2,
            )
        }
    }

    @Test
    fun `a note split in two is measured on its largest piece alone`() {
        val split = fixtures().first { it.file.contains("split") }
        val outcome = run(split)

        assertTrue("expected more than one piece, found ${outcome.pieces}", outcome.pieces > 1)
        assertEquals(split.truthCm2, outcome.measuredCm2, MAX_ERROR_CM2)
    }

    @Test
    fun `heavy soiling does not eat into the measured area`() {
        fixtures().filter { it.file.contains("soiled") }.forEach {
            val outcome = run(it)
            assertEquals(Verdict.FULL_VALUE, outcome.verdict)
            assertEquals("${it.file} lost area to grime", it.truthCm2, outcome.measuredCm2, MAX_ERROR_CM2)
        }
    }

    @Test
    fun `denomination is recognised from colour on spoiled notes`() {
        val outcomes = fixtures().map(::run)
        val wrong = outcomes.filter { it.guessId != it.fixture.denominationId }
        println("colour classifier: ${outcomes.size - wrong.size}/${outcomes.size} correct")
        wrong.forEach { println("  missed ${it.fixture.file}: got ${it.guessId}") }
        assertTrue(
            "classifier missed: " + wrong.joinToString { "${it.fixture.file}->${it.guessId}" },
            wrong.size <= MAX_CLASSIFIER_MISSES,
        )
    }

    private companion object {
        /** Tolerance against ground truth, in cm². Well inside the 2 cm² borderline band. */
        const val MAX_ERROR_CM2 = 1.5

        /** Soiling can push a note's colour far enough to fool a pure hue heuristic. */
        const val MAX_CLASSIFIER_MISSES = 2
    }
}
