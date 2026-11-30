package com.noteadjudicator.vision

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Splitting a mismatched note whose halves are joined.
 *
 * A mismatched note is presented already assembled — someone joined a half of one note to a half
 * of another, and that assembly is the object being adjudicated. It cannot be pulled apart: it is
 * evidence, it is often taped, and separating it would destroy the very thing an officer needs to
 * examine. So the segmenter is right to see one continuous sheet, and asking the operator to lay
 * the halves apart, as the app first did, asks for something that cannot be done.
 *
 * What the operator *can* do is see the seam — the serial numbers differ either side of it. This
 * turns a seam position into two areas, cheaply enough to recompute while a finger is dragging.
 */
object JoinedHalves {

    /** How far either side of centre a suggested seam is looked for, as a share of the width. */
    private const val SEARCH_BAND = 0.20

    /** How much emptier than its surroundings a column must be to be taken for a seam. */
    private const val SEAM_DEPTH = 0.90

    /**
     * The area either side of [splitColumn], in cm².
     *
     * Scaled against the joined piece's own measured area rather than against the frame, which
     * needs no extra knowledge of the frame's pixel dimensions and makes the two halves sum to
     * exactly what was measured. Moving the seam can then only ever move area from one half to the
     * other; it can never create or lose any.
     *
     * @param pieceAreaCm2 area of the joined piece as measured, i.e. `largestPieceCm2`.
     * @param splitColumn column the seam runs down; pixels before it fall to the left half.
     */
    fun split(
        columnCounts: IntArray,
        pieceAreaCm2: Double,
        splitColumn: Int,
    ): Pair<Double, Double> {
        var total = 0L
        for (count in columnCounts) total += count
        if (total <= 0L) return 0.0 to 0.0
        val cut = splitColumn.coerceIn(0, columnCounts.size)
        var leftPx = 0L
        for (x in 0 until cut) leftPx += columnCounts[x]
        val left = leftPx.toDouble() / total * pieceAreaCm2
        return left to (pieceAreaCm2 - left)
    }

    /**
     * Where the seam probably runs.
     *
     * Two halves joined edge to edge usually leave a trace — a hairline of shadow or a strip of
     * missing paper — which shows up as a column carrying fewer note pixels than its neighbours.
     * Where no such dip exists the halves are flush, and the midpoint of the piece is as good a
     * starting position as any. Either way this is only a starting position: the operator moves it.
     */
    fun suggestSplit(columnCounts: IntArray): Int {
        val occupied = columnCounts.indices.filter { columnCounts[it] > 0 }
        if (occupied.isEmpty()) return columnCounts.size / 2
        val first = occupied.first()
        val last = occupied.last()
        // The column that divides the piece evenly: everything before it on the left, from it on
        // the right. (first + last) / 2 is one column short of that and biases every default seam.
        val middle = first + (last - first + 1) / 2
        val band = max(1, ((last - first) * SEARCH_BAND).roundToInt())

        val from = max(first + 1, middle - band)
        val to = min(last - 1, middle + band)
        if (from >= to) return middle

        var bestColumn = middle
        var bestCount = Int.MAX_VALUE
        for (x in from..to) {
            if (columnCounts[x] < bestCount) {
                bestCount = columnCounts[x]
                bestColumn = x
            }
        }

        // Only trust a dip that is genuinely a dip. A flush join leaves the profile flat, and
        // picking its lowest column would be reading noise.
        var sum = 0L
        for (x in from..to) sum += columnCounts[x]
        val mean = sum.toDouble() / (to - from + 1)
        return if (mean > 0 && bestCount < mean * SEAM_DEPTH) bestColumn else middle
    }
}
