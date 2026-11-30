package com.noteadjudicator.vision

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.camera.core.ImageProxy
import kotlin.math.max

class ArgbImage(val pixels: IntArray, val width: Int, val height: Int) {
    val aspect: Double get() = width.toDouble() / height.toDouble()
}

/**
 * Reads an `OUTPUT_IMAGE_FORMAT_RGBA_8888` analysis frame into ARGB ints, subsampling by [step]
 * and rotating into display orientation in the same pass.
 */
fun ImageProxy.rgbaToArgb(step: Int = 1): ArgbImage {
    require(planes.isNotEmpty()) { "empty ImageProxy" }
    val plane = planes[0]
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride

    val srcW = width / step
    val srcH = height / step
    val raw = IntArray(srcW * srcH)
    val row = ByteArray(rowStride)

    for (y in 0 until srcH) {
        buffer.position(y * step * rowStride)
        val remaining = minOf(rowStride, buffer.remaining())
        buffer.get(row, 0, remaining)
        var out = y * srcW
        for (x in 0 until srcW) {
            val i = x * step * pixelStride
            if (i + 2 >= remaining) break
            val r = row[i].toInt() and 0xFF
            val g = row[i + 1].toInt() and 0xFF
            val b = row[i + 2].toInt() and 0xFF
            raw[out++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    return ArgbImage(raw, srcW, srcH).rotated(imageInfo.rotationDegrees)
}

fun ArgbImage.rotated(degrees: Int): ArgbImage = when (((degrees % 360) + 360) % 360) {
    90 -> {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                out[x * height + (height - 1 - y)] = pixels[y * width + x]
            }
        }
        ArgbImage(out, height, width)
    }
    180 -> {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) out[pixels.size - 1 - i] = pixels[i]
        ArgbImage(out, width, height)
    }
    270 -> {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                out[(width - 1 - x) * height + y] = pixels[y * width + x]
            }
        }
        ArgbImage(out, height, width)
    }
    else -> this
}

/**
 * Full sensor resolution buys no accuracy here: at 1440 px the frame still spans roughly 80 pixels
 * per centimetre, and the ARGB array stays a few megabytes.
 */
fun ImageProxy.jpegBytes(): ByteArray {
    val buffer = planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    return bytes
}

/**
 * Decodes a JPEG capture, applies [rotationDegrees], and downscales so the long side is at most
 * [maxLongSide]. Takes bytes rather than an [ImageProxy] so the proxy can be released immediately
 * and the decode moved off the camera thread.
 */
fun jpegToArgb(bytes: ByteArray, rotationDegrees: Int, maxLongSide: Int = 1440): ArgbImage {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

    var sample = 1
    val longSide = max(bounds.outWidth, bounds.outHeight)
    while (longSide / (sample * 2) >= maxLongSide) sample *= 2

    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        ?: return ArgbImage(IntArray(0), 0, 0)

    val scaled = if (max(decoded.width, decoded.height) > maxLongSide) {
        val scale = maxLongSide.toFloat() / max(decoded.width, decoded.height)
        Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt(),
            (decoded.height * scale).toInt(),
            true,
        ).also { if (it != decoded) decoded.recycle() }
    } else {
        decoded
    }

    val pixels = IntArray(scaled.width * scaled.height)
    scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
    val image = ArgbImage(pixels, scaled.width, scaled.height)
    scaled.recycle()
    return image.rotated(rotationDegrees)
}

fun ArgbImage.toBitmap(): Bitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

fun maskToBitmap(measurement: Measurement): Bitmap? {
    val argb = measurement.maskArgb ?: return null
    if (measurement.maskWidth <= 0 || measurement.maskHeight <= 0) return null
    return Bitmap.createBitmap(argb, measurement.maskWidth, measurement.maskHeight, Bitmap.Config.ARGB_8888)
}
