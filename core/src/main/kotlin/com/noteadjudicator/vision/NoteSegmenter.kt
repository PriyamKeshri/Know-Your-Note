package com.noteadjudicator.vision

import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * There is deliberately no quality for a bent or curled edge, and it is not an oversight.
 *
 * A curl foreshortens the note, so the projected area comes in short and the claimant is underpaid
 * — the opposite direction to the touching-pieces failure, and just as silent. Two physically
 * motivated detectors were built and both failed on real captures:
 *
 * Boundary shape. A curl should leave a smooth edge and a tear a ragged one. On a real photograph
 * the mask's boundary is ragged from imaging noise alone: 13.9% roughness on an ordinary capture
 * against 0.0% on a synthetic straight cut. The noise is larger than the effect.
 *
 * Luminance ramp. Paper turning away from the light darkens over a band, where torn paper stays
 * flat to the edge. But a banknote's own printed border produces the same ramp: intact notes score
 * 49% to 67%, and a synthesised curl scored 49.5% against an intact note's 49.3%.
 *
 * What saves the payout is that a few per cent only changes the outcome near a statutory
 * threshold, and a reading near a threshold is already reported as unsafe to act on. That message
 * names flattening the note, because it is the one cause the operator can fix on the spot.
 */
enum class Quality {
    OK,

    /** Almost nothing inside the frame differs from the surrounding surface. */
    NO_NOTE_DETECTED,

    /** The note spills past the frame, so the frame is not the scale it claims to be. */
    FRAME_OVERFILLED,

    /** Note and surface are too close in colour for a trustworthy edge. Use a darker mat. */
    LOW_CONTRAST,

    /**
     * The surface behind the note is nearly as pale as banknote paper.
     *
     * This is not the same as [LOW_CONTRAST], and it is why that gate never caught it. Contrast is
     * measured over what was *detected*, and on a white desk what gets detected is the note's
     * printed areas — which contrast strongly. The note's own unprinted paper is dropped along
     * with the desk, so the reading comes in short and the claim is underpaid, while the contrast
     * figure reads healthy. On five real captures on a white desk the mask filled 38% to 56% of
     * its own bounding box, against 68% to 100% on a dark mat, and contrast read 73 to 80 against
     * a threshold of 30.
     */
    SURFACE_TOO_PALE,

    /**
     * The measured area moves too much when the threshold is nudged, so the note's edge is not
     * crisply separable — typically a hard shadow falling across a pale surface.
     */
    UNSTABLE_EDGE,
}

data class Piece(val areaPx: Int, val areaCm2: Double)

/** A rectangular crop of the frame contents, kept around for the denomination classifier. */
class NoteCrop(val argb: IntArray, val width: Int, val height: Int)

class Measurement(
    /** Area of the single largest undivided piece. This is the number the RBI rules act on. */
    val largestPieceCm2: Double,
    val largestPieceFraction: Double,
    /** Every piece above the speckle threshold, largest first. */
    val pieces: List<Piece>,
    val quality: Quality,
    /** Mean colour distance of the detected note from the surface, 0..255. */
    val contrast: Double,
    /** Otsu separability, 0..1. Diagnostic only: it is undefined for a uniformly filled frame. */
    val separability: Double,
    /** Fraction of the margin just outside the frame that also looks like note. */
    val overflow: Double,
    /** Share of the sampled surface that does not match the fitted surface model. */
    val surfaceOutliers: Double,
    /** How far the measured area moves when the threshold is nudged ±25%. Lower is better. */
    val sensitivity: Double,
    /** The measured area at the two nudged thresholds: how uncertain this reading is, in cm². */
    val areaLowCm2: Double,
    val areaHighCm2: Double,
    /**
     * The same band, but for every piece rather than only the largest, index-aligned with
     * [pieces]. A mismatched note is adjudicated as two separate notes, so the second piece needs
     * an uncertainty of its own; without one it would be reported as certain for free.
     *
     * Pieces are matched across thresholds by size rank, not identity. For the two well-separated
     * halves this is written for that is sound; for a shower of fragments it is approximate, which
     * is why a piece that vanishes at one threshold widens its band to zero rather than keeping a
     * neighbour's.
     */
    val pieceAreaLowCm2: List<Double> = emptyList(),
    val pieceAreaHighCm2: List<Double> = emptyList(),
    /** The distance thresholds actually used, for the audit trail. */
    val threshold: Int,
    val lowThreshold: Int,
    /** Mean hue in degrees (circular mean, saturation-weighted) of the largest piece. */
    val meanHue: Float,
    val meanSaturation: Float,
    val meanValue: Float,
    /**
     * Note pixels per column of the largest piece, across the width of the frame.
     *
     * A mismatched note arrives with its two halves already joined — that is what makes it a
     * mismatched note — so the segmenter correctly sees one continuous sheet and there is nothing
     * to separate. The operator can see the seam; the app cannot. These counts let a seam chosen
     * on screen be turned into two areas instantly, without re-running the measurement on every
     * drag.
     */
    val columnCounts: IntArray = IntArray(0),
    /** Frame-sized visualisation: largest piece green, other pieces amber, background clear. */
    val maskArgb: IntArray?,
    val maskWidth: Int,
    val maskHeight: Int,
    /**
     * Which locator produced the mask, and why a preferred one did not.
     *
     * Without this a record cannot say whether the model ran. A capture measured by the colour
     * threshold and one measured by a learned model produce identical-looking reports, and the first
     * question about any bad figure is which of the two it was.
     */
    val locatorUsed: String = "colour-distance",
    val locatorDeclined: String? = null,
) {
    val pieceCount: Int get() = pieces.size
    val totalDetectedCm2: Double get() = pieces.sumOf { it.areaCm2 }
    val fragmented: Boolean get() = pieces.size > 1

    /** True when the reading should not be acted on without a second look. */
    val reliable: Boolean get() = quality == Quality.OK
}

