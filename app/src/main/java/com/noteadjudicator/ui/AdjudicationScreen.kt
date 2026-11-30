package com.noteadjudicator.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import com.noteadjudicator.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noteadjudicator.report.ReportWriter
import com.noteadjudicator.report.SavedReport
import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.TwoPieceAdjudication
import com.noteadjudicator.rules.StatutoryBar
import com.noteadjudicator.rules.TwoPieceFork
import com.noteadjudicator.rules.TwoPieceNoteRules
import com.noteadjudicator.rules.HalfMeasurement
import com.noteadjudicator.rules.MismatchedNoteRules
import com.noteadjudicator.rules.MismatchedAdjudication
import com.noteadjudicator.vision.JoinedHalves
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.rules.NoteRefundRules
import com.noteadjudicator.vision.ArgbImage
import com.noteadjudicator.vision.ColourCrossCheck
import com.noteadjudicator.vision.DenominationTextCheck
import com.noteadjudicator.vision.FrameGeometry
import com.noteadjudicator.vision.BanknoteCheck
import com.noteadjudicator.vision.JoinDetector
import com.noteadjudicator.vision.NoteSegmenter
import com.noteadjudicator.vision.Quality
import com.noteadjudicator.vision.jpegBytes
import com.noteadjudicator.vision.jpegToArgb
import com.noteadjudicator.vision.maskToBitmap
import com.noteadjudicator.vision.toBitmap
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private const val DEFAULT_PREVIEW_ASPECT = 3f / 4f

@Composable
fun AdjudicationScreen(
    declaredType: MutilatedType? = null,
    initialDenominationId: String? = null,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    if (granted) {
        CameraScreen(
            declaredType = declaredType,
            initialDenominationId = initialDenominationId,
            onBack = onBack,
        )
    } else {
        PermissionPrompt(
            onBack = onBack,
            onRequest = { launcher.launch(Manifest.permission.CAMERA) },
        )
    }
}

@Composable
private fun PermissionPrompt(onBack: () -> Unit, onRequest: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(R.string.camera_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.camera_rationale),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRequest) { Text(stringResource(R.string.camera_grant)) }
            TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        }
    }
}

