package com.noteadjudicator

import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertTrue
import com.noteadjudicator.vision.JoinedHalves
import kotlin.test.Test

/**
 * A mismatched note arrives joined, so the seam has to be placed rather than detected. These check
 * that placing it splits the area honestly, and that the suggested starting position is sensible
 * whether or not the join left a visible trace.
 */
class JoinedHalvesTest {

    /** 100 columns, 50 note pixels in each: a rectangle 5000 px in a 10000 px frame. */
    private fun flat(width: Int = 100, height: Int = 50) = IntArray(width) { height }

    @Test
    fun `splitting down the middle halves the area`() {
        val (left, right) = JoinedHalves.split(flat(), pieceAreaCm2 = 78.48, splitColumn = 50)
        assertEquals(39.24, left, 0.01)
        assertEquals(39.24, right, 0.01)
    }

    @Test
    fun `the two halves always sum to the whole piece`() {
        // Wherever the seam is put, no area may be created or lost by putting it there.
        val counts = flat()
        for (cut in 0..100) {
            val (left, right) = JoinedHalves.split(counts, 78.48, cut)
            assertEquals("cut at ${'$'}cut", 78.48, left + right, 0.0001)
        }
    }

    @Test
    fun `a seam off centre gives unequal halves`() {
        val (left, right) = JoinedHalves.split(flat(), 78.48, splitColumn = 30)
        assertTrue("left should be the smaller half", left < right)
        assertEquals(23.54, left, 0.01)
        assertEquals(54.94, right, 0.01)
    }

    @Test
    fun `a split beyond the edges puts everything on one side`() {
        val counts = flat()
        val (allLeft, nothingRight) = JoinedHalves.split(counts, 78.48, splitColumn = 999)
        assertEquals(78.48, allLeft, 0.001)
        assertEquals(0.0, nothingRight, 0.001)

        val (nothingLeft, allRight) = JoinedHalves.split(counts, 78.48, splitColumn = -5)
        assertEquals(0.0, nothingLeft, 0.001)
        assertEquals(78.48, allRight, 0.001)
    }

    @Test
    fun `a visible seam is found`() {
        // A hairline of missing paper where the two halves meet, three columns off centre.
        val counts = flat()
        counts[53] = 6
        assertEquals(53, JoinedHalves.suggestSplit(counts))
    }

    @Test
    fun `a flush join falls back to the middle`() {
        // Nothing in the profile marks the join, so the midpoint is the honest starting position
        // rather than whichever column happened to be a pixel down.
        val counts = flat()
        counts[37] = 49
        assertEquals(50, JoinedHalves.suggestSplit(counts))
    }

    @Test
    fun `the suggestion sits inside the piece rather than the frame`() {
        // The note does not fill the frame: the piece runs from column 20 to 60, so the seam
        // belongs near 40, not near 50.
        val counts = IntArray(100)
        for (x in 20..60) counts[x] = 50
        val suggested = JoinedHalves.suggestSplit(counts)
        assertTrue("suggested $suggested should sit inside the piece", suggested in 21..59)
        assertEquals(40, suggested)
    }

    @Test
    fun `an empty reading suggests the middle and splits to nothing`() {
        val counts = IntArray(100)
        assertEquals(50, JoinedHalves.suggestSplit(counts))
        val (left, right) = JoinedHalves.split(counts, 78.48, 50)
        assertEquals(0.0, left, 0.001)
        assertEquals(0.0, right, 0.001)
    }

    @Test
    fun `a real joined note splits into two payable halves`() {
        // The field case: a ₹200 whose joined halves measured 78.48 cm² as one sheet and were
        // valued at full face value. Split down the seam, each half is about 40% of a note, which
        // is half value each — the same ₹200 here, but for the right reason, and the reasoning
        // diverges the moment the halves are smaller.
        val counts = flat()
        val (left, right) = JoinedHalves.split(counts, pieceAreaCm2 = 78.48, splitColumn = 50)
        assertEquals(39.24, left, 0.01)
        assertEquals(39.24, right, 0.01)
        val d = com.noteadjudicator.rules.Denominations.R200
        val a = com.noteadjudicator.rules.MismatchedNoteRules.adjudicate(
            d,
            listOf(
                com.noteadjudicator.rules.HalfMeasurement(left),
                com.noteadjudicator.rules.HalfMeasurement(right),
            ),
        )
        assertEquals(2, a.halves.size)
        assertEquals(200, a.payableRupees)
    }
}