/**
 * Measures how much of a note lies inside the adjudication frame.
 *
 * The approach is deliberately classical rather than learned: model the surface colour from the
 * image outside the frame, threshold the colour distance inside the frame, clean up with a
 * morphological open/close, then take the largest 8-connected component. The frame's known real
 * area converts pixels to square centimetres.
 *
 * The surface is modelled as a *plane* per channel rather than a single colour. A phone casting a
 * shadow across one side of a pale desk otherwise biases a global threshold badly: on a synthetic
 * bench of that case, a constant background under-measured a 59.4 cm² piece by 18.9 cm², enough to
 * move a note across a statutory boundary, while the plane fit brought the same case back to
 * within 7 cm² and the moderate ones to within 0.1 cm².
 */
/*
 * OPENCV WAS MEASURED HERE AND DID NOT EARN ITS PLACE. 24 September 2026.
 *
 * The failure that prompted it: under the app's own framing this segmenter fragments
 * real_500_taped.png — a note in three pieces — into five. Five OpenCV strategies were built
 * against the same fixtures, at the same framing, counting pieces the same way:
 *
 *   fixture                       truth  classic  otsu+cl  adapt31  watershed  grabcut
 *   real_500_taped.png                3        5        2        1          1        1
 *   real_500_three_pieces.png         3        3        1        2          1        0
 *   500_soiled_00.png                 1        1        2        1          1        0
 *   real_500_on_dark_mat.png          1        1        1        7          1        1
 *   real_500_damaged.png              1        2        1        1          2        1
 *   500_hole_62.png                   1        2        2        3          2        1
 *   correct out of 6:                          3        2        2          2        3
 *
 * Not one of them got the taped note to three. Three specific results worth keeping:
 *
 *  - Adaptive thresholding, the obvious candidate, is the worst on real notes: it scored an
 *    intact note on a dark mat as seven pieces. A locally adaptive threshold is built to find
 *    local contrast and a banknote is made of local contrast, so it carves the printing — the
 *    failure reclaimDarkPrint exists to undo.
 *  - Watershed, the standard tool for touching objects, merged both three-piece notes into one.
 *    It splits objects joined by a narrow isthmus; taped pieces meet along a whole edge, so the
 *    distance transform has no valley to find. Right tool, wrong geometry.
 *  - GrabCut ties this code at 3/6 and is the best on intact notes, but returned zero pieces
 *    twice — it segmented an entire note away as background. A method that sometimes decides
 *    there is no note is not one to put under a payout.
 *
 * The conclusion is not that OpenCV is bad. It is that none of these methods knows what a
 * banknote looks like, and the fragmentation is not a thresholding artefact a better threshold
 * fixes. That distinction is what a learned mask is for; see com.noteadjudicator.ml.NoteLocator.
 *
 * Do not add OpenCV to this project without a measurement that beats these numbers.
 */
object NoteSegmenter {

    /** Width of the margin just outside the frame, as a fraction of the frame's short side. */
    private const val MARGIN_FRACTION = 0.08

    private const val MIN_PIECE_FRACTION = 0.005
    private const val MAX_HOLE_FRACTION = 0.004
    private const val MIN_ABSOLUTE_THRESHOLD = 18
    /**
     * Below this share of the note, whatever is in the frame is not reported as a measurement.
     *
     * The app is a measuring instrument, not a note detector: it measures what lies inside the
     * rectangle and cannot tell a banknote from anything else the same size. That is the design,
     * and the operator placing the note is what makes it sound. But a blob covering two per cent
     * of a note is not a note by any reading, and reporting one as "the largest undivided piece"
     * dressed a photograph of a room in the language of an adjudication.
     *
     * Ten per cent is chosen against the fixtures rather than by feel: the smallest largest-piece
     * any real note in the suite produces is 27.5%, so nothing genuine comes near it. Nothing is
     * lost by refusing below it either, because a fragment under ten per cent is refused under
     * both tables anyway — rule 8(2) needs 40% for even half value, rule 8(1) needs more than 50%.
     * A reading below this floor can change no payout; it can only mislead.
     *
     * This does not make the app able to recognise a banknote. A large object in the frame is
     * still measured as if it were one.
     */
    private const val NO_NOTE_FRACTION = 0.10

    /**
     * Above this share of the margin looking like note, the note is spilling out of the frame.
     *
     * Set from measurement, not taste. Across the fixture set a correctly aligned note puts
     * 0.000–0.028 of the margin over the line; notes framed to fill the viewfinder put
     * 0.139–1.000. This sits between them with about a fivefold margin on each side. The previous
     * value of 0.25 was above the whole bad range and caught none of it.
     */
    private const val OVERFLOW_FRACTION = 0.08

    /** Mean note-to-surface colour distance below which the edge is not to be trusted. */
    private const val MIN_CONTRAST = 30.0

    /**
     * Mean luminance of the margin, above which the surface is too pale to separate a banknote's
     * unprinted paper from. Banknote paper is pale by design, so the mat has to be well away from
     * it. Measured, not guessed: every fixture shot on a dark mat sits between 21 and 50, and
     * every capture on a white desk between 160 and 216. Nothing observed lands in between.
     */
    private const val MAX_SURFACE_LUMINANCE = 130.0

    /** Share of the frame's border that must be note before the note counts as spilling out. */
    private const val BORDER_SPILL = 0.20

    /**
     * Only a reading this unstable is unusable outright. Milder uncertainty is not suppressed but
     * handed to the rules engine, which can tell whether it is wide enough to change the verdict —
     * a two-tone note can be several cm² uncertain and still be unambiguously half value.
     */
    private const val MAX_SENSITIVITY = 0.25

    /**
     * An enclosed region may be reclaimed as dark printing rather than missing paper if it is no
     * larger than this share of the note. Deliberately modest: reclaiming area is the direction
     * that pays out money which is not owed, so the amount any one region can recover is capped
     * even when it passes the colour test.
     */
    private const val INK_FILL_MAX_FRACTION = 0.06

    /**
     * How far above the surface's own noise an enclosed region must sit before it is treated as
     * printing rather than a hole. A hole shows the table through it, so its pixels land
     * essentially on the surface model; the dark intaglio block, bleed lines and deep maroon text
     * on a ₹200 are darker than the paper around them but nothing like the table.
     */
    private const val INK_FLOOR_MULTIPLE = 2.2