@Composable
private fun CameraScreen(
    declaredType: MutilatedType?,
    initialDenominationId: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scope = rememberCoroutineScope()

    // Seeded from the dialog answered before the camera opened; still changeable on the chip row.
    var manualId by rememberSaveable(initialDenominationId) {
        mutableStateOf(initialDenominationId)
    }
    var noteLandscape by rememberSaveable { mutableStateOf(true) }
    var live by remember { mutableStateOf<LiveReading?>(null) }
    var result by remember { mutableStateOf<CaptureResult?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var savedPath by remember { mutableStateOf<String?>(null) }
    var savedReport by remember { mutableStateOf<SavedReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var torchOn by rememberSaveable { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }

    // The denomination is never inferred. It sets the face value, so a wrong one pays out the
    // wrong amount: a ₹500 read as ₹200 turns a ₹250 half-value settlement into ₹100. Colour
    // cannot carry this decision — see DenominationClassifier for why the suggestion was removed —
    // so the shutter stays locked until a person has chosen.
    val denomination = manualId?.let { Denominations.byId(it) }

    // Something has to size the frame before a choice is made; this never feeds a measurement.
    val frameDenomination = denomination ?: Denominations.R500

    // What the note itself says, read from the viewfinder while the operator lines it up.
    var livePrintedValue by remember { mutableStateOf<Int?>(null) }

    val analyzer = remember {
        LiveAnalyzer(
            onReading = { reading -> mainHandler.post { live = reading } },
            onFrameForReading = { bitmap ->
                scope.launch {
                    val read = withContext(Dispatchers.Default) {
                        DenominationTextCheck.readFaceValue(bitmap)
                    }
                    bitmap.recycle()
                    // Only ever overwrite with a fresh positive reading: a frame the recogniser
                    // could not read says nothing, and should not erase what the last one saw.
                    if (read != null) livePrintedValue = read
                }
            },
        )
    }
    SideEffect {
        analyzer.readPrintedValue = result == null
        analyzer.denomination = frameDenomination
        analyzer.noteLandscape = noteLandscape
    }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            imageAnalysisOutputImageFormat = ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            // The overlay draws its rectangle from the analysis stream's aspect ratio (see
            // previewAspect below), on the assumption that what the operator sees on screen has
            // the same aspect as what LiveAnalyzer measures. That assumption only holds if the
            // preview stream actually negotiates the same aspect ratio — and until this was
            // pinned to the same target, it was the one stream of the three with no target size
            // at all, so CameraX was free to settle on whatever 4:3-ish resolution the camera
            // offered for preview specifically, independently of the other two. A phone whose
            // camera resolves that fallback even slightly differently for preview than for
            // analysis would show the operator a rectangle that does not correspond to the frame
            // actually used to grade the capture — indistinguishable, from the operator's seat,
            // from the frame simply being wrong.
            previewResolutionSelector = fourThree(Size(1280, 960))
            imageAnalysisResolutionSelector = fourThree(Size(1280, 960))
            imageCaptureResolutionSelector = fourThree(Size(1600, 1200))
            setImageAnalysisAnalyzer(executor, analyzer)
        }
    }

    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose {
            // Never leave the lamp burning behind us: it drains the battery and, on a counter,
            // it is the sort of thing nobody notices until the phone is warm and flat.
            runCatching { controller.enableTorch(false) }
            controller.unbind()
        }
    }

    // cameraInfo only exists once the controller has finished initialising.
    DisposableEffect(controller) {
        val ready = Runnable { hasFlash = controller.cameraInfo?.hasFlashUnit() == true }
        controller.initializationFuture.addListener(ready, ContextCompat.getMainExecutor(context))
        onDispose { }
    }

    // The lamp follows the operator's intent, but only while there is something to light. Once a
    // capture is on screen the preview is hidden behind it and the torch is doing nothing except
    // draining the battery — and a full-screen result is exactly where it would go unnoticed.
    // torchOn is left alone rather than reset, so returning to the viewfinder restores it and the
    // operator does not have to switch it back on for every note.
    LaunchedEffect(torchOn, hasFlash, result) {
        if (hasFlash) runCatching { controller.enableTorch(torchOn && result == null) }
    }

    // The executor backs both analysis and capture, so it is tied to this screen leaving
    // composition rather than to the lifecycle owner: rebinding must not shut it down and leave
    // later captures with nowhere to run.
    DisposableEffect(Unit) {
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            executor.shutdown()
        }
    }

    fun capture() {
        val target = denomination ?: return
        capturing = true
        error = null
        val landscape = noteLandscape

        controller.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    // Read what is needed and release the proxy at once; the camera pipeline
                    // stalls while any capture is still held.
                    val rotation = image.imageInfo.rotationDegrees
                    val bytes = try {
                        image.jpegBytes()
                    } finally {
                        image.close()
                    }

                    // Analysis runs in the screen's own scope, so navigating away cancels it
                    // rather than leaving a callback pointed at a dead executor.
                    scope.launch {
                        val outcome = withContext(Dispatchers.Default) {
                            runCatching {
                                val captured = analyseCapture(bytes, rotation, target, landscape, declaredType)
                                val reading = captured.photo?.let {
                                    DenominationTextCheck.read(it)
                                }
                                val printed = reading?.faceValue
                                captured.copy(
                                    printedFaceValue = printed,
                                    faceValueDisagrees = printed != null && printed != target.faceValue,
                                    textSightings = reading?.sightings.orEmpty(),
                                    textElementsSeen = reading?.elementsSeen ?: 0,
                                )
                            }
                        }
                        capturing = false
                        outcome
                            .onSuccess {
                                savedPath = null
                                savedReport = null
                                result = it
                            }
                            .onFailure {
                                error = it.message ?: "Could not process the capture."
                            }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    error = exception.message ?: "Capture failed."
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        ScaleOverlay(
            denomination = frameDenomination,
            noteLandscape = noteLandscape,
            previewAspect = live?.imageAspect ?: DEFAULT_PREVIEW_ASPECT,
            liveCoverage = live?.coverage,
            modifier = Modifier.fillMaxSize(),
        )

        // The camera controls are composed only while no result is on screen. A Surface layered
        // over them would still let touches through to the chips and the shutter underneath, so
        // scrolling the result sheet would silently change the denomination behind it.
        if (result == null) {
            // A full-width bar rather than a floating panel offset around the back button. The
            // offset version ran out of room on a 360dp screen and clipped against the edge.
            TopBar(
                denomination = denomination,
                live = live,
                printedMismatch = livePrintedValue
                    ?.takeIf { denomination != null && it != denomination.faceValue },
                onBack = onBack,
                torchOn = torchOn,
                hasFlash = hasFlash,
                onToggleTorch = { torchOn = !torchOn },
                modifier = Modifier.align(Alignment.TopCenter),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                error?.let {
                    Surface(color = RejectRed, shape = RoundedCornerShape(8.dp)) {
                        Text(it, color = Color.White, modifier = Modifier.padding(10.dp), fontSize = 13.sp)
                    }
                }
                DenominationPicker(
                    selectedId = manualId,
                    printedFaceValue = livePrintedValue,
                    onSelect = { manualId = it },
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    TextButton(onClick = { noteLandscape = !noteLandscape }) {
                        Text(if (noteLandscape) "Rotate frame ⟲" else "Rotate frame ⟳", color = Color.White)
                    }
                    // The overflow warning does not block the shutter. It was locked for a while,
                    // on the reasoning that a shot which cannot be measured is better refused than
                    // explained. In the field it refused notes that were sitting correctly inside
                    // the rectangle, and a guard that stops valid work is worse than the fault it
                    // prevents — an operator who cannot capture simply stops using the tool. The
                    // warning still shows here and the reading is still graded FRAME_OVERFILLED on
                    // the result, so a bad framing is visible without being unusable.
                    ShutterButton(
                        enabled = !capturing && denomination != null,
                        capturing = capturing,
                        onClick = { capture() },
                    )
                    TextButton(onClick = { manualId = null }, enabled = denomination != null) {
                        Text(
                            text = "Clear",
                            color = if (denomination != null) Color.White else Color(0xFF64748B),
                        )
                    }
                }
            }
        }

        result?.let { captured ->
            // Where the operator says the two halves are joined. Not knowable from the photograph:
            // a mismatched note arrives assembled, so the seam is placed by the person who can see
            // that the serial numbers change across it. Held here rather than inside the sheet so
            // that the figure on screen and the figure written to the report cannot drift apart.
            var seam by remember(captured) {
                mutableStateOf(JoinedHalves.suggestSplit(captured.measurement.columnCounts))
            }
            val mismatched = remember(captured, seam) { mismatchedFor(captured, seam) }

            // A note that came out of the segmenter in exactly two pieces sits on a fork the
            // photograph cannot resolve. If both pieces are the same note, rule 8(2)(iv) may pay
            // it in full; if they are two different notes, it is a mismatched note and each half
            // is its own claim. Both turn on the serial numbers, which the app cannot read, so
            // the operator is asked once and the answer is recorded on the result.
            var sameNote by remember(captured) { mutableStateOf<Boolean?>(null) }
            val twoPieceFork = TwoPieceFork.applies(
                declaredType = captured.declaredType,
                pieceCount = captured.measurement.pieceCount,
                denomination = captured.adjudication.denomination,
            )

            val twoPiece = remember(captured, sameNote) {
                if (twoPieceFork && sameNote == true) twoPieceFor(captured) else null
            }
            val forkedToMismatch = remember(captured, sameNote) {
                if (twoPieceFork && sameNote == false) twoPieceAsMismatched(captured) else null
            }

            // Held here, not inside the sheet, for the same reason the seam is: the figure on
            // screen and the figure written to the report must not be able to drift apart.
            var bar by remember(captured) { mutableStateOf<StatutoryBar?>(null) }

            if (twoPieceFork && sameNote == null) {
                TwoPieceConfirmDialog(
                    onSameNote = { sameNote = true },
                    onDifferentNotes = { sameNote = false },
                )
            }

            Surface(
                // Belt and braces: swallow anything the sheet's own children do not handle so it
                // can never reach the preview underneath.
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { } },
                color = MaterialTheme.colorScheme.background,
            ) {
                ResultSheet(
                    result = captured,
                    mismatched = mismatched ?: forkedToMismatch,
                    twoPiece = twoPiece,
                    bar = bar,
                    onBarChange = { bar = it },
                    seam = seam,
                    onSeamChange = { seam = it },
                    savedPath = savedPath,
                    onRetake = { result = null; savedPath = null; savedReport = null },
                    onSave = {
                        // Encoding and writing a JPEG is not main-thread work; on slow storage it
                        // is long enough to drop frames or trip an ANR.
                        scope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                runCatching {
                                    ReportWriter.save(
                                        context = context,
                                        adjudication = captured.adjudication,
                                        measurement = captured.measurement,
                                        photo = captured.photo,
                                        declaredType = captured.declaredType,
                                        looksLike = captured.looksLike,
                                        printedFaceValue = captured.printedFaceValue,
                                        textSightings = captured.textSightings,
                                        textElementsSeen = captured.textElementsSeen,
                                        mismatched = mismatched ?: forkedToMismatch,
                                        twoPiece = twoPiece,
                                        bar = bar,
                                        seamColumn = if (mismatched != null &&
                                            captured.measurement.pieceCount < 2
                                        ) seam else null,
                                        capturedWidthPx = captured.capturedWidthPx,
                                        capturedHeightPx = captured.capturedHeightPx,
                                        joins = captured.joins,
                                        shape = captured.shape,
                                    )
                                }
                            }
                            outcome
                                .onSuccess {
                                    savedReport = it
                                    savedPath = "${it.json.parentFile?.name}/${it.json.name}"
                                }
                                .onFailure {
                                    error = "Could not save the report: ${it.message ?: "unknown error"}"
                                }
                        }
                    },
                    onShare = {
                        savedReport?.let { saved ->
                            context.startActivity(
                                android.content.Intent.createChooser(
                                    ReportWriter.shareIntent(context, saved),
                                    "Share adjudication report",
                                ),
                            )
                        }
                    },
                    modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
                )
            }
        }
    }
}

