package com.noteadjudicator.vision

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Alias kept so call sites read the same as they did before the logic moved into :core. */
typealias Reading = DenominationTextReading.Reading

/**
 * Android's half of the denomination text check: runs ML Kit over the frame and hands the tokens
 * to [DenominationTextReading], which decides what they mean. The decision lives in :core so that
 * iOS — where the recogniser is Vision, not ML Kit — reaches the same verdict from the same
 * evidence rather than from a second developer's memory of the same rules.
 */
object DenominationTextCheck {

    private val recogniser by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun readFaceValue(bitmap: Bitmap): Int? = read(bitmap).faceValue

    suspend fun read(bitmap: Bitmap): Reading {
        val result = runCatching {
            suspendCancellableCoroutine { continuation ->
                recogniser.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener { continuation.resume(null) }
            }
        }.getOrNull() ?: return DenominationTextReading.empty

        val tokens = ArrayList<String>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                for (element in line.elements) tokens.add(element.text)
            }
        }
        return DenominationTextReading.decide(tokens)
    }
}