    /**
     * Radius the thinness test erodes an enclosed region by, and the share of it that must survive
     * for the region to count as a blob rather than a stroke.
     *
     * Colour alone cannot rescue printing that is as dark as the surface — a ₹100's "RESERVE" and
     * its "100" numeral are near black on a near black background. Shape can: letterforms and
     * numerals are thin strokes that erode away almost entirely, while a hole in a note is a blob
     * that survives. A slit-shaped tear would be reclaimed wrongly by this, but a slit removes
     * almost no area, so the error it can introduce is a fraction of a square centimetre.
     */
    private const val THIN_ERODE_RADIUS = 2
    private const val THIN_SURVIVAL = 0.18


    /** Fraction of the picture's width and height treated as its outer border. */
    private const val BORDER_BAND = 0.14

    /** Roughly how many surface pixels to sample when fitting the background plane. */
    private const val BACKGROUND_SAMPLE_TARGET = 20_000

    /**
     * Share of the frame that must look like bare surface before Otsu's threshold is trusted.
     * Below this the frame holds no background to separate the note from, and Otsu would split
     * the note's own printing instead.
     */
    private const val BACKGROUND_PRESENCE = 0.02

    /**
     * Percentile of surface residual used to set the noise floor, with a margin on top.
     *
     * Taken from the body of the distribution rather than its tail. A note that overruns the frame
     * also overruns the region the surface is sampled from, and even a modest 12% of note pixels in
     * those samples is enough to drag a 95th percentile up into the note's own colour. The floor
     * then rises, the note's paler regions fall below it, and a whole ₹200 note reads as 59 cm² of
     * 96. A 75th percentile with a wider margin spans the same clean surfaces while tolerating
     * roughly a quarter of the samples being contaminated.
     */
    private const val NOISE_PERCENTILE = 0.75
    private const val NOISE_MARGIN = 3.0

    /** However rough the surface looks, never demand more separation than this to see a note. */
    private const val MAX_NOISE_FLOOR = 60

    /**
     * Hysteresis: a pixel only half as far from the surface as the main threshold still counts as
     * note, but only where it joins onto something that cleared the main threshold outright.
     *
     * Worn notes carry both kinds of evidence at once — a ₹500's printed half stands 127 clear of
     * a pale desk while its watermark panel manages 28 — and a single threshold has to either lose
     * the pale half or start admitting desk. The weak region is physically continuous with the
     * strong one, so connectivity is what separates it from noise. The low bound never drops below
     * the surface noise floor, because over-measuring is the dangerous direction here: it pays out
     * money that is not owed.
     */
    private const val HYSTERESIS_RATIO = 0.5

    private const val MAX_MASK_WIDTH = 480

    fun crop(argb: IntArray, imageWidth: Int, imageHeight: Int, frame: RectI): NoteCrop {
        val f = frame.clampTo(imageWidth, imageHeight)
        val out = IntArray(f.width * f.height)
        for (y in 0 until f.height) {
            val src = (f.top + y) * imageWidth + f.left
            argb.copyInto(out, y * f.width, src, src + f.width)
        }
        return NoteCrop(out, f.width, f.height)
    }

