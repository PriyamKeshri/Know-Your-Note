package com.noteadjudicator.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.NormRect

/**
 * The adjudication scale drawn over the camera preview.
 *
 * The rectangle is the note's full published footprint and the grid inside it is a true one
 * centimetre. Together they are the on-screen equivalent of the transparent grid an officer lays
 * over a mutilated note, so the operator can count squares by eye as a check on the automatic
 * measurement.
 */
@Composable
fun ScaleOverlay(
    denomination: Denomination,
    noteLandscape: Boolean,
    /** Preview aspect ratio as width / height, matching what the camera is delivering. */
    previewAspect: Float,
    /** Largest piece as a fraction of the frame, from live analysis; null while unknown. */
    liveCoverage: Float?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val image = fitCenterRect(previewAspect, size.width, size.height)
        val norm = FrameGeometry.frame(
            imageAspect = previewAspect.toDouble(),
            noteAspect = denomination.aspectRatio,
            noteLandscape = noteLandscape,
        )
        val frame = norm.toRect(image)

        drawScrim(image, frame)
        drawCentimetreGrid(frame, denomination, noteLandscape)
        drawFrameBorder(frame)
        drawCornerBrackets(frame)
        if (liveCoverage != null) {
            drawCoverageBar(frame, denomination, liveCoverage)
        }
    }
}

private fun NormRect.toRect(image: Rect) = Rect(
    left = image.left + (left * image.width).toFloat(),
    top = image.top + (top * image.height).toFloat(),
    right = image.left + (right * image.width).toFloat(),
    bottom = image.top + (bottom * image.height).toFloat(),
)

/**
 * Where a FIT_CENTER preview of the given aspect actually lands inside the view. The overlay and
 * the captured image must agree on this or every measurement is biased.
 */
fun fitCenterRect(imageAspect: Float, width: Float, height: Float): Rect {
    val canvasAspect = width / height
    return if (canvasAspect > imageAspect) {
        val w = height * imageAspect
        Rect(Offset((width - w) / 2f, 0f), Size(w, height))
    } else {
        val h = width / imageAspect
        Rect(Offset(0f, (height - h) / 2f), Size(width, h))
    }
}

private fun DrawScope.drawScrim(image: Rect, frame: Rect) {
    val scrim = Color(0x99000000)
    drawRect(scrim, topLeft = image.topLeft, size = Size(image.width, frame.top - image.top))
    drawRect(scrim, topLeft = Offset(image.left, frame.bottom), size = Size(image.width, image.bottom - frame.bottom))
    drawRect(scrim, topLeft = Offset(image.left, frame.top), size = Size(frame.left - image.left, frame.height))
    drawRect(scrim, topLeft = Offset(frame.right, frame.top), size = Size(image.right - frame.right, frame.height))
}

private fun DrawScope.drawCentimetreGrid(frame: Rect, denomination: Denomination, landscape: Boolean) {
    val acrossCm = if (landscape) denomination.lengthCm else denomination.widthCm
    val downCm = if (landscape) denomination.widthCm else denomination.lengthCm
    val pxPerCm = frame.width / acrossCm.toFloat()

    var cm = 1
    while (cm < acrossCm) {
        val x = frame.left + cm * pxPerCm
        drawLine(
            color = if (cm % 5 == 0) ScaleLine else ScaleLineFaint,
            start = Offset(x, frame.top),
            end = Offset(x, frame.bottom),
            strokeWidth = if (cm % 5 == 0) 1.5f else 0.8f,
        )
        cm++
    }
    cm = 1
    while (cm < downCm) {
        val y = frame.top + cm * pxPerCm
        drawLine(
            color = if (cm % 5 == 0) ScaleLine else ScaleLineFaint,
            start = Offset(frame.left, y),
            end = Offset(frame.right, y),
            strokeWidth = if (cm % 5 == 0) 1.5f else 0.8f,
        )
        cm++
    }
}

private fun DrawScope.drawFrameBorder(frame: Rect) {
    drawRect(
        color = Color.White,
        topLeft = frame.topLeft,
        size = frame.size,
        style = Stroke(width = 2f),
    )
}

private fun DrawScope.drawCornerBrackets(frame: Rect) {
    val len = minOf(frame.width, frame.height) * 0.16f
    val stroke = 5f
    val colour = CaptureGreen
    fun bracket(x: Float, y: Float, dx: Float, dy: Float) {
        drawLine(colour, Offset(x, y), Offset(x + dx * len, y), strokeWidth = stroke)
        drawLine(colour, Offset(x, y), Offset(x, y + dy * len), strokeWidth = stroke)
    }
    bracket(frame.left, frame.top, 1f, 1f)
    bracket(frame.right, frame.top, -1f, 1f)
    bracket(frame.left, frame.bottom, 1f, -1f)
    bracket(frame.right, frame.bottom, -1f, -1f)
}

/**
 * A live area gauge along the bottom of the frame, ticked at the statutory thresholds so the
 * operator can see which side of a boundary the note is sitting on. Two ticks under rule 8(2)
 * (40% and 80%); one under rule 8(1), which has a single threshold and no half-value band.
 */
private fun DrawScope.drawCoverageBar(frame: Rect, denomination: Denomination, coverage: Float) {
    val barHeight = 10f
    val gap = 18f
    val top = frame.bottom + gap
    val width = frame.width

    drawRect(Color(0x66000000), topLeft = Offset(frame.left, top), size = Size(width, barHeight))

    val fraction = coverage.coerceIn(0f, 1f)
    val fullThreshold = (denomination.fullValueMinCm2 / denomination.areaCm2).toFloat()
    // Null below ₹50, where rule 8(1) has no half-value band. The live bar then has two states,
    // not three — showing an amber stretch there would promise a tier the Rules do not offer.
    val halfThreshold = denomination.halfValueMinCm2?.let {
        (it / denomination.areaCm2).toFloat()
    }
    val colour = when {
        fraction >= fullThreshold -> FullValueGreen
        halfThreshold != null && fraction >= halfThreshold -> HalfValueAmber
        else -> RejectRed
    }
    drawRect(colour, topLeft = Offset(frame.left, top), size = Size(width * fraction, barHeight))

    for (threshold in listOfNotNull(halfThreshold, fullThreshold)) {
        val x = frame.left + width * threshold
        drawLine(
            color = Color.White,
            start = Offset(x, top - 4f),
            end = Offset(x, top + barHeight + 4f),
            strokeWidth = 2f,
        )
    }
}
