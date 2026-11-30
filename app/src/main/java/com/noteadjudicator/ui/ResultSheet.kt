package com.noteadjudicator.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteadjudicator.R
import com.noteadjudicator.rules.Adjudication
import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.MismatchedAdjudication
import androidx.compose.material3.TextButton
import com.noteadjudicator.rules.MeasurementFitness
import com.noteadjudicator.rules.StatutoryBar
import com.noteadjudicator.rules.StatutoryBarRules
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import com.noteadjudicator.rules.TwoPieceAdjudication
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.rules.Verdict
import com.noteadjudicator.vision.Measurement
import com.noteadjudicator.vision.BanknoteCheck
import com.noteadjudicator.vision.JoinDetector
import com.noteadjudicator.vision.Quality
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer

data class CaptureResult(
    /** The denomination the note's colour suggests, when it contradicts the one chosen. */
    val looksLike: Denomination?,
    /** The face value read off the note itself, or null when the printing could not be read. */
    val printedFaceValue: Int? = null,
    val faceValueDisagrees: Boolean = false,
    /** What the recogniser saw, kept so a report from the field explains its own reading. */
    val textSightings: Map<Int, Int> = emptyMap(),
    val textElementsSeen: Int = 0,
    /** What the operator said was wrong with the note, for cross-checking the measurement. */
    val declaredType: MutilatedType?,
    /**
     * Lines across the note that the luminance carries and the mask never separated.
     *
     * Only consulted when the measurement found a single piece. A note taped back together and
     * presented as Type I otherwise reads as one large intact piece and is paid the full ladder on
     * an outline that is really several pieces sharing a border.
     */
    val joins: JoinDetector.Result = JoinDetector.Result.none,
    /** Whether the object filling the frame is shaped like the declared denomination. */
    val shape: BanknoteCheck.Finding = BanknoteCheck.Finding.notChecked,
    val adjudication: Adjudication,
    val measurement: Measurement,
    val photo: Bitmap?,
    val mask: Bitmap?,
    /**
     * The full decoded capture's own pixel size, before cropping to the frame — not the frame's
     * size, and not the preview's. Carried through to the report so a capture whose aspect ratio
     * turns out not to be a clean 4:3 is visible after the fact, rather than only inferable from
     * the operator's own account of what the viewfinder showed.
     */
    val capturedWidthPx: Int = 0,
    val capturedHeightPx: Int = 0,
)