    fun measure(
        argb: IntArray,
        imageWidth: Int,
        imageHeight: Int,
        frame: RectI,
        noteAreaCm2: Double,
        buildMask: Boolean = false,
        /**
         * Optional learned replacement for the colour-distance mask.
         *
         * Only the mask changes. Piece labelling, the largest undivided piece, the conversion to
         * square centimetres against the scale rectangle, the ladder and the payout are the same
         * arithmetic over the same code either way — which is what makes a model safe to put here
         * at all. A locator that declines, or is absent, leaves this function exactly as it was.
         */
        locator: com.noteadjudicator.ml.NoteLocator? = null,
    ): Measurement {
        val f = frame.clampTo(imageWidth, imageHeight)
        if (f.width < 16 || f.height < 16) return empty(Quality.NO_NOTE_DETECTED)

        val margin = max(3, (min(f.width, f.height) * MARGIN_FRACTION).roundToInt())
        val outer = RectI(f.left - margin, f.top - margin, f.right + margin, f.bottom + margin)
            .clampTo(imageWidth, imageHeight)
        val background = estimateBackground(argb, imageWidth, imageHeight, f, outer)

        val fw = f.width
        val fh = f.height
        val distance = IntArray(fw * fh)
        val histogram = IntArray(256)

        for (y in 0 until fh) {
            val src = (f.top + y) * imageWidth + f.left
            val dst = y * fw
            val imageY = f.top + y
            for (x in 0 until fw) {
                val d = background.distance(argb[src + x], f.left + x, imageY)
                distance[dst + x] = d
                histogram[d]++
            }
        }

        val (otsuThreshold, separability) = otsu(histogram)

        // Otsu looks for a valley between two classes, which only exists when the frame actually
        // contains bare surface as well as note. A soiled but intact note fills the frame edge to
        // edge, and Otsu then happily splits the note's own watermark panel from its ink and
        // reports half a note. So the floor comes from the surface's own variability — anything
        // farther from the fitted plane than real surface pixels get is note — and Otsu is only
        // consulted when there is visible background for it to find.
        val noiseFloor = max(MIN_ABSOLUTE_THRESHOLD, background.noiseFloor)
        var atOrBelowFloor = 0
        for (d in distance) if (d <= noiseFloor) atOrBelowFloor++
        val backgroundVisible = atOrBelowFloor / (fw.toDouble() * fh) >= BACKGROUND_PRESENCE
        val threshold = if (backgroundVisible) max(otsuThreshold, noiseFloor) else noiseFloor

        val radius = max(1, min(fw, fh) / 120)
        val lowThreshold = max(noiseFloor, (threshold * HYSTERESIS_RATIO).roundToInt())
        var mask = hysteresis(distance, fw, fh, high = threshold, low = lowThreshold)

        mask = mask.open(radius).close(radius)
        mask = mask.fillSmallHoles((MAX_HOLE_FRACTION * fw * fh).roundToInt())

        val framePx = (fw.toLong() * fh.toLong()).toDouble()
        mask = reclaimDarkPrint(mask, distance, noiseFloor, framePx)

        // A learned mask is taken as given. The open/close, the hole fill and the dark-print
        // reclaim above all exist to repair artefacts of thresholding a colour — a hole punched
        // where the ink was as dark as the table, an edge frayed by noise. A model that was
        // trained on labelled paper has no such artefacts to repair, and running the repairs over
        // it anyway would quietly put colour reasoning back into a decision that was meant to
        // stop using it.
        val attempt = locator?.locate(argb, imageWidth, imageHeight, f)
        val located = attempt as? com.noteadjudicator.ml.NoteLocator.Result.Located
        var locatorUsed = "colour-distance"
        var locatorDeclined: String? =
            (attempt as? com.noteadjudicator.ml.NoteLocator.Result.Declined)?.why
        if (located != null && located.mask.width == fw && located.mask.height == fh) {
            mask = located.mask
            locatorUsed = locator?.name ?: "unknown"
        } else if (located != null) {
            locatorDeclined = "mask was ${located.mask.width}x${located.mask.height}, " +
                "frame is ${fw}x$fh"
        }

        val labels = mask.connectedComponents()
        val minPiecePx = (MIN_PIECE_FRACTION * framePx).roundToInt()
        val kept = labels.components.filter { it.area >= minPiecePx }.sortedByDescending { it.area }

        val pieces = kept.map { Piece(it.area, it.area / framePx * noteAreaCm2) }
        val largest = kept.firstOrNull()
        val largestFraction = (largest?.area ?: 0) / framePx

        // Mean distance over the pixels called "note". For an intact note this is the note's own
        // colour separation from the surface, which is what "contrast" should mean here; the Otsu
        // separability is undefined when the frame contains only one class.
        var contrastSum = 0.0
        var contrastCount = 0
        for (i in distance.indices) {
            if (mask.data[i]) {
                contrastSum += distance[i]
                contrastCount++
            }
        }
        val contrast = if (contrastCount > 0) contrastSum / contrastCount else 0.0

        // How far the *answer* moves if the threshold is nudged either way. Counting every pixel
        // that changes sides is the wrong question: a worn note is legitimately two-tone, and a
        // pale watermark panel flickering in and out of a count says nothing about whether the
        // note's outline is crisp. What matters is whether the measured area holds still, so the
        // measurement is simply run again at ±25% and the largest piece compared.
        // The band must be produced the same way the figure it brackets was, or it describes a
        // different quantity. For a learned mask that means the model's own looser and tighter
        // decision boundaries, not a colour threshold nudged either way — the learned mask does
        // not move when a colour threshold moves, so a colour band around it would report a
        // stability the measurement does not have.
        val loosePieces = located?.maskLoose?.let { pieceFractionsOf(it, framePx) }
            ?: pieceFractionsAt(distance, fw, fh, (threshold * 0.75).roundToInt(), noiseFloor, radius, framePx)
        val tightPieces = located?.maskTight?.let { pieceFractionsOf(it, framePx) }
            ?: pieceFractionsAt(distance, fw, fh, (threshold * 1.25).roundToInt(), noiseFloor, radius, framePx)
        val looseFraction = loosePieces.firstOrNull() ?: 0.0
        val tightFraction = tightPieces.firstOrNull() ?: 0.0
        val sensitivity = abs(looseFraction - tightFraction)
        val areaLowCm2 = min(looseFraction, tightFraction) * noteAreaCm2
        val areaHighCm2 = max(looseFraction, tightFraction) * noteAreaCm2

        // A piece absent at one of the nudged thresholds counts as zero there, so its band opens
        // all the way down rather than borrowing the area of whatever piece took its rank.
        val pieceAreaLowCm2 = pieces.indices.map { i ->
            min(loosePieces.getOrElse(i) { 0.0 }, tightPieces.getOrElse(i) { 0.0 }) * noteAreaCm2
        }
        val pieceAreaHighCm2 = pieces.indices.map { i ->
            max(loosePieces.getOrElse(i) { 0.0 }, tightPieces.getOrElse(i) { 0.0 }) * noteAreaCm2
        }

        val columnCounts = IntArray(fw)
        if (largest != null) {
            for (y in 0 until fh) {
                val row = y * fw
                for (x in 0 until fw) {
                    if (labels.labels[row + x] == largest.label) columnCounts[x]++
                }
            }
        }

        val overflow = marginOverflow(argb, imageWidth, f, outer, background, threshold)
        val surfaceLuminance = marginLuminance(argb, imageWidth, f, outer)
        // What share of the frame's own border is note. An overflowing note has to cross that
        // border to get out; a note lying well inside it cannot. So when the margin reads as note
        // while the border is clear, the margin is surface, not spill.
        val borderNote = borderCoverage(mask)


        val quality = when {
            largest == null || largestFraction < NO_NOTE_FRACTION -> Quality.NO_NOTE_DETECTED
            // Overflow is checked first, and must be: the surface is read from the margin around
            // the frame, so a note spilling into that margin makes the margin measure the note
            // rather than the desk. Only once the note is inside the frame does the margin mean
            // what the check below assumes it means.
            // A pale surface reads as note in the margin, so it raises the overflow figure and
            // would otherwise be reported as a framing fault forever — the one reading the
            // operator cannot act on, because moving back does not make the desk darker. The
            // border tells them apart: a note that has spilled past the frame must cross the
            // frame's own edge, and a note lying inside it cannot.
            surfaceLuminance > MAX_SURFACE_LUMINANCE && borderNote < BORDER_SPILL ->
                Quality.SURFACE_TOO_PALE
            overflow > OVERFLOW_FRACTION -> Quality.FRAME_OVERFILLED
            surfaceLuminance > MAX_SURFACE_LUMINANCE -> Quality.SURFACE_TOO_PALE
            contrast < MIN_CONTRAST -> Quality.LOW_CONTRAST
            sensitivity > MAX_SENSITIVITY -> Quality.UNSTABLE_EDGE
            else -> Quality.OK
        }

        val colour = if (largest != null) {
            meanColourOf(argb, imageWidth, f, labels, largest.label)
        } else {
            MeanColour(0f, 0f, 0f)
        }

        val visual = if (buildMask && largest != null) {
            buildMaskVisualisation(labels, largest.label, kept.map { it.label }.toSet(), fw, fh)
        } else {
            null
        }

        return Measurement(
            largestPieceCm2 = largestFraction * noteAreaCm2,
            largestPieceFraction = largestFraction,
            pieces = pieces,
            quality = quality,
            contrast = contrast,
            separability = separability,
            overflow = overflow,
            surfaceOutliers = background.outlierFraction,
            locatorUsed = locatorUsed,
            locatorDeclined = locatorDeclined,
            sensitivity = sensitivity,
            areaLowCm2 = areaLowCm2,
            areaHighCm2 = areaHighCm2,
            pieceAreaLowCm2 = pieceAreaLowCm2,
            pieceAreaHighCm2 = pieceAreaHighCm2,
            columnCounts = columnCounts,
            threshold = threshold,
            lowThreshold = lowThreshold,
            meanHue = colour.hue,
            meanSaturation = colour.saturation,
            meanValue = colour.value,
            maskArgb = visual?.argb,
            maskWidth = visual?.width ?: 0,
            maskHeight = visual?.height ?: 0,
        )
    }

