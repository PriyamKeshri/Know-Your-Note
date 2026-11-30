package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.RectI
import com.noteadjudicator.testing.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Prototype: look for a join in the PIXELS, not in the binary mask.
 *
 * The segmenter finds pieces by thresholding distance-from-background and labelling what survives.
 * A butt joint under tape never separates that mask, so the evidence is discarded before anything
 * looks for it. A tear or a tape edge is usually still there in the luminance as a narrow ridge —
 * a line a little darker than the paper on either side of it — so this scans the image itself.
 *
 * For each orientation, a line is scored by how consistently the pixels along it sit darker than
 * their own flanks. A real join scores along its whole length; printed detail and the portrait
 * score in patches and average out.
 */
class RidgeDetectorProto {

    private class Lum(img: BufferedImage) {
        val w = img.width
        val h = img.height
        val v = FloatArray(w * h)
        init {
            for (y in 0 until h) for (x in 0 until w) {
                val c = img.getRGB(x, y)
                v[y * w + x] = 0.299f * ((c shr 16) and 255) +
                    0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
            }
        }
        fun at(x: Int, y: Int): Float =
            if (x < 0 || y < 0 || x >= w || y >= h) Float.NaN else v[y * w + x]
    }

    /** How much darker p is than the paper a short way either side of it, across the line. */
    private fun ridge(l: Lum, x: Int, y: Int, nx: Double, ny: Double, d: Int): Float {
        val a = l.at((x + nx * d).roundToInt(), (y + ny * d).roundToInt())
        val b = l.at((x - nx * d).roundToInt(), (y - ny * d).roundToInt())
        val c = l.at(x, y)
        if (a.isNaN() || b.isNaN() || c.isNaN()) return Float.NaN
        return (a + b) / 2f - c
    }

    private class Found(val angleDeg: Int, val rho: Int, val score: Double, val len: Int)

    /**
     * The note's interior, eroded away from its own outline.
     *
     * Without this the detector finds the note's edge against the mat every time — it is the
     * strongest ridge in any of these photographs by a wide margin, and it is the one line that
     * is never a join.
     */
    private class Interior(val on: BooleanArray, val w: Int, val h: Int,
                           val imgW: Int, val imgH: Int) {
        operator fun get(x: Int, y: Int): Boolean {
            val mx = x * w / imgW
            val my = y * h / imgH
            if (mx < 0 || my < 0 || mx >= w || my >= h) return false
            return on[my * w + mx]
        }
    }

    private fun interior(img: BufferedImage, erode: Int): Interior {
        val w = img.width; val h = img.height
        val px = IntArray(w * h); img.getRGB(0, 0, w, h, px, 0, w)
        val m = NoteSegmenter.measure(px, w, h, RectI(0, 0, w, h), Denominations.R500.areaCm2, true)
        val mask = m.maskArgb
        val mw = m.maskWidth; val mh = m.maskHeight
        if (mask == null || mw <= 0 || mh <= 0) {
            return Interior(BooleanArray(w * h) { true }, w, h, w, h)
        }
        var cur = BooleanArray(mw * mh) { (mask[it] ushr 24) != 0 }
        val steps = maxOf(1, erode * mw / w)
        repeat(steps) {
            val next = BooleanArray(mw * mh)
            for (y in 1 until mh - 1) for (x in 1 until mw - 1) {
                val i = y * mw + x
                next[i] = cur[i] && cur[i - 1] && cur[i + 1] && cur[i - mw] && cur[i + mw]
            }
            cur = next
        }
        return Interior(cur, mw, mh, w, h)
    }