@Composable
fun ResultSheet(
    result: CaptureResult,
    /** For a mismatched note, what it is worth at the seam currently placed. */
    mismatched: MismatchedAdjudication?,
    /** For one note presented in two pieces, its value under rule 8(2)(iv). */
    twoPiece: TwoPieceAdjudication? = null,
    /** A rule 6(3) ground the operator has declared, which rejects the claim whatever it measures. */
    bar: StatutoryBar? = null,
    onBarChange: (StatutoryBar?) -> Unit = {},
    /** Column the seam runs down, within the frame's width. */
    seam: Int,
    onSeamChange: (Int) -> Unit,
    onRetake: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    savedPath: String?,
    modifier: Modifier = Modifier,
) {
    val a = result.adjudication
    val m = mismatched
    // The halves are joined — the usual way a mismatched note is presented — so the operator
    // places the seam and both halves follow from it.
    val joined = m != null && result.measurement.pieceCount < 2
    // A note the operator has confirmed is one note in two pieces is valued under rule 8(2)(iv),
    // which can pay in full where the largest piece alone would pay half. Where the rule does not
    // apply the object carries the ordinary ladder's result, so this needs no second branch.
    val tp = twoPiece
    // A rule 6(3) bar overrides every route to a payout — the ordinary ladder, rule 8(2)(iv) and
    // the mismatched rules alike — because the ground has nothing to do with area. Applied through
    // the same core function the report uses, so the two cannot disagree.
    val barred = StatutoryBarRules.apply(a, bar)
    val verdict = if (bar != null) barred.verdict else tp?.verdict ?: a.verdict
    val payable = if (bar != null) barred.payableRupees
                  else m?.payableRupees ?: tp?.payableRupees ?: a.payableRupees
    // Nothing in the frame is large enough to be a banknote. This is not a rejected claim — no
    // claim was measured — so it must not be presented as one: no verdict colour, no payable
    // amount, and no area quoted as though it were the note's.
    val wrongShape = MeasurementFitness.notShapedLikeANote(result.shape)
    val noNote = result.measurement.quality == Quality.NO_NOTE_DETECTED || wrongShape

    // Declared in more than two pieces, but the camera sees one sheet: the pieces are touching, so
    // the largest undivided piece has not been observed and no value follows from this capture.
    // The app used to warn about this and publish FULL VALUE underneath the warning.
    val piecesTouching = MeasurementFitness.piecesNotSeparated(
        result.declaredType, result.measurement.pieceCount,
    )
    // The note ran past the rectangle, so the rectangle did not scale it. The app flagged this and
    // published HALF VALUE, 50 underneath the flag on a real capture; the flag is furniture and the
    // figure is what gets read, so the figure goes.
    val overfilled = MeasurementFitness.frameNotBounding(result.measurement.quality)
    // Any quality other than OK says the area figure cannot be trusted, and a capture with no
    // printing in it gives the app no reason to believe a banknote was photographed at all.
    val untrusted = MeasurementFitness.measurementBiased(result.measurement.quality)
    val noPrinting = MeasurementFitness.noPrintingSeen(result.textElementsSeen)
    val joinSeen = MeasurementFitness.joinSeenButNotSeparated(
        result.measurement.pieceCount, result.joins.foundAJoin,
    )
    // The only refusal left. Everything else publishes its figure with the fault stated beside it.
    val undetermined = MeasurementFitness.noBanknotePresent(
        result.measurement.quality, result.textElementsSeen, result.shape,
    )
    @Suppress("UNUSED_VARIABLE")
    val wouldHaveBeenWithheld = MeasurementFitness.verdictUnsupported(
        result.measurement.quality,
        result.declaredType,
        result.measurement.pieceCount,
        result.textElementsSeen,
        foundAJoin = result.joins.foundAJoin,
        shape = result.shape,
    )
    val colour = if (undetermined) NeutralSlate else if (bar != null) RejectRed else if (m != null) {
        when {
            m.payableRupees >= a.denomination.faceValue -> FullValueGreen
            m.payableRupees > 0 -> HalfValueAmber
            else -> RejectRed
        }
    } else {
        when (verdict) {
            Verdict.FULL_VALUE -> FullValueGreen
            Verdict.HALF_VALUE -> HalfValueAmber
            Verdict.REJECTED -> RejectRed
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colour)
                .padding(18.dp),
        ) {
            Text(
                text = if (undetermined) {
                    stringResource(R.string.verdict_no_note)
                } else if (bar != null) {
                    stringResource(R.string.verdict_rejected)
                } else if (m != null) {
                    if (m.halves.size < 2) stringResource(R.string.verdict_nothing)
                    else stringResource(R.string.verdict_two_notes)
                } else {
                    when (verdict) {
                        Verdict.FULL_VALUE -> stringResource(R.string.verdict_full)
                        Verdict.HALF_VALUE -> stringResource(R.string.verdict_half)
                        Verdict.REJECTED -> stringResource(R.string.verdict_rejected)
                    }
                },
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!undetermined) {
                Text(
                    text = stringResource(R.string.result_payable, payable, a.denomination.label),
                    color = Color.White,
                    fontSize = 16.sp,
                )
            }
            Text(
                text = if (undetermined && wrongShape) {
                    stringResource(R.string.result_wrong_shape_hint)
                } else if (undetermined && noPrinting) {
                    stringResource(R.string.result_no_printing_hint)
                } else if (undetermined) {
                    stringResource(R.string.result_no_note_hint)
                } else if (piecesTouching) {
                    stringResource(R.string.result_pieces_touching_hint)
                } else if (overfilled) {
                    stringResource(R.string.result_overfilled_hint)
                } else if (joinSeen) {
                    stringResource(R.string.result_join_seen_hint)
                } else if (noPrinting) {
                    stringResource(R.string.result_no_printing_hint)
                } else if (untrusted) {
                    stringResource(R.string.result_untrusted_hint)
                } else if (m != null) {
                    "%.1f cm² across both halves  ·  %.0f%% of one whole note".format(
                        Locale.US,
                        m.halves.sumOf { it.measuredAreaCm2 },
                        m.combinedPercentOfNote,
                    )
                } else if (tp != null && tp.qualifies) {
                    "%.1f cm² + %.1f cm² — both pieces over 40%% of the note".format(
                        Locale.US,
                        tp.pieces[0].areaCm2,
                        tp.pieces[1].areaCm2,
                    )
                } else {
                    "%.1f cm² of %.2f cm² intact  ·  %.1f%% damage".format(
                        Locale.US, a.measuredAreaCm2, a.denomination.areaCm2, a.damagePercent,
                    )
                },
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 13.sp,
            )
        }

        // Directly beneath the payout, because that is where a reader could otherwise take the
        // figure as the app having passed the note. Deliberately not a WarningCard: nothing is
        // wrong with this particular note, and styling a standing qualification as an alert on
        // every result would teach the operator to skip the cards that do mean something.
        Text(
            text = stringResource(R.string.ficn_result_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (joined && result.photo != null && result.measurement.columnCounts.isNotEmpty()) {
            SeamSplitter(
                photo = result.photo,
                seam = seam,
                columns = result.measurement.columnCounts.size,
                onSeamChange = onSeamChange,
                leftCm2 = m?.halves?.getOrNull(0)?.measuredAreaCm2 ?: 0.0,
                rightCm2 = m?.halves?.getOrNull(1)?.measuredAreaCm2 ?: 0.0,
            )
        } else if (result.photo != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
            ) {
                Image(
                    bitmap = result.photo.asImageBitmap(),
                    contentDescription = "Captured note",
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.FillWidth,
                )
                result.mask?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = "Detected area, largest piece highlighted",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth,
                    )
                }
            }
        }

        if (m != null) {
            HalvesBreakdown(m)
        }

        if (m == null) {
            MetricRow(stringResource(R.string.metric_largest_piece), "%.1f cm²".format(Locale.US, a.measuredAreaCm2))
        }
        if (m == null) {
            MetricRow(stringResource(R.string.metric_share), "%.1f %%".format(Locale.US, a.percentOfNote))
            MetricRow(stringResource(R.string.metric_damage), "%.1f %%".format(Locale.US, a.damagePercent))
            MetricRow(
                stringResource(R.string.metric_range),
                "%.1f – %.1f cm²".format(Locale.US, result.measurement.areaLowCm2, result.measurement.areaHighCm2),
            )
        }
        MetricRow(stringResource(R.string.metric_full_area), "%.2f cm²".format(Locale.US, a.denomination.areaCm2))
        MetricRow(
            stringResource(R.string.metric_full_needs),
            // Table 2 puts full value above 80% of the area; Table 1 puts it above 50%. Printing
            // the one figure for both would misstate the threshold on every note below ₹50.
            stringResource(
                if (a.denomination.paysHalfValue) R.string.metric_full_needs_value_80
                else R.string.metric_full_needs_value_50,
                a.denomination.fullValueMinCm2,
            ),
        )
        // Only where the Rules provide one. Below ₹50 there is no half-value band, and printing a
        // row for it would invent a tier.
        a.denomination.halfValueMinCm2?.let {
            MetricRow(
                stringResource(R.string.metric_half_needs),
                stringResource(R.string.metric_half_needs_value, it),
            )
        }
        MetricRow(stringResource(R.string.metric_denomination_by), "operator")
        result.declaredType?.let { MetricRow(stringResource(R.string.metric_declared_as), it.label) }
        result.printedFaceValue?.let { MetricRow(stringResource(R.string.metric_printed), "₹$it") }
        if (result.measurement.pieceCount > 1) {
            MetricRow(stringResource(R.string.metric_pieces), result.measurement.pieceCount.toString())
        }
        // Read from the barred adjudication, not the raw one. "How much more would have to
        // survive" is a meaningless question once a rule 6(3) ground has stopped area deciding
        // anything, and offering the figure anyway invites the operator to think the note is
        // nearly payable when it is not payable at all.
        barred.shortfallToNextTierCm2?.let {
            MetricRow(stringResource(R.string.metric_shortfall), "%.1f cm²".format(Locale.US, it))
        }

        val warnings = buildList {
            if (bar != null) {
                add(stringResource(R.string.bar_result_note, bar.reason()))
            }
            if (tp != null && tp.qualifies) {
                // Said on every such result, not only when something looks wrong: the payout rests
                // on a fact the app took on trust and cannot check.
                add(stringResource(R.string.twopiece_result_note))
                add(stringResource(R.string.twopiece_by_largest, tp.byLargestPiece.payableRupees))
                if (tp.exceedsOneNote) {
                    add(
                        stringResource(
                            R.string.twopiece_exceeds,
                            "%.1f".format(Locale.US, tp.pieces.sumOf { it.areaCm2 }),
                            a.denomination.label,
                            "%.2f".format(Locale.US, a.denomination.areaCm2),
                        ),
                    )
                }
                if (!tp.verdictCertain) add(stringResource(R.string.twopiece_uncertain))
            }
            if (tp != null && !tp.qualifies && tp.pieces.size == 2) {
                add(
                    stringResource(
                        R.string.twopiece_not_qualified,
                        "%.0f%%".format(Locale.US, tp.smallerPiecePercent),
                    ),
                )
            }
            if (m != null) {
                // Said on every mismatched result, not only when something looks wrong. The
                // valuation rests on a fact the app took on trust and cannot check.
                add(stringResource(R.string.mismatched_result_note))
                if (m.exceedsOneNote) {
                    add(
                        stringResource(
                            R.string.mismatched_exceeds,
                            "%.1f".format(Locale.US, m.halves.sumOf { it.measuredAreaCm2 }),
                            a.denomination.label,
                            "%.2f".format(Locale.US, a.denomination.areaCm2),
                        ),
                    )
                }
                if (joined) {
                    add(
                        "The halves are joined, so the division between them is the line placed " +
                            "by the operator, not a measured boundary. Confirm it lies on the " +
                            "join before relying on these figures.",
                    )
                }
                if (result.measurement.pieceCount == 0) {
                    add(
                        "Nothing was detected inside the rectangle, so there is no area to divide " +
                            "between the two halves.",
                    )
                }
                if (result.measurement.pieceCount > 2) {
                    add(
                        "${result.measurement.pieceCount} pieces were found, but only the two " +
                            "largest were valued. A mismatched note is two halves; if this note " +
                            "is in more pieces, it belongs under Type II.",
                    )
                }
            }
            // First, because it is the only warning here that changes the amount of money. The
            // face value is multiplied straight into the payout, so a ₹200 settled as a ₹100 is
            // wrong by ₹100 however well the area was measured.
            // Read straight off the note, so it outranks the colour hint.
            if (result.faceValueDisagrees && result.printedFaceValue != null) {
                add(
                    "Incorrect denomination selected. This note is printed ₹${result.printedFaceValue}, " +
                        "but ₹${a.denomination.faceValue} was chosen; this result is therefore for " +
                        "the wrong note and the amount shown is incorrect. Tap Retake and select " +
                        "₹${result.printedFaceValue}.",
                )
            } else {
                result.looksLike?.let { suggested ->
                    add(
                        "The note's colour is not consistent with ${a.denomination.label}; it more " +
                            "closely resembles ${suggested.label}. The face value determines the " +
                            "amount paid, so verify the note and, if the selection is incorrect, " +
                            "tap Retake and select ${suggested.label}.",
                    )
                }
            }
            // The operator has already told us how the note is broken. When the measurement
            // disagrees, the usual cause is pieces laid touching each other: the app sees one
            // continuous sheet of paper, measures the whole assembly, and overstates the value.
            // That is the direction that pays out money which is not owed.
            // These used to head the card and stop a figure being published. The figure is now
            // published, so they move here rather than disappearing: whatever the app noticed
            // about a capture still has to reach the person reading the payout.
            if (wrongShape) add(stringResource(R.string.result_wrong_shape_hint))
            if (joinSeen) add(stringResource(R.string.result_join_seen_hint))
            if (noPrinting) add(stringResource(R.string.result_no_printing_hint))
            if (piecesTouching) add(stringResource(R.string.result_pieces_touching_hint))
            if (overfilled) add(stringResource(R.string.result_overfilled_hint))
            if (!(m?.verdictCertain ?: a.verdictCertain)) {
                add(stringResource(R.string.result_uncertain))
            }
            if (m?.borderline ?: a.borderline) {
                add("Within ${"%.0f".format(NoteRefundRules.BORDERLINE_CM2)} cm² of a statutory threshold — small alignment errors could flip this verdict. Refer to an officer.")
            }
            when (result.measurement.quality) {
                Quality.LOW_CONTRAST -> add(stringResource(R.string.quality_low_contrast))
                Quality.SURFACE_TOO_PALE -> add(stringResource(R.string.quality_surface_pale))
                Quality.FRAME_OVERFILLED -> add(stringResource(R.string.quality_overfilled))
                Quality.NO_NOTE_DETECTED -> add(stringResource(R.string.quality_nothing))
                Quality.UNSTABLE_EDGE -> add(
                    "The note's edge is not cleanly separable — usually a shadow across the surface. " +
                        "Photograph the note again under even lighting before relying on this figure.",
                )
                Quality.OK -> Unit
            }
            if (m == null && result.measurement.fragmented) {
                add(stringResource(R.string.quality_many_pieces))
            }
        }

        warnings.forEach { WarningCard(it) }

        Text(
            // Shared with every other screen, so the app never says two different things about
            // itself depending on which screen the reader happens to be on.
            text = stringResource(R.string.disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        savedPath?.let {
            Text(
                text = stringResource(R.string.result_saved, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // Offered rather than asked. Putting a rule 6(3) question in front of every capture would
        // slow the common case for a ground that is rare, and the operator has the note in hand
        // here anyway. Placed above the primary actions so a barred claim is settled before the
        // report is saved.
        var askBar by rememberSaveable { mutableStateOf(false) }
        if (bar == null) {
            TextButton(onClick = { askBar = true }) {
                Text(stringResource(R.string.bar_action), color = RejectRed)
            }
        } else {
            TextButton(onClick = { onBarChange(null) }) {
                Text(stringResource(R.string.bar_undo))
            }
        }
        if (askBar) {
            StatutoryBarDialog(
                onPick = { askBar = false; onBarChange(it) },
                onDismiss = { askBar = false },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onRetake, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_retake)) }
            if (savedPath == null) {
                Button(onClick = onSave, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_save_report)) }
            } else {
                Button(onClick = onShare, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_share)) }
            }
        }
    }
}