    /**
     * Re-runs the mask build at a different threshold and returns just the largest piece's share
     * of the frame. Used to ask how stable the answer is, so it deliberately repeats the same
     * hysteresis and morphology the real measurement uses.
     */
    /**
     * Hysteresis thresholding: keep every connected region that reaches [high] anywhere, down to
     * its [low] extent. A single weak edge is not a note, but a weak edge attached to a strong one
     * is the faint side of the same piece of paper.
     *
     * Written once and called from both the measurement and the uncertainty band. They must
     * threshold identically — if they drift apart the band stops bracketing its own measurement,
     * which is the sort of disagreement no test would notice until a number looked wrong.
     */
    private fun hysteresis(distance: IntArray, fw: Int, fh: Int, high: Int, low: Int): PixelMask {
        val mask = PixelMask(fw, fh)
        if (low >= high) {
            for (i in distance.indices) mask.data[i] = distance[i] > high
            return mask
        }
        val weak = PixelMask(fw, fh)
        for (i in distance.indices) weak.data[i] = distance[i] > low
        val parts = weak.connectedComponents()
        // Indexed by label rather than held in a HashSet<Int>. The membership test below runs once
        // per pixel, and boxing an Int and hashing it a million times a frame costs more than the
        // pass it is part of. Label 0 is the background and is never seeded, exactly as before.
        val seeded = BooleanArray(parts.components.size + 1)
        for (i in distance.indices) {
            if (distance[i] > high) {
                val label = parts.labels[i]
                if (label != 0) seeded[label] = true
            }
        }
        for (i in distance.indices) mask.data[i] = seeded[parts.labels[i]]
        return mask
    }

    /** Piece fractions from a mask that is already the answer, with no repair applied. */
    private fun pieceFractionsOf(mask: PixelMask, framePx: Double): List<Double> =
        mask.connectedComponents().components
            .sortedByDescending { it.area }
            .map { it.area / framePx }

    private fun pieceFractionsAt(
        distance: IntArray,
        fw: Int,
        fh: Int,
        high: Int,
        noiseFloor: Int,
        radius: Int,
        framePx: Double,
    ): List<Double> {
        val cut = max(1, high)
        // Must clamp exactly as the real measurement does, or the band it produces does not
        // describe the same quantity and can fail to bracket its own measurement.
        val low = max(noiseFloor, (cut * HYSTERESIS_RATIO).roundToInt()).coerceAtMost(cut)
        var mask = hysteresis(distance, fw, fh, high = cut, low = low)
        mask = mask.open(radius).close(radius)
        // Must fill holes exactly as the real measurement does. Leaving this out made the band
        // describe a different quantity from the figure it was supposed to bracket: a real ₹200
        // measured 79.34 cm² and reported a band of 77.25–77.25, so a perfectly stable reading
        // was flagged as an uncertain verdict.
        mask = mask.fillSmallHoles((MAX_HOLE_FRACTION * fw * fh).roundToInt())
        mask = reclaimDarkPrint(mask, distance, noiseFloor, framePx)
        return mask.connectedComponents().components
            .sortedByDescending { it.area }
            .map { it.area / framePx }
    }

    /**
     * Reclaims enclosed regions that look like dark printing rather than absent paper.
     *
     * Only regions fully surrounded by note are considered — anything touching the frame edge is
     * the surface around the note and is left alone.
     */
    private fun reclaimDarkPrint(
        mask: PixelMask,
        distance: IntArray,
        noiseFloor: Int,
        framePx: Double,
    ): PixelMask {
        val enclosed = mask.connectedComponents(value = false)
        val maxArea = (INK_FILL_MAX_FRACTION * framePx).roundToInt()
        val inkFloor = INK_FLOOR_MULTIPLE * max(noiseFloor, MIN_ABSOLUTE_THRESHOLD)

        val candidates = enclosed.components.filter {
            it.area <= maxArea && !it.touchesBorder(mask.width, mask.height)
        }
        if (candidates.isEmpty()) return mask
        val candidateLabels = candidates.map { it.label }.toHashSet()

        // Thinness: erode the candidate regions and see which survive. Strokes vanish, blobs do not.
        val thinProbe = PixelMask(mask.width, mask.height)
        for (i in enclosed.labels.indices) {
            thinProbe.data[i] = enclosed.labels[i] in candidateLabels
        }
        val eroded = thinProbe.erode(THIN_ERODE_RADIUS)
        val survived = HashMap<Int, Int>()
        val distanceSum = HashMap<Int, Long>()
        for (i in enclosed.labels.indices) {
            val label = enclosed.labels[i]
            if (label !in candidateLabels) continue
            distanceSum[label] = (distanceSum[label] ?: 0L) + distance[i]
            if (eroded.data[i]) survived[label] = (survived[label] ?: 0) + 1
        }

        val reclaim = HashSet<Int>()
        for (component in candidates) {
            val meanDistance = (distanceSum[component.label] ?: 0L).toDouble() / component.area
            val survivingShare = (survived[component.label] ?: 0).toDouble() / component.area
            val clearlyNotTheSurface = meanDistance > inkFloor
            val strokeShaped = survivingShare < THIN_SURVIVAL
            if (clearlyNotTheSurface || strokeShaped) reclaim.add(component.label)
        }
        if (reclaim.isEmpty()) return mask

        val out = mask.copyOf()
        for (i in enclosed.labels.indices) {
            if (enclosed.labels[i] in reclaim) out.data[i] = true
        }
        return out
    }