    private fun scan(l: Lum, inside: Interior, flank: Int, minLen: Int): List<Found> {
        val cx = l.w / 2.0
        val cy = l.h / 2.0
        val out = ArrayList<Found>()
        for (deg in 0 until 180 step 3) {
            val th = Math.toRadians(deg.toDouble())
            val nx = cos(th); val ny = sin(th)          // normal to the line
            val dx = -sin(th); val dy = cos(th)         // along the line
            val span = hypot(l.w.toDouble(), l.h.toDouble()).toInt() / 2
            for (rho in -span..span) {
                val ox = cx + nx * rho
                val oy = cy + ny * rho
                var sum = 0.0; var n = 0; var scored = 0; var possible = 0
                var t = -span
                while (t <= span) {
                    val x = (ox + dx * t).roundToInt()
                    val y = (oy + dy * t).roundToInt()
                    t++
                    if (x < 0 || y < 0 || x >= l.w || y >= l.h) continue
                    if (!inside[x, y]) continue
                    possible++
                    val r = ridge(l, x, y, nx, ny, flank)
                    if (r.isNaN()) continue
                    scored++
                    sum += r; n++
                }
                // A join crosses the note. Length inside the note is the discriminator: without
                // it a line clipping a corner scores perfectly on twenty pixels, which is what
                // every false hit in the first two passes turned out to be.
                if (n < minLen) continue
                out.add(Found(deg, rho, sum / n, n))
            }
        }
        return out.sortedByDescending { it.score }
    }

    /** Keep only lines that are not near-duplicates of a better one. */
    private fun distinct(all: List<Found>, keep: Int): List<Found> {
        val out = ArrayList<Found>()
        for (f in all) {
            if (out.any { abs(it.angleDeg - f.angleDeg) < 12 && abs(it.rho - f.rho) < 40 }) continue
            out.add(f)
            if (out.size == keep) break
        }
        return out
    }

    private fun bestScore(name: String): Double {
        val img = ImageIO.read(javaClass.getResourceAsStream("/notes/$name")) ?: return 0.0
        val l = Lum(img)
        val erode = maxOf(3, (minOf(l.w, l.h) * 0.035).toInt())
        val minLen = (minOf(l.w, l.h) * 0.55).toInt()
        return distinct(scan(l, interior(img, erode), flank = 4, minLen = minLen), 1)
            .firstOrNull()?.score ?: 0.0
    }

    @Test
    fun `a joined note scores far above an intact one`() {
        val taped = bestScore("real_500_taped.png")
        val torn = bestScore("real_500_three_pieces.png")
        val intactA = bestScore("500_soiled_00.png")
        val intactB = bestScore("real_500_on_dark_mat.png")
        println("RIDGE taped=%.1f torn=%.1f intact=%.1f,%.1f".format(taped, torn, intactA, intactB))
        // Four notes is not a threshold, but the separation is wide enough to be worth pursuing:
        // both joined notes score several times the intact ones.
        assertTrue("taped note did not stand out", taped > 2 * maxOf(intactA, intactB))
        assertTrue("torn note did not stand out", torn > 2 * maxOf(intactA, intactB))
    }

    @Test fun writeVisualisations() {
        val outDir = File("/tmp/ridge"); outDir.mkdirs()
        for (name in listOf("real_500_taped.png", "real_500_three_pieces.png",
                            "500_soiled_00.png", "real_500_on_dark_mat.png")) {
            val img = ImageIO.read(javaClass.getResourceAsStream("/notes/$name")) ?: continue
            val l = Lum(img)
            val erode = maxOf(3, (minOf(l.w, l.h) * 0.035).toInt())
            val inside = interior(img, erode)
            val minLen = (minOf(l.w, l.h) * 0.55).toInt()
            val found = distinct(scan(l, inside, flank = 4, minLen = minLen), 3)
            println("RIDGE $name  ${l.w}x${l.h}")
            println("RIDGE    minLen=$minLen")
            found.forEach { println("RIDGE    angle=%3d rho=%5d score=%6.2f len=%4d".format(it.angleDeg, it.rho, it.score, it.len)) }

            val vis = BufferedImage(l.w, l.h, BufferedImage.TYPE_INT_RGB)
            vis.graphics.drawImage(img, 0, 0, null)
            val g = vis.createGraphics()
            g.color = java.awt.Color(255, 0, 0)
            g.stroke = java.awt.BasicStroke(2f)
            for (f in found) {
                val th = Math.toRadians(f.angleDeg.toDouble())
                val ox = l.w / 2.0 + cos(th) * f.rho
                val oy = l.h / 2.0 + sin(th) * f.rho
                val dx = -sin(th); val dy = cos(th)
                val s = hypot(l.w.toDouble(), l.h.toDouble())
                g.drawLine((ox - dx * s).toInt(), (oy - dy * s).toInt(),
                           (ox + dx * s).toInt(), (oy + dy * s).toInt())
            }
            g.dispose()
            ImageIO.write(vis, "png", File(outDir, name))
        }
    }
}
