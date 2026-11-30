package com.noteadjudicator.vision

import kotlin.math.roundToInt

data class RectI(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val areaPx: Int get() = width * height

    fun clampTo(w: Int, h: Int) = RectI(
        left = left.coerceIn(0, w),
        top = top.coerceIn(0, h),
        right = right.coerceIn(0, w),
        bottom = bottom.coerceIn(0, h),
    )
}

/** A rectangle in normalised image coordinates, where (0,0) is top-left and (1,1) bottom-right. */
data class NormRect(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top

    fun toPixels(imageWidth: Int, imageHeight: Int) = RectI(
        left = (left * imageWidth).roundToInt(),
        top = (top * imageHeight).roundToInt(),
        right = (right * imageWidth).roundToInt(),
        bottom = (bottom * imageHeight).roundToInt(),
    ).clampTo(imageWidth, imageHeight)
}

/**
 * Placement of the adjudication frame.
 *
 * The frame *is* the scale. It is drawn at exactly the aspect ratio of the selected denomination
 * and is defined to represent that note's full published area, so the pixels-to-centimetres factor
 * follows from the frame itself and the camera never has to know its distance from the note. The
 * operator's job is to line the note's surviving straight edges and corners up with the frame; the
 * accuracy of the result is the accuracy of that alignment.
 */
object FrameGeometry {

    /**
     * Fraction of the image's width the frame spans before the cross-axis clamp.
     *
     * Was 0.92, which left barely a finger's width of viewfinder around the rectangle and made
     * getting a note inside it genuinely hard — three consecutive field captures overflowed, at
     * 0.137, 0.154 and 0.198 of the margin. The frame is the scale whatever size it is drawn at,
     * so the only cost of shrinking it is resolution, and at a 1440 px capture the note still
     * spans about 75 pixels per centimetre. Room to frame is worth far more than those pixels.
     */
    private const val FILL = 0.78

    /** Frame is never allowed to exceed this fraction of the image's height. */
    private const val MAX_CROSS = 0.80

    /**
     * @param imageAspect image width divided by image height, e.g. 0.75 for a 3:4 portrait frame.
     * @param noteAspect note length divided by note width, always greater than 1.
     * @param noteLandscape true when the note is laid down with its long side horizontal.
     */
    fun frame(imageAspect: Double, noteAspect: Double, noteLandscape: Boolean): NormRect {
        val a = if (noteLandscape) noteAspect else 1.0 / noteAspect
        var w = FILL
        var h = w * imageAspect / a
        if (h > MAX_CROSS) {
            val scale = MAX_CROSS / h
            w *= scale
            h *= scale
        }
        val left = (1.0 - w) / 2.0
        val top = (1.0 - h) / 2.0
        return NormRect(left, top, left + w, top + h)
    }
}

/** Otsu's threshold over a 256-bin histogram, plus a separability score in 0..1. */
internal fun otsu(histogram: IntArray): Pair<Int, Double> {
    var total = 0L
    var sum = 0.0
    for (i in histogram.indices) {
        total += histogram[i]
        sum += i.toDouble() * histogram[i]
    }
    if (total == 0L) return 0 to 0.0

    val mean = sum / total
    var totalVariance = 0.0
    for (i in histogram.indices) {
        val d = i - mean
        totalVariance += d * d * histogram[i]
    }
    totalVariance /= total

    var weightBackground = 0L
    var sumBackground = 0.0
    var best = 0
    var bestVariance = 0.0

    for (t in 0 until 256) {
        weightBackground += histogram[t]
        if (weightBackground == 0L) continue
        val weightForeground = total - weightBackground
        if (weightForeground == 0L) break
        sumBackground += t.toDouble() * histogram[t]
        val meanBackground = sumBackground / weightBackground
        val meanForeground = (sum - sumBackground) / weightForeground
        val delta = meanBackground - meanForeground
        val between = weightBackground.toDouble() * weightForeground.toDouble() * delta * delta /
            (total.toDouble() * total.toDouble())
        if (between > bestVariance) {
            bestVariance = between
            best = t
        }
    }
    val separability = if (totalVariance > 0.0) (bestVariance / totalVariance).coerceIn(0.0, 1.0) else 0.0
    return best to separability
}

/** Median of a 256-bin histogram. */
internal fun medianOf(histogram: IntArray): Int {
    var total = 0L
    for (c in histogram) total += c
    if (total == 0L) return 0
    val target = total / 2
    var running = 0L
    for (i in histogram.indices) {
        running += histogram[i]
        if (running >= target) return i
    }
    return 255
}

/** Value below which [fraction] of the histogram's mass lies, e.g. 0.99 for the 99th percentile. */
internal fun percentileOf(histogram: IntArray, fraction: Double): Int {
    var total = 0L
    for (c in histogram) total += c
    if (total == 0L) return 0
    val target = (total * fraction).toLong().coerceAtLeast(1L)
    var running = 0L
    for (i in histogram.indices) {
        running += histogram[i]
        if (running >= target) return i
    }
    return 255
}