    private fun empty(quality: Quality) = Measurement(
        largestPieceCm2 = 0.0,
        largestPieceFraction = 0.0,
        pieces = emptyList(),
        quality = quality,
        contrast = 0.0,
        separability = 0.0,
        overflow = 0.0,
        surfaceOutliers = 0.0,
        sensitivity = 0.0,
        areaLowCm2 = 0.0,
        areaHighCm2 = 0.0,
        threshold = 0,
        lowThreshold = 0,
        meanHue = 0f,
        meanSaturation = 0f,
        meanValue = 0f,
        maskArgb = null,
        maskWidth = 0,
        maskHeight = 0,
    )

    // ---------------------------------------------------------------- background

    /**
     * The surface colour as a function of position: each channel is `k0 + k1*dx + k2*dy`, where dx
     * and dy are offsets from [originX]/[originY]. A constant model is just the k0 terms.
     */
    private class BackgroundModel(
        private val coefficients: Array<DoubleArray>,
        private val originX: Int,
        private val originY: Int,
        /** How far real surface pixels stray from this model, as a high percentile of distance. */
        val noiseFloor: Int = 0,
        /**
         * Share of the sampled surface that does not look like the surface the model describes.
         * On a clean desk this is a few percent. When the note overruns the frame it also overruns
         * the sampling region, the samples become a mixture of cloth and paper, and this climbs —
         * which is the only reliable warning that the model has been fitted to the note itself.
         */
        val outlierFraction: Double = 0.0,
    ) {
        /**
         * How far a pixel sits from the modelled surface, as the larger of two readings.
         *
         * The first is a weighted RGB distance, which is what separates a note from a surface of a
         * different brightness. On its own it fails on the case that matters most in practice — a
         * pale, worn note lying on a pale desk — where it read only 22 on a real ₹500 against a
         * limit of 30, because the two are genuinely almost equally bright.
         *
         * The second compares only the *differences between* the channels, so it ignores how light
         * or dark the pixel is and responds purely to colour. Indian banknotes are strongly tinted
         * — lavender, yellow, stone-green — and desks and counters rarely are, so this is usually
         * the stronger cue. It is also blind to shadow by construction: a shadow scales all three
         * channels together and cancels out here, where the brightness reading would see an edge.
         */
        fun distance(pixel: Int, x: Int, y: Int): Int {
            val dx = (x - originX).toDouble()
            val dy = (y - originY).toDouble()
            val dr = ((pixel shr 16) and 0xFF) - channel(0, dx, dy)
            val dg = ((pixel shr 8) and 0xFF) - channel(1, dx, dy)
            val db = (pixel and 0xFF) - channel(2, dx, dy)

            // Weighted RGB distance; the /9 keeps the result inside 0..255.
            val brightness = sqrt((2.0 * dr * dr + 4.0 * dg * dg + 3.0 * db * db) / 9.0)

            val rg = dr - dg
            val gb = dg - db
            val br = db - dr
            val chroma = sqrt((rg * rg + gb * gb + br * br) / 2.0)

            return max(brightness, chroma).roundToInt().coerceIn(0, 255)
        }

        fun withResiduals(floor: Int, outliers: Double) =
            BackgroundModel(coefficients, originX, originY, floor, outliers)

        private fun channel(c: Int, dx: Double, dy: Double): Double {
            val k = coefficients[c]
            return (k[0] + k[1] * dx + k[2] * dy).coerceIn(0.0, 255.0)
        }

        companion object {
            fun constant(r: Int, g: Int, b: Int, noiseFloor: Int = 0) = BackgroundModel(
                arrayOf(
                    doubleArrayOf(r.toDouble(), 0.0, 0.0),
                    doubleArrayOf(g.toDouble(), 0.0, 0.0),
                    doubleArrayOf(b.toDouble(), 0.0, 0.0),
                ),
                0,
                0,
                noiseFloor,
            )
        }
    }

    private class Samples(
        val dx: DoubleArray,
        val dy: DoubleArray,
        val channels: Array<DoubleArray>,
        val count: Int,
        val medians: IntArray,
    )