/** Measures a still capture. Runs off the main thread, so it must not touch Compose state. */
/**
 * Values a mismatched note at the seam the operator has placed.
 *
 * Two arrangements are possible and they are measured differently. If the halves were laid apart,
 * the segmenter has already found them as separate pieces and each is measured on its own. If they
 * are joined — which is the normal way a mismatched note is presented, and not something the
 * operator can undo — there is one continuous sheet, and the seam divides it.
 */
private fun mismatchedFor(c: CaptureResult, seam: Int): MismatchedAdjudication? {
    if (c.declaredType != MutilatedType.MISMATCHED) return null
    val d = c.adjudication.denomination
    val m = c.measurement

    if (m.pieceCount >= 2) {
        return MismatchedNoteRules.adjudicate(
            d,
            m.pieces.take(2).mapIndexed { i, piece ->
                HalfMeasurement(
                    areaCm2 = piece.areaCm2,
                    areaLowCm2 = m.pieceAreaLowCm2.getOrElse(i) { piece.areaCm2 },
                    areaHighCm2 = m.pieceAreaHighCm2.getOrElse(i) { piece.areaCm2 },
                )
            },
        )
    }

    val (left, right) = JoinedHalves.split(m.columnCounts, m.largestPieceCm2, seam)
    // The uncertainty belongs to the reading as a whole — it comes from nudging one threshold —
    // so it is shared between the halves in proportion rather than charged to either in full.
    val share = if (m.largestPieceCm2 > 0.0) left / m.largestPieceCm2 else 0.5
    return MismatchedNoteRules.adjudicate(
        d,
        listOf(
            HalfMeasurement(left, m.areaLowCm2 * share, m.areaHighCm2 * share),
            HalfMeasurement(right, m.areaLowCm2 * (1.0 - share), m.areaHighCm2 * (1.0 - share)),
        ),
    )
}

