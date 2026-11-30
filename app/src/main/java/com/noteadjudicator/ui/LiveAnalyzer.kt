package com.noteadjudicator.ui

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.RectI
import com.noteadjudicator.vision.Quality
import com.noteadjudicator.vision.rgbaToArgb
import kotlin.math.max

class LiveReading(
    /** Largest piece as a fraction of the frame area. */
    val coverage: Float,
    val areaCm2: Double,
    val quality: Quality,
    val pieceCount: Int,
    /** Aspect of the analysis frame, width / height, after rotation into display orientation. */
    val imageAspect: Float,
)

/**
 * Runs the same measurement as the shutter does, at low resolution and about five times a second,
 * so the operator gets a live area readout while aligning rather than a verdict after the fact.
 */
class LiveAnalyzer(
    private val onReading: (LiveReading) -> Unit,
    /**
     * Handed a full-resolution crop of the frame, occasionally, so the denomination printed on the
     * note can be read while the operator is still lining it up. Catching a wrong denomination
     * before the shutter is worth much more than reporting it afterwards.
     */
    private val onFrameForReading: (android.graphics.Bitmap) -> Unit = {},
) : ImageAnalysis.Analyzer {

    @Volatile
    var denomination: Denomination = Denominations.R500

    @Volatile
    var noteLandscape: Boolean = true

    private var lastRunNanos = 0L
    private var lastTextNanos = 0L

    /** Suspended while a result is on screen: there is nothing to read and nobody looking. */
    @Volatile
    var readPrintedValue: Boolean = true


    override fun analyze(image: ImageProxy) {
        try {
            val now = System.nanoTime()
            if (now - lastRunNanos < MIN_INTERVAL_NANOS) return
            lastRunNanos = now

            val target = denomination
            val landscape = noteLandscape
            val step = max(1, image.width / ANALYSIS_TARGET_WIDTH)
            val frameImage = image.rgbaToArgb(step)
            if (frameImage.width < 64 || frameImage.height < 64) return

            val frame = FrameGeometry
                .frame(frameImage.aspect, target.aspectRatio, landscape)
                .toPixels(frameImage.width, frameImage.height)

            val measurement = NoteSegmenter.measure(
                argb = frameImage.pixels,
                imageWidth = frameImage.width,
                imageHeight = frameImage.height,
                frame = frame,
                noteAreaCm2 = target.areaCm2,
            )

            if (readPrintedValue && now - lastTextNanos > TEXT_INTERVAL_NANOS) {
                lastTextNanos = now
                // Full resolution this time. The measurement is happy with a quarter-size frame;
                // reading a numeral off a banknote is not. rgbaToArgb positions the buffer
                // absolutely for each row, so reading it a second time is safe.
                runCatching {
                    val full = image.rgbaToArgb(1)
                    val area = FrameGeometry
                        .frame(full.aspect, target.aspectRatio, landscape)
                        .toPixels(full.width, full.height)
                    // Read a margin beyond the frame as well. The denomination is printed in a
                    // corner, and a note sitting hard against the rectangle can have that corner
                    // clipped away by an exact crop.
                    val pad = (area.width * 0.10).toInt()
                    val wide = RectI(
                        area.left - pad, area.top - pad, area.right + pad, area.bottom + pad,
                    ).clampTo(full.width, full.height)
                    val crop = NoteSegmenter.crop(full.pixels, full.width, full.height, wide)
                    if (crop.width > 0 && crop.height > 0) {
                        onFrameForReading(
                            android.graphics.Bitmap.createBitmap(
                                crop.argb, crop.width, crop.height,
                                android.graphics.Bitmap.Config.ARGB_8888,
                            ),
                        )
                    }
                }
            }

            onReading(
                LiveReading(
                    coverage = measurement.largestPieceFraction.toFloat(),
                    areaCm2 = measurement.largestPieceCm2,
                    quality = measurement.quality,
                    pieceCount = measurement.pieceCount,
                    imageAspect = frameImage.aspect.toFloat(),
                ),
            )
        } catch (_: Exception) {
            // A single malformed or already-invalidated frame must not take the camera down with
            // it; the next frame arrives in 200 ms either way.
        } finally {
            image.close()
        }
    }


    private companion object {
        const val MIN_INTERVAL_NANOS = 200_000_000L

        /** Text recognition is far heavier than the measurement, so it runs rarely. */
        const val TEXT_INTERVAL_NANOS = 2_000_000_000L
        const val ANALYSIS_TARGET_WIDTH = 400
    }
}