    /**
     * Models the surface from the image *beyond* the margin.
     *
     * Sampling further out than the margin leaves the margin itself free to act as an independent
     * overflow detector: if the surface were modelled from the margin, a note spilling into it
     * would quietly redefine "surface" as the note's own colour.
     */
    private fun estimateBackground(
        argb: IntArray,
        imageWidth: Int,
        imageHeight: Int,
        frame: RectI,
        outer: RectI,
    ): BackgroundModel {
        val originX = (frame.left + frame.right) / 2
        val originY = (frame.top + frame.bottom) / 2

        var samples = collectSamples(argb, imageWidth, imageHeight, outer, originX, originY)
        if (samples.count < 500) {
            // The frame nearly fills the image: fall back to sampling right up to the frame edge.
            samples = collectSamples(argb, imageWidth, imageHeight, frame, originX, originY)
        }
        if (samples.count < 200) {
            val inner = innerBandMedian(argb, imageWidth, frame)
            return BackgroundModel.constant(inner[0], inner[1], inner[2])
        }

        val fitted = Array(3) { c ->
            fitPlane(samples.dx, samples.dy, samples.channels[c], samples.count)
        }
        val model = if (fitted.any { it == null }) {
            BackgroundModel.constant(samples.medians[0], samples.medians[1], samples.medians[2])
        } else {
            BackgroundModel(Array(3) { fitted[it]!! }, originX, originY)
        }

        // How far genuine surface pixels sit from the model, in the same units the note is
        // measured in. Grain, weave and print noise on the surface all land here.
        val residuals = IntArray(256)
        for (i in 0 until samples.count) {
            val pixel = (0xFF shl 24) or
                (samples.channels[0][i].toInt() shl 16) or
                (samples.channels[1][i].toInt() shl 8) or
                samples.channels[2][i].toInt()
            residuals[model.distance(pixel, originX + samples.dx[i].toInt(), originY + samples.dy[i].toInt())]++
        }
        val floor = (NOISE_MARGIN * percentileOf(residuals, NOISE_PERCENTILE)).roundToInt()
        val clamped = floor.coerceIn(0, MAX_NOISE_FLOOR)

        // Judge the samples against a fixed yardstick rather than the (possibly inflated) floor,
        // so a contaminated sample set cannot hide behind its own noise.
        val yardstick = max(MIN_ABSOLUTE_THRESHOLD, percentileOf(residuals, 0.5) * 3)
        var beyond = 0
        var total = 0
        for (d in residuals.indices) {
            total += residuals[d]
            if (d > yardstick) beyond += residuals[d]
        }
        val outliers = if (total == 0) 0.0 else beyond.toDouble() / total
        return model.withResiduals(clamped, outliers)
    }

    private fun collectSamples(
        argb: IntArray,
        imageWidth: Int,
        imageHeight: Int,
        exclude: RectI,
        originX: Int,
        originY: Int,
    ): Samples {
        val step = max(
            1,
            sqrt(imageWidth.toDouble() * imageHeight / BACKGROUND_SAMPLE_TARGET).roundToInt(),
        )
        val capacity = (imageWidth / step + 1) * (imageHeight / step + 1)
        val dx = DoubleArray(capacity)
        val dy = DoubleArray(capacity)
        val channels = Array(3) { DoubleArray(capacity) }
        val histograms = Array(3) { IntArray(256) }
        var n = 0

        // Sample the outer border of the picture rather than everything outside the frame. A note
        // lying on a table does not normally reach the edge of the photograph, so the border is the
        // part of the image most likely to be surface and least likely to be note. Sampling the
        // whole area outside the frame instead lets an oversized note dominate its own background
        // model, at which point the note stops standing out from it.
        val borderX = (imageWidth * BORDER_BAND).roundToInt()
        val borderY = (imageHeight * BORDER_BAND).roundToInt()

        var y = 0
        while (y < imageHeight) {
            val row = y * imageWidth
            val insideRows = y >= exclude.top && y < exclude.bottom
            val onHorizontalBand = y < borderY || y >= imageHeight - borderY
            var x = 0
            while (x < imageWidth) {
                val onBorder = onHorizontalBand || x < borderX || x >= imageWidth - borderX
                if (onBorder && !(insideRows && x >= exclude.left && x < exclude.right) && n < capacity) {
                    val p = argb[row + x]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    dx[n] = (x - originX).toDouble()
                    dy[n] = (y - originY).toDouble()
                    channels[0][n] = r.toDouble()
                    channels[1][n] = g.toDouble()
                    channels[2][n] = b.toDouble()
                    histograms[0][r]++
                    histograms[1][g]++
                    histograms[2][b]++
                    n++
                }
                x += step
            }
            y += step
        }
        return Samples(dx, dy, channels, n, IntArray(3) { medianOf(histograms[it]) })
    }

    private fun innerBandMedian(argb: IntArray, imageWidth: Int, frame: RectI): IntArray {
        val histograms = Array(3) { IntArray(256) }
        val band = max(2, min(frame.width, frame.height) / 40)
        for (y in frame.top until frame.bottom) {
            val row = y * imageWidth
            val edgeRow = y < frame.top + band || y >= frame.bottom - band
            for (x in frame.left until frame.right) {
                val edgeCol = x < frame.left + band || x >= frame.right - band
                if (!edgeRow && !edgeCol) continue
                val p = argb[row + x]
                histograms[0][(p shr 16) and 0xFF]++
                histograms[1][(p shr 8) and 0xFF]++
                histograms[2][p and 0xFF]++
            }
        }
        return IntArray(3) { medianOf(histograms[it]) }
    }

    /**
     * Least-squares fit of `v = k0 + k1*dx + k2*dy`, with one pass of outlier rejection so that a
     * stray object on the surface does not tilt the plane.
     */
    private fun fitPlane(dx: DoubleArray, dy: DoubleArray, v: DoubleArray, count: Int): DoubleArray? {
        if (count < 30) return null
        var keep = BooleanArray(count) { true }
        var kept = count
        var coefficients: DoubleArray? = null

        for (pass in 0 until 2) {
            var sx = 0.0
            var sy = 0.0
            var sxx = 0.0
            var syy = 0.0
            var sxy = 0.0
            var sv = 0.0
            var sxv = 0.0
            var syv = 0.0
            var n = 0.0
            for (i in 0 until count) {
                if (!keep[i]) continue
                val a = dx[i]
                val b = dy[i]
                val value = v[i]
                n += 1.0
                sx += a
                sy += b
                sxx += a * a
                syy += b * b
                sxy += a * b
                sv += value
                sxv += a * value
                syv += b * value
            }
            if (n < 30) return coefficients
            val matrix = arrayOf(
                doubleArrayOf(n, sx, sy),
                doubleArrayOf(sx, sxx, sxy),
                doubleArrayOf(sy, sxy, syy),
            )
            coefficients = solve3(matrix, doubleArrayOf(sv, sxv, syv)) ?: return null
            if (pass == 1) break

            var sumSquares = 0.0
            for (i in 0 until count) {
                if (!keep[i]) continue
                val predicted = coefficients[0] + coefficients[1] * dx[i] + coefficients[2] * dy[i]
                val residual = v[i] - predicted
                sumSquares += residual * residual
            }
            val sigma = sqrt(sumSquares / n)
            if (sigma < 1e-6) break

            val next = BooleanArray(count)
            var nextKept = 0
            for (i in 0 until count) {
                if (!keep[i]) continue
                val predicted = coefficients[0] + coefficients[1] * dx[i] + coefficients[2] * dy[i]
                if (abs(v[i] - predicted) <= 2.5 * sigma) {
                    next[i] = true
                    nextKept++
                }
            }
            if (nextKept < 30 || nextKept == kept) break
            keep = next
            kept = nextKept
        }
        return coefficients
    }