/**
 * The rule 6(3) grounds, offered for the operator to declare.
 *
 * There is no automatic detection behind this and there could not be: the app cannot read a
 * slogan, and intent is not a thing a camera measures. What it can do is record the declaration
 * accurately and stop showing a payout that the rules say is not owed.
 */
/**
 * The two faces of a statutory ground, both written without a rule number.
 *
 * The person holding the note is usually not the officer, and "refused under rule 6(3)(iii)" tells
 * them nothing about what is wrong with it. [hint] says what the ground means while the operator
 * is choosing one; [reason] says why the claim failed, on the result they are shown. The saved
 * report still records the rule relied on, which is where the Bank needs it.
 */
@Composable
private fun StatutoryBar.hint(): String = stringResource(
    when (this) {
        StatutoryBar.POLITICAL_OR_RELIGIOUS_MESSAGE -> R.string.bar_hint_political
        StatutoryBar.DELIBERATELY_DEFACED -> R.string.bar_hint_defaced
    },
)

@Composable
private fun StatutoryBar.reason(): String = stringResource(
    when (this) {
        StatutoryBar.POLITICAL_OR_RELIGIOUS_MESSAGE -> R.string.bar_reason_political
        StatutoryBar.DELIBERATELY_DEFACED -> R.string.bar_reason_defaced
    },
)