/**
 * Values a note the operator has confirmed is one note in two pieces, under rule 8(2)(iv).
 *
 * Both pieces are already measured with their own uncertainty bands, so nothing has to be inferred
 * here: the rule is a threshold test on each piece and the bands carry through to the certainty of
 * the verdict.
 */
private fun twoPieceFor(c: CaptureResult): TwoPieceAdjudication {
    val m = c.measurement
    return TwoPieceNoteRules.adjudicate(
        c.adjudication.denomination,
        m.pieces.take(2).mapIndexed { i, piece ->
            HalfMeasurement(
                areaCm2 = piece.areaCm2,
                areaLowCm2 = m.pieceAreaLowCm2.getOrElse(i) { piece.areaCm2 },
                areaHighCm2 = m.pieceAreaHighCm2.getOrElse(i) { piece.areaCm2 },
            )
        },
    )
}

/**
 * The other side of the fork: the operator says the two pieces carry different serial numbers, so
 * they are halves of two different notes and each is a claim in its own right — the same rule the
 * Type III flow applies, reached from a note that was not declared as Type III.
 */
private fun twoPieceAsMismatched(c: CaptureResult): MismatchedAdjudication {
    val m = c.measurement
    return MismatchedNoteRules.adjudicate(
        c.adjudication.denomination,
        m.pieces.take(2).mapIndexed { i, piece ->
            HalfMeasurement(
                areaCm2 = piece.areaCm2,
                areaLowCm2 = m.pieceAreaLowCm2.getOrElse(i) { piece.areaCm2 },
                areaHighCm2 = m.pieceAreaHighCm2.getOrElse(i) { piece.areaCm2 },
            )
        },
    )
}