    private fun solve3(m: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        val det = det3(m)
        if (abs(det) < 1e-9) return null
        val out = DoubleArray(3)
        for (column in 0 until 3) {
            val substituted = Array(3) { r ->
                DoubleArray(3) { c -> if (c == column) rhs[r] else m[r][c] }
            }
            out[column] = det3(substituted) / det
        }
        return out
    }

    private fun det3(m: Array<DoubleArray>): Double =
        m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) -
            m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) +
            m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])

    /** Share of the margin ring that looks like note rather than surface. */
    /** Share of the frame's outermost ring of pixels that is note. */
    private fun borderCoverage(mask: PixelMask): Double {
        var n = 0
        var hit = 0
        for (x in 0 until mask.width) {
            for (y in intArrayOf(0, mask.height - 1)) { n++; if (mask[x, y]) hit++ }
        }
        for (y in 0 until mask.height) {
            for (x in intArrayOf(0, mask.width - 1)) { n++; if (mask[x, y]) hit++ }
        }
        return if (n == 0) 0.0 else hit.toDouble() / n
    }

    /** Mean luminance of the margin around the frame — the surface the note is lying on. */
    private fun marginLuminance(
        argb: IntArray,
        imageWidth: Int,
        frame: RectI,
        outer: RectI,
    ): Double {
        var sum = 0.0
        var n = 0
        for (y in outer.top until outer.bottom) {
            val row = y * imageWidth
            val insideRows = y >= frame.top && y < frame.bottom
            for (x in outer.left until outer.right) {
                if (insideRows && x >= frame.left && x < frame.right) continue
                val c = argb[row + x]
                sum += 0.299 * ((c shr 16) and 255) +
                    0.587 * ((c shr 8) and 255) + 0.114 * (c and 255)
                n++
            }
        }
        return if (n == 0) 0.0 else sum / n
    }

    private fun marginOverflow(
        argb: IntArray,
        imageWidth: Int,
        frame: RectI,
        outer: RectI,
        background: BackgroundModel,
        threshold: Int,
    ): Double {
        var total = 0
        var hits = 0
        for (y in outer.top until outer.bottom) {
            val row = y * imageWidth
            val insideRows = y >= frame.top && y < frame.bottom
            for (x in outer.left until outer.right) {
                if (insideRows && x >= frame.left && x < frame.right) continue
                total++
                if (background.distance(argb[row + x], x, y) > threshold) hits++
            }
        }
        return if (total == 0) 0.0 else hits.toDouble() / total
    }

    // ---------------------------------------------------------------- colour and output

    private class MeanColour(val hue: Float, val saturation: Float, val value: Float)

    private fun meanColourOf(
        argb: IntArray,
        imageWidth: Int,
        f: RectI,
        labels: LabelMap,
        label: Int,
    ): MeanColour {
        var sinSum = 0.0
        var cosSum = 0.0
        var satSum = 0.0
        var valSum = 0.0
        var n = 0

        for (y in 0 until f.height) {
            val src = (f.top + y) * imageWidth + f.left
            val lab = y * labels.width
            for (x in 0 until f.width) {
                if (labels.labels[lab + x] != label) continue
                val p = argb[src + x]
                val hsv = rgbToHsv((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
                val radians = hsv[0].toDouble() * PI / 180.0
                // Weight the hue average by saturation: grey pixels carry no hue information.
                sinSum += sin(radians) * hsv[1]
                cosSum += cos(radians) * hsv[1]
                satSum += hsv[1]
                valSum += hsv[2]
                n++
            }
        }
        if (n == 0) return MeanColour(0f, 0f, 0f)

        var hue = (atan2(sinSum, cosSum) * 180.0 / PI).toFloat()
        if (hue < 0f) hue += 360f
        return MeanColour(hue, (satSum / n).toFloat(), (valSum / n).toFloat())
    }

    private class MaskVisualisation(val argb: IntArray, val width: Int, val height: Int)

    private fun buildMaskVisualisation(
        labels: LabelMap,
        largestLabel: Int,
        keptLabels: Set<Int>,
        fw: Int,
        fh: Int,
    ): MaskVisualisation {
        val step = max(1, (fw + MAX_MASK_WIDTH - 1) / MAX_MASK_WIDTH)
        val outW = fw / step
        val outH = fh / step
        val out = IntArray(outW * outH)
        val green = 0x804ADE80.toInt()
        val amber = 0x80F59E0B.toInt()

        for (y in 0 until outH) {
            val srcRow = (y * step) * fw
            for (x in 0 until outW) {
                val label = labels.labels[srcRow + x * step]
                out[y * outW + x] = when {
                    label == largestLabel -> green
                    label != 0 && label in keptLabels -> amber
                    else -> 0
                }
            }
        }
        return MaskVisualisation(out, outW, outH)
    }
}

/** Returns hue in degrees 0..360, saturation 0..1, value 0..1. */
internal fun rgbToHsv(r: Int, g: Int, b: Int): FloatArray {
    val rf = r / 255f
    val gf = g / 255f
    val bf = b / 255f
    val maxC = max(rf, max(gf, bf))
    val minC = min(rf, min(gf, bf))
    val delta = maxC - minC

    val hue = when {
        delta < 1e-6f -> 0f
        maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
        maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
        else -> 60f * (((rf - gf) / delta) + 4f)
    }
    val saturation = if (maxC <= 0f) 0f else delta / maxC
    return floatArrayOf(if (hue < 0f) hue + 360f else hue, saturation, maxC)
}

/** Shortest angular distance between two hues, in degrees 0..180. */
internal fun hueDistance(a: Float, b: Float): Float {
    val d = abs(a - b) % 360f
    return if (d > 180f) 360f - d else d
}
