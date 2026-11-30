package com.noteadjudicator.vision

import kotlin.math.max
import kotlin.math.min

/**
 * A binary image. Deliberately free of any Android dependency so the whole measurement pipeline
 * can be unit tested on the JVM.
 */
class PixelMask(val width: Int, val height: Int) {

    val data = BooleanArray(width * height)

    operator fun get(x: Int, y: Int): Boolean = data[y * width + x]

    operator fun set(x: Int, y: Int, value: Boolean) {
        data[y * width + x] = value
    }

    fun copyOf(): PixelMask {
        val out = PixelMask(width, height)
        data.copyInto(out.data)
        return out
    }

    /** Square-kernel dilation of radius [r], done as two separable passes. */
    fun dilate(r: Int): PixelMask = morph(r, dilate = true)

    /** Square-kernel erosion of radius [r], done as two separable passes. */
    fun erode(r: Int): PixelMask = morph(r, dilate = false)

    /** Erode then dilate: removes specks smaller than the kernel. */
    fun open(r: Int): PixelMask = erode(r).dilate(r)

    /** Dilate then erode: closes pinholes and hairline gaps smaller than the kernel. */
    fun close(r: Int): PixelMask = dilate(r).erode(r)

    private fun morph(r: Int, dilate: Boolean): PixelMask {
        if (r <= 0) return copyOf()
        val horizontal = PixelMask(width, height)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var acc = !dilate
                val from = max(0, x - r)
                val to = min(width - 1, x + r)
                for (k in from..to) {
                    val v = data[row + k]
                    if (dilate) {
                        if (v) { acc = true; break }
                    } else {
                        if (!v) { acc = false; break }
                    }
                }
                horizontal.data[row + x] = acc
            }
        }
        val out = PixelMask(width, height)
        for (y in 0 until height) {
            val from = max(0, y - r)
            val to = min(height - 1, y + r)
            for (x in 0 until width) {
                var acc = !dilate
                for (k in from..to) {
                    val v = horizontal.data[k * width + x]
                    if (dilate) {
                        if (v) { acc = true; break }
                    } else {
                        if (!v) { acc = false; break }
                    }
                }
                out.data[y * width + x] = acc
            }
        }
        return out
    }
}

data class Component(
    val label: Int,
    val area: Int,
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
) {
    fun touchesBorder(width: Int, height: Int): Boolean =
        minX == 0 || minY == 0 || maxX == width - 1 || maxY == height - 1
}

class LabelMap(
    val width: Int,
    val height: Int,
    /** 0 means "not part of any component"; components are labelled from 1. */
    val labels: IntArray,
    val components: List<Component>,
) {
    val largest: Component? get() = components.maxByOrNull { it.area }
}

/**
 * 8-connected labelling of the pixels where [value] holds. Iterative flood fill with an explicit
 * stack; a recursive version blows the JVM stack on a full-frame note.
 */
fun PixelMask.connectedComponents(value: Boolean = true): LabelMap {
    val labels = IntArray(width * height)
    val components = ArrayList<Component>()
    val stack = IntArray(width * height)
    var nextLabel = 0

    for (start in data.indices) {
        if (data[start] != value || labels[start] != 0) continue
        nextLabel++
        var sp = 0
        stack[sp++] = start
        labels[start] = nextLabel

        var area = 0
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE

        while (sp > 0) {
            val idx = stack[--sp]
            val x = idx % width
            val y = idx / width
            area++
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y

            var dy = -1
            while (dy <= 1) {
                val ny = y + dy
                if (ny in 0 until height) {
                    var dx = -1
                    while (dx <= 1) {
                        val nx = x + dx
                        if ((dx != 0 || dy != 0) && nx in 0 until width) {
                            val nIdx = ny * width + nx
                            if (data[nIdx] == value && labels[nIdx] == 0) {
                                labels[nIdx] = nextLabel
                                stack[sp++] = nIdx
                            }
                        }
                        dx++
                    }
                }
                dy++
            }
        }
        components.add(Component(nextLabel, area, minX, minY, maxX, maxY))
    }
    return LabelMap(width, height, labels, components)
}

/**
 * Fills enclosed background regions smaller than [maxHolePx].
 *
 * Genuine holes in a note are *missing paper* and must stay excluded from the measured area, so
 * only speckle-sized gaps left by thresholding are filled. Regions touching the frame edge are
 * never filled — those are the background around the note.
 */
fun PixelMask.fillSmallHoles(maxHolePx: Int): PixelMask {
    val background = connectedComponents(value = false)
    val fillable = HashSet<Int>()
    for (component in background.components) {
        if (component.area > maxHolePx) continue
        if (component.touchesBorder(width, height)) continue
        fillable.add(component.label)
    }
    val out = copyOf()
    if (fillable.isEmpty()) return out
    for (i in background.labels.indices) {
        if (background.labels[i] in fillable) out.data[i] = true
    }
    return out
}