@Composable
private fun StatutoryBarDialog(onPick: (StatutoryBar) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bar_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.bar_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatutoryBar.entries.forEach { ground ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(ground) }
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                    ) {
                        Text(
                            text = ground.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = ground.hint(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Notice(HalfValueAmber) {
                    Text(
                        text = stringResource(R.string.bar_check),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.bar_cancel)) }
        },
    )
}

/**
 * The captured note with a seam the operator drags onto the join.
 *
 * A mismatched note is handed over already assembled, so there is one continuous sheet in the
 * frame and no amount of image processing will find the boundary reliably — the thing that marks
 * it is a change of serial number, which the app cannot read. The operator can see it, so they
 * place it, and the two halves are valued either side.
 */
@Composable
private fun SeamSplitter(
    photo: Bitmap,
    seam: Int,
    columns: Int,
    onSeamChange: (Int) -> Unit,
    leftCm2: Double,
    rightCm2: Double,
) {
    var widthPx by remember { mutableIntStateOf(1) }

    fun place(x: Float) {
        val fraction = (x / widthPx.coerceAtLeast(1)).coerceIn(0f, 1f)
        onSeamChange((fraction * columns).roundToInt().coerceIn(0, columns))
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.seam_heading),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(R.string.seam_explainer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
                .onSizeChanged { widthPx = it.width }
                .pointerInput(columns) {
                    detectHorizontalDragGestures { change, _ -> place(change.position.x) }
                }
                .pointerInput(columns) {
                    detectTapGestures { offset -> place(offset.x) }
                },
        ) {
            Image(
                bitmap = photo.asImageBitmap(),
                contentDescription = "Captured note, with the seam between the two halves",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth,
            )
            Canvas(modifier = Modifier.matchParentSize()) {
                val x = size.width * (seam.toFloat() / columns.coerceAtLeast(1))
                drawLine(
                    color = Color.White,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 3f,
                )
                drawCircle(color = Color.White, radius = 16f, center = Offset(x, size.height / 2f))
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = 6f,
                    center = Offset(x, size.height / 2f),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.seam_left, "%.1f".format(Locale.US, leftCm2)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.seam_right, "%.1f".format(Locale.US, rightCm2)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Each half of a mismatched note, valued as the separate note it is. */
@Composable
private fun HalvesBreakdown(m: MismatchedAdjudication) {
    m.halves.forEachIndexed { index, half ->
        val colour = when (half.verdict) {
            Verdict.FULL_VALUE -> FullValueGreen
            Verdict.HALF_VALUE -> HalfValueAmber
            Verdict.REJECTED -> RejectRed
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colour.copy(alpha = 0.12f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.seam_half, index + 1),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when (half.verdict) {
                        Verdict.FULL_VALUE -> "Full value  ₹${half.payableRupees}"
                        Verdict.HALF_VALUE -> "Half value  ₹${half.payableRupees}"
                        Verdict.REJECTED -> "No value  ₹0"
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = colour,
                )
            }
            val band = m.measurements.getOrNull(index)
            Text(
                text = if (band != null) {
                    "%.1f cm²  ·  %.0f%% of a whole note  ·  range %.1f – %.1f cm²".format(
                        Locale.US, half.measuredAreaCm2, half.percentOfNote,
                        band.areaLowCm2, band.areaHighCm2,
                    )
                } else {
                    "%.1f cm²  ·  %.0f%% of a whole note".format(
                        Locale.US, half.measuredAreaCm2, half.percentOfNote,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    MetricRow(stringResource(R.string.result_total_payable), "₹${m.payableRupees}")
}

@Composable
private fun MetricRow(label: String, value: String) {
    // Only the value is weighted. A Row measures its unweighted children first, so the label —
    // which is a short fixed string — is laid out at its natural width and never wraps, and the
    // value takes whatever is left. That is the right way round here: the label is known, the
    // value is the variable part, and it is a long value ("Type III — mismatched banknote") that
    // used to take the whole row and push the label underneath it.
    //
    // Weighting both sides instead was worse: it capped every label at a fixed share, so rows
    // like "Damage (area not counted)" started wrapping to fix a problem they never had.
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun WarningCard(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(HalfValueAmber.copy(alpha = 0.15f))
            .padding(12.dp),
    )
}