/**
 * Asked once, after measurement, because until the pieces are counted there is no fork to put.
 *
 * There is deliberately no third option and no dismiss: the note in the frame is either one note
 * or two, and both answers lead to a defined rule. Leaving it unanswered would mean showing a
 * figure without knowing which rule produced it.
 */
@Composable
private fun TwoPieceConfirmDialog(onSameNote: () -> Unit, onDifferentNotes: () -> Unit) {
    AlertDialog(
        onDismissRequest = { },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        title = { Text(stringResource(R.string.twopiece_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.twopiece_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Notice(HalfValueAmber) {
                    Text(
                        text = stringResource(R.string.twopiece_check),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onSameNote) { Text(stringResource(R.string.twopiece_same)) }
        },
        dismissButton = {
            TextButton(onClick = onDifferentNotes) {
                Text(stringResource(R.string.twopiece_different))
            }
        },
    )
}

private fun analyseCapture(
    bytes: ByteArray,
    rotationDegrees: Int,
    denomination: Denomination,
    noteLandscape: Boolean,
    declaredType: MutilatedType?,
): CaptureResult {
    val argb = jpegToArgb(bytes, rotationDegrees)
    check(argb.width > 0) { "Could not decode the capture." }

    val frame = FrameGeometry
        .frame(argb.aspect, denomination.aspectRatio, noteLandscape)
        .toPixels(argb.width, argb.height)

    val measurement = NoteSegmenter.measure(
        argb = argb.pixels,
        imageWidth = argb.width,
        imageHeight = argb.height,
        frame = frame,
        noteAreaCm2 = denomination.areaCm2,
        buildMask = true,
    )

    // Only when the note read as one piece. That is the case the piece-count cross-check cannot
    // reach — it fires on the operator's declaration, so a taped note presented as Type I sails
    // through it — and it is also the only case where the scan's cost is worth paying.
    val joins = if (measurement.pieceCount == 1) {
        JoinDetector.detect(
            argb = argb.pixels,
            width = argb.width,
            height = argb.height,
            mask = JoinDetector.maskFrom(measurement.maskArgb, measurement.maskWidth, measurement.maskHeight),
            frameOverfilled = measurement.quality == Quality.FRAME_OVERFILLED,
            frame = frame,
            // A note in n pieces has n-1 joins, and nothing now says what n is, so the scan keeps
            // room for a five-piece note and lets the continuity filter reject what is not a join.
            keep = 4,
        )
    } else {
        JoinDetector.Result.none
    }

    val shape = BanknoteCheck.assess(
        mask = JoinDetector.maskFrom(measurement.maskArgb, measurement.maskWidth, measurement.maskHeight),
        expectedAspect = denomination.aspectRatio,
        coverage = measurement.largestPieceFraction,
    )

    val looksLike = ColourCrossCheck.contradicts(denomination, measurement)
    val crop = NoteSegmenter.crop(argb.pixels, argb.width, argb.height, frame)
    val photo = ArgbImage(crop.argb, crop.width, crop.height).toBitmap()

    return CaptureResult(
        looksLike = looksLike,
        declaredType = declaredType,
        joins = joins,
        shape = shape,
        adjudication = NoteRefundRules.adjudicate(
            denomination = denomination,
            measuredAreaCm2 = measurement.largestPieceCm2,
            areaLowCm2 = measurement.areaLowCm2,
            areaHighCm2 = measurement.areaHighCm2,
            // Whatever lay outside the rectangle was not measured, so the figure is a floor and
            // the band cannot see the difference.
            areaMayBeIncomplete = measurement.quality == Quality.FRAME_OVERFILLED,
        ),
        measurement = measurement,
        photo = photo,
        mask = maskToBitmap(measurement),
        capturedWidthPx = argb.width,
        capturedHeightPx = argb.height,
    )
}

private fun fourThree(target: Size?): ResolutionSelector =
    ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .apply {
            if (target != null) {
                setResolutionStrategy(
                    ResolutionStrategy(target, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                )
            }
        }
        .build()

@Composable
private fun TopBar(
    denomination: Denomination?,
    live: LiveReading?,
    printedMismatch: Int?,
    onBack: () -> Unit,
    torchOn: Boolean,
    hasFlash: Boolean,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xCC000000),
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
            TorchButton(torchOn, hasFlash, onToggleTorch)
            Column(modifier = Modifier.weight(1f).padding(top = 10.dp)) {
            Text(
                text = denomination?.label ?: "Select the denomination",
                color = if (denomination != null) Color.White else Color(0xFFFBBF24),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )

            if (denomination == null) {
                Text(
                    text = stringResource(R.string.denomination_prompt),
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp,
                )
                Text(
                    "The face value cannot be guessed; it decides what is paid out.",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                )
                return@Column
            }

            if (printedMismatch != null) {
                Text(
                    text = stringResource(R.string.denomination_mismatch, printedMismatch),
                    color = Color(0xFFFBBF24),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    "The measurement will be wrong until the denomination matches the note.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp,
                )
                return@Column
            }

            val hint = when (live?.quality) {
                Quality.NO_NOTE_DETECTED, null -> "Lay the note on a plain dark surface and align it to the frame"
                Quality.LOW_CONTRAST -> "Low contrast — use a darker surface"
                Quality.SURFACE_TOO_PALE -> "Surface too pale — the note's blank areas will not be counted"
                Quality.UNSTABLE_EDGE -> "Uneven lighting — flatten the shadow across the note"
                Quality.FRAME_OVERFILLED -> "Move back; the note overflows the frame"
                Quality.OK -> "%.1f cm² intact · %.0f%% damage".format(
                    Locale.US,
                    live.areaCm2,
                    (1.0 - live.areaCm2 / denomination.areaCm2) * 100,
                )
            }
            Text(hint, color = Color(0xFFCBD5E1), fontSize = 13.sp)
            Text(
                denomination.halfValueMinCm2
                    ?.let { "Full ≥ ${denomination.fullValueMinCm2} cm²  ·  Half ≥ $it cm²" }
                    ?: "Full ≥ ${denomination.fullValueMinCm2} cm²  ·  no half value below ₹50",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
            )
            }
        }
    }
}

/**
 * The lamp. Worth having where it is: the measurement is only as good as the light on the note,
 * and a counter is rarely well lit. Hidden entirely on a device with no flash rather than shown
 * as a button that does nothing.
 */
@Composable
private fun TorchButton(torchOn: Boolean, hasFlash: Boolean, onToggle: () -> Unit) {
    if (!hasFlash) return
    IconButton(onClick = onToggle) {
        Icon(
            imageVector = if (torchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
            contentDescription = if (torchOn) "Turn the light off" else "Turn the light on",
            tint = if (torchOn) Color(0xFFFBBF24) else Color.White,
        )
    }
}

@Composable
private fun DenominationPicker(
    selectedId: String?,
    printedFaceValue: Int?,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val ordered = Denominations.primary +
            Denominations.exchangeable.filterNot { it in Denominations.primary }
        ordered.forEach { d ->
            val isSelected = selectedId == d.id
            // Marked when the note itself reads as this face value and something else is chosen.
            // Several denominations can share a face value — the two ₹100s do — and the app has no
            // way to choose between them, so it marks both and leaves the choice where it belongs.
            val printedHere = printedFaceValue != null &&
                d.faceValue == printedFaceValue &&
                !isSelected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(d.id) },
                label = { Text(if (printedHere) "${d.label} ←" else d.label) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color(0xAA0F1720),
                    labelColor = if (printedHere) Color(0xFFFBBF24) else Color.White,
                    // Green, matching the frame's corner brackets. The label was always
                    // OnCaptureGreen — it is a near-black green picked to sit on this chip, and
                    // it stayed behind when the container alone was switched to the indigo primary.
                    selectedContainerColor = CaptureGreen,
                    selectedLabelColor = OnCaptureGreen,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = if (printedHere) Color(0xFFFBBF24) else Color(0x55FFFFFF),
                    borderWidth = if (printedHere) 2.dp else 1.dp,
                ),
            )
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, capturing: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color(0xFF64748B))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (capturing) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color.Black)
        } else {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE2E8F0)),
            )
        }
    }
}
