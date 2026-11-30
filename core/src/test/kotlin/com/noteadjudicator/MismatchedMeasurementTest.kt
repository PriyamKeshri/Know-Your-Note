package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.MismatchedNoteRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/**
 * Runs the shipped pipeline over a photograph of a note in two separated pieces and values it the
 * way a mismatched note is valued — each piece as a note of its own.
 *
 * The unit tests around [MismatchedNoteRules] check the arithmetic from hand-written areas. This
 * checks the part that cannot be hand-written: that the segmenter actually finds two pieces, that
 * each carries an uncertainty band of its own, and that those bands describe the pieces they are
 * attached to.
 */
class MismatchedMeasurementTest {

    private fun load(name: String): Triple<IntArray, Int, Int> {
        val stream = requireNotNull(javaClass.getResourceAsStream("/notes/$name")) { "missing $name" }
        val image: BufferedImage = ImageIO.read(stream)
        val pixels = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, pixels, 0, image.width)
        return Triple(pixels, image.width, image.height)
    }

    private fun measure(name: String, denominationId: String) = run {
        val d = requireNotNull(Denominations.byId(denominationId))
        val (pixels, w, h) = load(name)
        val frame = FrameGeometry
            .frame(w.toDouble() / h.toDouble(), d.aspectRatio, true)
            .toPixels(w, h)
        d to NoteSegmenter.measure(pixels, w, h, frame, d.areaCm2)
    }

    @Test
    fun `a note in two separated pieces yields two measured pieces`() {
        val (_, m) = measure("200_split_30.png", "200")
        assertEquals("the split fixture must read as two pieces", 2, m.pieceCount)
    }

    @Test
    fun `every piece carries a band of its own`() {
        val (_, m) = measure("200_split_30.png", "200")
        assertEquals(m.pieces.size, m.pieceAreaLowCm2.size)
        assertEquals(m.pieces.size, m.pieceAreaHighCm2.size)
    }

    @Test
    fun `each piece's band brackets that piece`() {
        // The same property the single-piece band has to satisfy. A band that does not contain the
        // figure it describes is meaningless, and one that is zero-width by accident would report
        // a shaky half as certain.
        for (name in listOf("200_split_30.png", "500_ragged_tear_55.png", "100_new_clean_tear_65.png")) {
            val id = name.substringBefore("_").let { if (it == "100") "100_new" else it }
            val (_, m) = measure(name, if (name.startsWith("100_new")) "100_new" else id)
            m.pieces.forEachIndexed { i, piece ->
                val low = m.pieceAreaLowCm2[i]
                val high = m.pieceAreaHighCm2[i]
                assertTrue(
                    "$name piece $i: band $low-$high does not contain ${piece.areaCm2}",
                    piece.areaCm2 in low..high,
                )
            }
        }
    }

    @Test
    fun `the two pieces are valued as two separate notes`() {
        val (d, m) = measure("200_split_30.png", "200")
        val a = MismatchedNoteRules.adjudicate(
            d,
            m.pieces.take(2).mapIndexed { i, piece ->
                HalfMeasurement(piece.areaCm2, m.pieceAreaLowCm2[i], m.pieceAreaHighCm2[i])
            },
        )
        assertEquals(2, a.halves.size)

        // The larger piece is about 70% of a ₹200, which clears half value on its own note.
        assertEquals(Verdict.HALF_VALUE, a.halves[0].verdict)
        assertEquals(100, a.halves[0].payableRupees)

        // Two pieces of one note cannot exceed one note's area, so nothing is flagged.
        assertTrue("two pieces of one note must fit inside it", !a.exceedsOneNote)

        // Whatever the halves come to, no piece is paid more than its own note is worth.
        for (half in a.halves) {
            assertTrue(
                "half paid ${half.payableRupees}",
                half.payableRupees in 0..d.faceValue,
            )
        }
    }

    @Test
    fun `a whole note measured as mismatched pays only its one piece`() {
        // An intact note declared mismatched finds one piece. It must not be doubled into two
        // notes by the piece-wise rule — there is only one piece to value.
        val (d, m) = measure("200_soiled_00.png", "200")
        val a = MismatchedNoteRules.adjudicate(
            d,
            m.pieces.take(2).mapIndexed { i, piece ->
                HalfMeasurement(piece.areaCm2, m.pieceAreaLowCm2[i], m.pieceAreaHighCm2[i])
            },
        )
        assertEquals("an intact note is one piece", 1, a.halves.size)
        assertTrue(
            "one intact piece cannot pay more than face value, paid ${a.payableRupees}",
            a.payableRupees <= d.faceValue,
        )
    }
}
