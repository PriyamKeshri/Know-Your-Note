package com.noteadjudicator.report

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.noteadjudicator.rules.Adjudication
import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.MismatchedAdjudication
import com.noteadjudicator.rules.StatutoryBar
import com.noteadjudicator.rules.StatutoryBarRules
import com.noteadjudicator.rules.TwoPieceAdjudication
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.rules.ladder
import com.noteadjudicator.vision.BanknoteCheck
import com.noteadjudicator.vision.JoinDetector
import com.noteadjudicator.vision.Measurement
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SavedReport(val json: File, val photo: File?)

/**
 * Writes an audit trail for one adjudication: the cropped photograph plus a JSON record of every
 * number the verdict was derived from. Anything a counter clerk hands money out on should be
 * reproducible afterwards.
 */
object ReportWriter {

    private val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    fun save(
        context: Context,
        adjudication: Adjudication,
        measurement: Measurement,
        photo: Bitmap?,
        declaredType: MutilatedType?,
        looksLike: Denomination?,
        printedFaceValue: Int?,
        textSightings: Map<Int, Int>,
        textElementsSeen: Int,
        mismatched: MismatchedAdjudication? = null,
        twoPiece: TwoPieceAdjudication? = null,
        bar: StatutoryBar? = null,
        seamColumn: Int? = null,
        capturedWidthPx: Int = 0,
        capturedHeightPx: Int = 0,
        joins: JoinDetector.Result = JoinDetector.Result.none,
        shape: BanknoteCheck.Finding = BanknoteCheck.Finding.notChecked,
    ): SavedReport {
        // getExternalFilesDir returns null when external storage is unavailable; falling back to
        // internal storage keeps the audit trail rather than losing the record.
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(root, "reports")
        check(dir.exists() || dir.mkdirs()) { "Could not create the reports folder." }
        val now = Date()
        val base = "note-${adjudication.denomination.id}-${stamp.format(now)}"

        val photoFile = photo?.let {
            File(dir, "$base.jpg").also { file ->
                FileOutputStream(file).use { out -> it.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            }
        }

        val jsonFile = File(dir, "$base.json")
        jsonFile.writeText(buildJson(context, adjudication, measurement, photoFile, declaredType, looksLike, printedFaceValue, textSightings, textElementsSeen, mismatched, twoPiece, bar, seamColumn, capturedWidthPx, capturedHeightPx, now, joins, shape))
        return SavedReport(jsonFile, photoFile)
    }

    fun shareIntent(context: Context, report: SavedReport): Intent {
        val authority = "${context.packageName}.fileprovider"
        val uris = ArrayList(
            listOfNotNull(report.photo, report.json).map {
                FileProvider.getUriForFile(context, authority, it)
            },
        )
        return Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildJson(
        context: Context,
        adjudication: Adjudication,
        measurement: Measurement,
        photo: File?,
        declaredType: MutilatedType?,
        looksLike: Denomination?,
        printedFaceValue: Int?,
        textSightings: Map<Int, Int>,
        textElementsSeen: Int,
        mismatched: MismatchedAdjudication?,
        twoPiece: TwoPieceAdjudication?,
        bar: StatutoryBar?,
        seamColumn: Int?,
        capturedWidthPx: Int,
        capturedHeightPx: Int,
        at: Date,
        joins: JoinDetector.Result = JoinDetector.Result.none,
        shape: BanknoteCheck.Finding = BanknoteCheck.Finding.notChecked,
    ): String {
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "unknown"
        val d = adjudication.denomination
        val pieces = measurement.pieces.joinToString(", ") { "%.2f".format(Locale.US, it.areaCm2) }
        // A mismatched note is valued as two notes, so the record has to show both halves and say
        // that the treatment rested on the operator's word about the serial numbers. A report that
        // showed only a total would be impossible to check afterwards.
        // Built line by line at the indentation the surrounding template uses, rather than by
        // nesting trimIndent() inside trimIndent() — which is what left the first field reports
        // with the block hanging off the right and the halves flush against the margin.
        val mismatchedBlock = if (mismatched != null) {
            val halves = mismatched.halves.mapIndexed { i, half ->
                val band = mismatched.measurements.getOrNull(i)
                listOf(
                    "                  {",
                    "                    \"areaCm2\": ${"%.2f".format(Locale.US, half.measuredAreaCm2)},",
                    "                    \"percentOfNote\": ${"%.1f".format(Locale.US, half.percentOfNote)},",
                    "                    \"areaLowCm2\": ${"%.2f".format(Locale.US, band?.areaLowCm2 ?: half.measuredAreaCm2)},",
                    "                    \"areaHighCm2\": ${"%.2f".format(Locale.US, band?.areaHighCm2 ?: half.measuredAreaCm2)},",
                    "                    \"outcome\": \"${half.verdict}\",",
                    "                    \"payableRupees\": ${half.payableRupees}",
                    "                  }",
                ).joinToString("\n")
            }.joinToString(",\n")

            listOf(
                "              \"mismatched\": {",
                "                \"treatedAs\": \"two separate notes\",",
                "                \"serialNumbersDifferConfirmedBy\": \"operator\",",
                "                \"serialNumbersReadByApp\": false,",
                "                \"halvesJoined\": ${seamColumn != null},",
                "                \"seamPlacedByOperatorAtColumn\": ${seamColumn ?: "null"},",
                "                \"frameWidthColumns\": ${measurement.columnCounts.size},",
                "                \"halves\": [",
                halves,
                "                ],",
                "                \"combinedPercentOfOneNote\": ${"%.1f".format(Locale.US, mismatched.combinedPercentOfNote)},",
                "                \"exceedsOneNote\": ${mismatched.exceedsOneNote},",
                "                \"payableRupees\": ${mismatched.payableRupees},",
                "                \"verdictCertain\": ${mismatched.verdictCertain}",
                "              },",
            ).joinToString("\n")
        } else {
            ""
        }

        // Rule 8(2)(iv) can pay a note in full that the largest-piece ladder would pay at half, so
        // the record carries both figures. Anyone auditing the payout can then see which rule was
        // applied and what the alternative would have been, rather than having to reconstruct it.
        // A rule 6(3) rejection is the operator's declaration, not the app's finding, and the
        // record has to say so plainly — otherwise a reader could take it for something the
        // measurement established.
        // The verdict written here must be the one the operator saw. Both this and the result
        // screen put the raw adjudication through StatutoryBarRules rather than each applying
        // the rule in its own way, so the report cannot say "full value" under a rejection.
        val effective = StatutoryBarRules.apply(adjudication, bar)

        // The same predicates the result screen uses, so the record and the screen cannot
        // disagree about whether a verdict was issued. Where a capture cannot support an outcome,
        // no outcome and no amount are written — an audit record saying HALF VALUE, 50 under a
        // warning that the frame was overfilled is the artefact that matters most.
        val unsupported = when {
            MeasurementFitness.nothingMeasured(measurement.quality) ->
                "Nothing inside the frame was large enough to be a banknote."
            MeasurementFitness.frameNotBounding(measurement.quality) ->
                "Part of the note lay outside the scale rectangle (margin overflow " +
                    "${"%.3f".format(Locale.US, measurement.overflow)}) and was not counted. The " +
                    "figure covers only what was inside the rectangle and is therefore low; the " +
                    "note was adjudicated on the photograph as taken."
            MeasurementFitness.piecesNotSeparated(declaredType, measurement.pieceCount) ->
                "Declared in more than two pieces; ${measurement.pieceCount} detected. The largest " +
                    "undivided piece could not be observed because the pieces were touching."
            MeasurementFitness.notShapedLikeANote(shape) ->
                "The object in the frame ${shape.reason}. It was not measured as a banknote."
            MeasurementFitness.joinSeenButNotSeparated(measurement.pieceCount, joins.foundAJoin) ->
                "A line scoring ${"%.1f".format(Locale.US, joins.bestScore)} against a threshold " +
                    "of ${"%.1f".format(Locale.US, joins.threshold)} runs across the note where two " +
                    "pieces appear to meet, but the pieces measured as one. The app does not " +
                    "establish how many pieces there are, only that it can see a join."
            MeasurementFitness.noPrintingSeen(textElementsSeen) ->
                "No text was found anywhere in the capture, so the app could not establish that a " +
                    "banknote was photographed. This is not a finding about genuineness."
            MeasurementFitness.measurementBiased(measurement.quality) ->
                "Capture quality ${measurement.quality}: the measured area is not reliable enough " +
                    "to value the note."
            else -> null
        }
        // The screen and the record must agree about whether a verdict was issued; that was the
        // point of sharing the predicates. With withholding off the screen publishes an outcome,
        // so the record does too — but the reason the capture would have been refused is kept as
        // a warning beside the outcome rather than thrown away.
        // The screen and the record must agree. Only a capture with no banknote in it is refused
        // an outcome; every other fault is published beside the figure it affects, so a reader
        // sees both the number and what is wrong with it rather than neither.
        val noNote = MeasurementFitness.noBanknotePresent(measurement.quality, textElementsSeen, shape)
        val verdictBlock = if (unsupported != null && noNote) {
            """{
                "outcome": "NOT_DETERMINED",
                "payableRupees": null,
                "reason": "$unsupported",
                "borderline": false,
                "verdictCertain": false
              }"""
        } else {
            """{
                "outcome": "${effective.verdict}",
                "payableRupees": ${effective.payableRupees},
                "borderline": ${effective.borderline},
                "verdictCertain": ${effective.verdictCertain},
                "wouldHaveBeenWithheld": ${unsupported != null},
                "withheldReason": ${if (unsupported != null) "\"$unsupported\"" else "null"}
              }"""
        }

        val barBlock = if (bar != null) {
            listOf(
                "              \"statutoryBar\": {",
                "                \"rule\": \"Note Refund Rules 2009, ${bar.rule}\",",
                "                \"ground\": \"${bar.label}\",",
                "                \"declaredBy\": \"operator\",",
                "                \"detectedByApp\": false,",
                "                \"effect\": \"claim rejected irrespective of measured area\"",
                "              },",
            ).joinToString("\n")
        } else {
            ""
        }

        val twoPieceBlock = if (twoPiece != null) {
            val pieces = twoPiece.pieces.joinToString(",\n") { piece ->
                listOf(
                    "                  {",
                    "                    \"areaCm2\": ${"%.2f".format(Locale.US, piece.areaCm2)},",
                    "                    \"percentOfNote\": ${"%.1f".format(Locale.US, piece.areaCm2 / adjudication.denomination.areaCm2 * 100.0)},",
                    "                    \"areaLowCm2\": ${"%.2f".format(Locale.US, piece.areaLowCm2)},",
                    "                    \"areaHighCm2\": ${"%.2f".format(Locale.US, piece.areaHighCm2)}",
                    "                  }",
                ).joinToString("\n")
            }
            listOf(
                "              \"twoPieceSameNote\": {",
                "                \"rule\": \"Note Refund Rules 2009, rule 8(2)(iv)\",",
                "                \"sameNoteConfirmedBy\": \"operator\",",
                "                \"serialNumbersReadByApp\": false,",
                "                \"qualifies\": ${twoPiece.qualifies},",
                "                \"eachPieceMinCm2\": ${adjudication.denomination.halfValueMinCm2},",
                "                \"smallerPiecePercent\": ${"%.1f".format(Locale.US, twoPiece.smallerPiecePercent)},",
                "                \"pieces\": [",
                pieces,
                "                ],",
                "                \"payableRupees\": ${twoPiece.payableRupees},",
                "                \"payableByLargestPieceAlone\": ${twoPiece.byLargestPiece.payableRupees},",
                "                \"exceedsOneNote\": ${twoPiece.exceedsOneNote},",
                "                \"verdictCertain\": ${twoPiece.verdictCertain}",
                "              },",
            ).joinToString("\n")
        } else {
            ""
        }
        return """
            {
              "appVersion": "$version",
              "declaredDamage": ${if (declaredType != null) "\"${declaredType.id}\"" else "null"},
              "capturedAt": "${SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(at)}",
              "denomination": {
                "id": "${d.id}",
                "faceValue": ${d.faceValue},
                "selectedBy": "operator",
                "printedFaceValue": ${printedFaceValue ?: "null"},
                "textElementsSeen": $textElementsSeen,
                "textSightings": {${textSightings.entries.joinToString(", ") { "\"${it.key}\": ${it.value}" }}},
                "colourLooksLike": ${if (looksLike != null) "\"${looksLike.id}\"" else "null"},
                "areaCm2": ${d.areaCm2},
                "fullValueMinCm2": ${d.fullValueMinCm2},
                "halfValueMinCm2": ${d.halfValueMinCm2},
                "refundTable": "Note Refund Rules 2009, ${d.ladder.rule}"
              },
              "measurement": {
                "capturedWidthPx": $capturedWidthPx,
                "capturedHeightPx": $capturedHeightPx,
                "capturedAspect": ${
                    if (capturedHeightPx > 0) {
                        "%.4f".format(Locale.US, capturedWidthPx.toDouble() / capturedHeightPx)
                    } else {
                        "null"
                    }
                },
                "largestPieceCm2": ${"%.2f".format(Locale.US, adjudication.measuredAreaCm2)},
                "percentOfNote": ${"%.1f".format(Locale.US, adjudication.percentOfNote)},
                "damagePercent": ${"%.1f".format(Locale.US, adjudication.damagePercent)},
                "pieceCount": ${measurement.pieceCount},
                "allPieceAreasCm2": [$pieces],
                "quality": "${measurement.quality}",
                "contrast": ${"%.1f".format(Locale.US, measurement.contrast)},
                "separability": ${"%.3f".format(Locale.US, measurement.separability)},
                "marginOverflow": ${"%.3f".format(Locale.US, measurement.overflow)},
                "thresholdSensitivity": ${"%.3f".format(Locale.US, measurement.sensitivity)},
                "areaLowCm2": ${"%.2f".format(Locale.US, measurement.areaLowCm2)},
                "areaHighCm2": ${"%.2f".format(Locale.US, measurement.areaHighCm2)}
              },
              $barBlock
              $mismatchedBlock
              $twoPieceBlock
              "pieceCount": {
                "separatedByApp": ${measurement.pieceCount},
                "note": "Counted by the app from the mask. Under the app's own framing this read 5 on a note that is in 3, so it is evidence, not an established figure."
              },
              "mask": {
                "locatorUsed": "${measurement.locatorUsed}",
                "locatorDeclined": ${if (measurement.locatorDeclined != null) "\"${measurement.locatorDeclined}\"" else "null"},
                "note": "Which code produced the outline every figure above is measured from."
              },
              "shapeCheck": {
                "applied": ${shape.shapeWasChecked},
                "coverage": ${"%.3f".format(Locale.US, shape.coverage)},
                "observedAspect": ${"%.3f".format(Locale.US, shape.observedAspect)},
                "expectedAspect": ${"%.3f".format(Locale.US, shape.expectedAspect)},
                "fill": ${"%.3f".format(Locale.US, shape.fill)},
                "checkedAboveCoverage": ${BanknoteCheck.SHAPE_CHECKED_ABOVE},
                "note": "Shape is only demanded above the full-value line; below it a surviving piece may be any shape."
              },
              "joinDetection": {
                "bestScore": ${"%.2f".format(Locale.US, joins.bestScore)},
                "threshold": ${"%.2f".format(Locale.US, joins.threshold)},
                "linesFound": ${joins.joins.size},
                "declined": ${if (joins.declined != null) "\"${joins.declined}\"" else "null"},
                "note": "Detection only. The line count is advisory, not a piece count.",
                "lines": [${joins.joins.joinToString(", ") {
                    """{"angleDeg": ${it.angleDeg}, "rho": ${it.rho}, "score": ${"%.2f".format(Locale.US, it.score)}}"""
                }}]
              },
              "verdict": ${verdictBlock},
              "photo": ${if (photo != null) "\"${photo.name}\"" else "null"},
              "disclaimer": "Indicative measurement produced by an unofficial tool. Final adjudication rests with the banks or Issue Office of RBI."
            }
        """.trimIndent().lines().filter { it.isNotBlank() }.joinToString("\n")
    }
}
