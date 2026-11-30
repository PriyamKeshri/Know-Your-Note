package com.noteadjudicator.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.noteadjudicator.R
import com.noteadjudicator.rules.Denomination
import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.Handling
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.rules.NoteHandling

@Composable
fun HomeScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onSoiled: () -> Unit,
    onMutilated: () -> Unit,
    onImperfect: () -> Unit,
    onSpecial: () -> Unit,
) {
    var showThemePicker by rememberSaveable { mutableStateOf(false) }
    var showTrivia by rememberSaveable { mutableStateOf(false) }
    // Survives rotation so the fact on screen does not change underneath the reader.
    var triviaIndex by rememberSaveable { mutableStateOf(Trivia.facts.indices.random()) }
    var showAbout by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        ScreenColumn {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.home_title),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { showThemePicker = true }) {
                    Icon(
                        imageVector = when (themeMode) {
                            ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Outlined.LightMode
                            ThemeMode.DARK -> Icons.Outlined.DarkMode
                        },
                        contentDescription = stringResource(R.string.appearance_description),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = stringResource(R.string.home_eligibility),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.home_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(4.dp))

            CategoryCard(
                title = stringResource(R.string.soiled_title),
                subtitle = stringResource(R.string.soiled_short),
                badge = stringResource(R.string.soiled_badge),
                badgeColour = FullValueGreen,
                onClick = onSoiled,
            )
            CategoryCard(
                title = stringResource(R.string.mutilated_title),
                subtitle = stringResource(R.string.mutilated_short),
                badge = stringResource(R.string.mutilated_badge),
                badgeColour = HalfValueAmber,
                onClick = onMutilated,
            )
            CategoryCard(
                title = stringResource(R.string.imperfect_title),
                subtitle = stringResource(R.string.imperfect_short),
                badge = stringResource(R.string.imperfect_badge),
                badgeColour = NeutralSlate,
                onClick = onImperfect,
            )
            CategoryCard(
                title = stringResource(R.string.special_title),
                subtitle = stringResource(R.string.special_short),
                badge = stringResource(R.string.special_badge),
                badgeColour = RejectRed,
                onClick = onSpecial,
            )

            Spacer(Modifier.height(4.dp))
            GenuinenessNotice()
            Disclaimer()
            AboutRow(onClick = { showAbout = true })
            // The scrolling content ends above the bulb rather than behind it, so the last row is
            // never sitting underneath a floating button. The bulb's halo box is 92dp, so this
            // clears it rather than merely clearing the 52dp button inside it.
            Spacer(Modifier.height(100.dp))
        }

        TriviaButton(
            onClick = { showTrivia = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding(),
        )
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }

    if (showTrivia) {
        TriviaDialog(
            fact = Trivia.facts[triviaIndex],
            onPrevious = { triviaIndex = Trivia.previous(triviaIndex) },
            onNext = { triviaIndex = Trivia.next(triviaIndex) },
            onDismiss = { showTrivia = false },
        )
    }

    if (showThemePicker) {
        AlertDialog(
            onDismissRequest = { showThemePicker = false },
            title = { Text(stringResource(R.string.appearance_title)) },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onThemeChange(mode)
                                    showThemePicker = false
                                }
                                .padding(vertical = 12.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = mode == themeMode, onClick = null)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = when (mode) {
                                    ThemeMode.SYSTEM -> stringResource(R.string.appearance_system)
                                    ThemeMode.LIGHT -> stringResource(R.string.appearance_light)
                                    ThemeMode.DARK -> stringResource(R.string.appearance_dark)
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThemePicker = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

/**
 * The way into [AboutDialog]: a row in the page, not a button floating over it.
 *
 * It was a floating button in the opposite corner from the bulb, which looked right and covered a
 * card. Anything in that layer does — the bulb covers content too, and the one corner where that
 * is worth paying for is already spent. In the flow it costs nothing, and a row with an icon and a
 * chevron still reads as somewhere to tap rather than as more of the disclaimer above it.
 */
@Composable
private fun AboutRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.about_heading),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A light on the home screen for an idle moment at the counter. Deliberately not on the camera or
 * result screens: those are worked, not read, and a floating button over a live viewfinder or a
 * payout figure is a distraction where attention is most needed.
 */
@Composable
private fun TriviaButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // It is a bulb, so it is bulb-coloured and it glows. The halo breathes slowly rather than
    // blinking: the point is to look lit, and anything faster would be movement in the corner of
    // the eye of someone counting money.
    val pulse = rememberInfiniteTransition(label = "bulb")
    val glow by pulse.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow",
    )
    Box(
        // A 52dp button inside a 92dp box. The halo bleeds into the 20dp that used to be padding
        // at the call site, so the button lands exactly where it did before.
        modifier = modifier.size(92.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            BulbYellow.copy(alpha = glow),
                            BulbYellow.copy(alpha = glow * 0.36f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(BulbYellow)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lightbulb,
                contentDescription = stringResource(R.string.trivia_button_description),
                tint = OnBulb,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun TriviaDialog(
    fact: TriviaFact,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        // The arrows take width from the text column, so the card is allowed to run wider than the
        // platform default dialog; at the default the facts wrapped into a narrow ragged column.
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 10.dp)) {

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(BulbYellow),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = OnBulb,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = stringResource(R.string.trivia_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(Modifier.height(14.dp))

                // The arrows flank the fact rather than sitting under it: they belong to the text
                // they page through, and putting them at the edges leaves the body its full height.
                // The body height is fixed, not a minimum — every fact is short enough to be read
                // whole, so nothing here ever needs scrolling or a second look.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TriviaArrow(Icons.Filled.ChevronLeft, stringResource(R.string.trivia_previous), onPrevious)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            // A minimum, never a fixed height: a fixed one silently clips any fact
                            // that runs past it, showing part of a sentence with no sign that the
                            // rest exists. Facts are kept short enough to fit instead.
                            .heightIn(min = TRIVIA_BODY_HEIGHT)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = fact.text,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TriviaArrow(Icons.Filled.ChevronRight, stringResource(R.string.trivia_next), onNext)
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(R.string.action_close),
                            color = LocalBulbTone.current.onContainer,
                        )
                    }
                }
            }
        }
    }
}

/** Height of the fact area; sized to the longest fact so the footer never moves. */
private val TRIVIA_BODY_HEIGHT = 176.dp

@Composable
private fun TriviaArrow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            // Tinted from primary rather than a fixed surface colour, so the control keeps the
            // same weight against the card in both themes.
            .background(LocalBulbTone.current.container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = LocalBulbTone.current.onContainer,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun SoiledNoteScreen(onBack: () -> Unit, onAdjudicateInstead: () -> Unit) {
    ScreenColumn(title = stringResource(R.string.soiled_title), onBack = onBack) {
        Banner(
            colour = FullValueGreen,
            icon = Icons.Filled.CheckCircle,
            headline = stringResource(R.string.soiled_headline),
        )
        TypeCard(stringResource(R.string.soiled_i_title), stringResource(R.string.soiled_i_body))
        TypeCard(stringResource(R.string.soiled_ii_title), stringResource(R.string.soiled_ii_body))
        Section(stringResource(R.string.soiled_why_heading), stringResource(R.string.soiled_explainer))
        Section(stringResource(R.string.soiled_where_heading), stringResource(R.string.soiled_where))

        Notice(HalfValueAmber) {
            Text(
                text = stringResource(R.string.soiled_boundary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedButton(onClick = onAdjudicateInstead) {
                Text(stringResource(R.string.soiled_measure_instead))
            }
        }
        Disclaimer()
    }
}

@Composable
fun MutilatedNoteScreen(
    onBack: () -> Unit,
    onOpenCamera: (MutilatedType, Denomination) -> Unit,
) {
    // Choosing the damage type is the last decision before shooting, so it opens the camera
    // directly rather than making the operator confirm a choice they have just made. The shooting
    // guidance therefore sits above the choice, where it is still read.
    var confirmSerialsFor by rememberSaveable { mutableStateOf<String?>(null) }
    // Asked before the camera opens rather than over the top of it, so the viewfinder is live and
    // ready to shoot the moment it appears. The face value decides the payout and is never
    // inferred, so it has to be answered somewhere; here is the calmer place to answer it.
    var askDenominationFor by rememberSaveable { mutableStateOf<String?>(null) }

    ScreenColumn(title = stringResource(R.string.mutilated_title), onBack = onBack) {
        // The screen runs in the order the operator works: what to do before shooting, then the
        // choice that opens the camera, then the tiers. The tiers are reference — they explain a
        // result that does not exist yet — so they sit after the action rather than in front of it.
        SectionSteps(
            heading = stringResource(R.string.mutilated_before_heading),
            steps = stringArrayResource(R.array.mutilated_shoot_steps).toList(),
            tip = stringResource(R.string.mutilated_shoot_tip),
        )

        Text(
            text = stringResource(R.string.mutilated_pick),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )

        MutilatedType.entries.forEach { type ->
            val opensCamera = NoteHandling.opensCamera(NoteHandling.forMutilated(type))
            TypeChoice(
                // The label comes from resources, not from MutilatedType.label. The enum's label
                // stays as it is because the report writes it, and an audit record wants one
                // stable English string whatever language the operator reads the screen in.
                title = stringResource(
                    when (type) {
                        MutilatedType.PORTION_MISSING -> R.string.mutilated_i_title
                        MutilatedType.MORE_THAN_TWO_PIECES -> R.string.mutilated_ii_title
                        MutilatedType.MISMATCHED -> R.string.mutilated_iii_title
                    },
                ),
                body = when (type) {
                    MutilatedType.PORTION_MISSING -> stringResource(R.string.mutilated_i_body)
                    MutilatedType.MORE_THAN_TWO_PIECES -> stringResource(R.string.mutilated_ii_body)
                    MutilatedType.MISMATCHED -> stringResource(R.string.mutilated_iii_body)
                },
                opensCamera = opensCamera,
                onClick = {
                    when {
                        // The whole treatment of a mismatched note rests on the halves being two
                        // different notes, which only the operator can establish. Ask first.
                        type == MutilatedType.MISMATCHED -> confirmSerialsFor = type.id
                        opensCamera -> askDenominationFor = type.id
                    }
                },
            )
        }

        // A bare heading, no prose: the table says the same thing in a form read at a glance, but
        // it needs a label so it does not read as part of the choices above it.
        Text(
            text = stringResource(R.string.mutilated_tiers_heading),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        TierCaption(stringResource(R.string.tier_fifty_plus))
        TierTable()
        TierCaption(stringResource(R.string.tier_below_fifty))
        BelowFiftyTable()
        Text(
            text = stringResource(R.string.tier_two_piece_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Disclaimer()
    }

    confirmSerialsFor?.let { pendingId ->
        MismatchedConfirmDialog(
            onDismiss = { confirmSerialsFor = null },
            onConfirm = {
                confirmSerialsFor = null
                askDenominationFor = pendingId
            },
        )
    }

    askDenominationFor?.let { pendingId ->
        val pending = MutilatedType.entries.first { it.id == pendingId }
        DenominationDialog(
            onDismiss = { askDenominationFor = null },
            onPick = { denomination ->
                askDenominationFor = null
                onOpenCamera(pending, denomination)
            },
        )
    }
}

/**
 * Asked before a mismatched note is measured.
 *
 * Two halves are worth two half-notes only if they came from two notes. Nothing in a photograph
 * establishes that — it turns on the serial numbers — so the operator confirms it explicitly, and
 * the result records that the confirmation was theirs.
 */
@Composable
private fun MismatchedConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mismatched_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.mismatched_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Notice(HalfValueAmber) {
                    Text(
                        text = stringResource(R.string.mismatched_confirm_check),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(R.string.mismatched_shoot),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.mismatched_confirm_yes)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.mismatched_confirm_no)) }
        },
    )
}

@Composable
private fun DenominationDialog(onDismiss: () -> Unit, onPick: (Denomination) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.denomination_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Selecting here is manual and stays that way — the face value decides the payout
                // and the app must never guess it. But it is not left unchecked either: once the
                // note is in the frame, the same reading that opens the correct-serial-number
                // check on a mismatched note also reads the numeral printed on this one, and the
                // app flags it if the two disagree. This line used to say the value "is not
                // detected automatically," which was only half true and read as an apology for a
                // limitation rather than a description of how the two checks divide the work.
                Text(
                    text = stringResource(R.string.denomination_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                DenominationGroup(stringResource(R.string.denomination_common), Denominations.primary, onPick)
                val rest = Denominations.exchangeable.filterNot { it in Denominations.primary }
                if (rest.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    DenominationGroup(stringResource(R.string.denomination_other), rest, onPick)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun DenominationGroup(
    heading: String,
    denominations: List<Denomination>,
    onPick: (Denomination) -> Unit,
) {
    Text(
        text = heading.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp, start = 2.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        denominations.forEach { d ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onPick(d) }
                    .padding(vertical = 14.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = d.label,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                // Signals the same thing the camera icon does on a mutilation-type card: choosing
                // this opens the camera next, one consistent cue for that action across the app.
                // These rows sit on the same surface as those cards, so they take the same tone.
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = null,
                    tint = LocalCaptureTone.current.onCard,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** A damage type. Types that lead to the camera carry a chevron; the one that does not, does not. */
@Composable
private fun TypeChoice(
    title: String,
    body: String,
    opensCamera: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (opensCamera) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = null,
                tint = LocalCaptureTone.current.onCard,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
            )
        }
    }
}

@Composable
fun ImperfectNoteScreen(onBack: () -> Unit) {
    ScreenColumn(title = stringResource(R.string.imperfect_title), onBack = onBack) {
        Section(stringResource(R.string.imperfect_what_heading), stringResource(R.string.imperfect_body))
        Section(stringResource(R.string.imperfect_happens_heading), stringResource(R.string.imperfect_handling))
        Disclaimer()
    }
}

@Composable
fun SpecialProcedureScreen(onBack: () -> Unit) {
    ScreenColumn(title = stringResource(R.string.special_title), onBack = onBack) {
        Banner(
            colour = RejectRed,
            icon = Icons.Filled.Warning,
            headline = stringResource(R.string.special_badge),
            detail = stringResource(R.string.special_warning),
        )
        Section(stringResource(R.string.special_what_heading), stringResource(R.string.special_body))
        Section(stringResource(R.string.special_todo_heading), stringResource(R.string.special_handling))
        Disclaimer()
    }
}

// ------------------------------------------------------------------ building blocks

@Composable
private fun ScreenColumn(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        if (title != null && onBack != null) TopRow(title, onBack)
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = if (title == null) 24.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CategoryCard(
    title: String,
    subtitle: String,
    badge: String,
    badgeColour: Color,
    onClick: () -> Unit,
) {
    // A coloured edge down the left, in the category's own colour. It carries the identity that
    // the badges used to shout: four quiet cards still read apart at a glance, and the edge is
    // clipped by the card's corner radius so it reads as part of the card rather than a stripe
    // laid over it.
    val edge = LocalVerdictTones.current.of(badgeColour).solid
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .drawBehind { drawRect(color = edge, size = Size(4.dp.toPx(), size.height)) }
            .clickable(onClick = onClick)
            .padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 18.dp),
        // Top-aligned, not centred: with the badge on its own line the card is tall enough that a
        // vertically centred chevron floats beside the subtitle with nothing to relate to.
        verticalAlignment = Alignment.Top,
    ) {
        // The badge sits on its own line rather than beside the title. Sharing a row with it left
        // the badge whatever width the title did not want, which on a 360dp screen was little
        // enough to break "Needs measuring" across three lines, mid-word.
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(2.dp))
            Badge(badge, badgeColour)
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun TypeCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Banner(
    colour: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    headline: String,
    detail: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colour)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
            Spacer(Modifier.size(10.dp))
            Text(headline, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (detail != null) {
            Text(detail, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp)
        }
    }
}

@Composable
internal fun Notice(colour: Color, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colour.copy(alpha = 0.15f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}

@Composable
private fun TierTable() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        TierRow(stringResource(R.string.tier_more_than_80), stringResource(R.string.tier_full), FullValueGreen)
        TierRow(stringResource(R.string.tier_40_to_80), stringResource(R.string.tier_half), HalfValueAmber)
        TierRow(stringResource(R.string.tier_less_than_40), stringResource(R.string.tier_none), RejectRed)
    }
}

/**
 * Rule 8(1): below ₹50 there is no half-value band at all. Shown as its own two-row table rather
 * than a footnote, because a reader who skims the three-band table above and stops will otherwise
 * carry away a ladder that does not apply to a ₹10 note.
 */
@Composable
private fun BelowFiftyTable() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        TierRow(stringResource(R.string.tier_more_than_half), stringResource(R.string.tier_full), FullValueGreen)
        TierRow(stringResource(R.string.tier_half_or_less), stringResource(R.string.tier_none), RejectRed)
    }
}

/** A small label above a tier table, saying which denominations it governs. */
@Composable
private fun TierCaption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TierRow(condition: String, outcome: String, colour: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = condition,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.size(12.dp))
        Badge(outcome, colour)
    }
}

/** A heading over numbered steps, for guidance that is acted on rather than read through. */
@Composable
private fun SectionSteps(heading: String, steps: List<String>, tip: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(heading, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        steps.forEachIndexed { index, step ->
            Row {
                Text(
                    text = "${index + 1}.",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(22.dp),
                )
                Text(
                    text = step,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (tip != null) {
            val label = stringResource(R.string.tip_label)
            val accent = MaterialTheme.colorScheme.primary
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
                        append(label)
                    }
                    append("  ")
                    append(tip)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Section(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(heading, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        Text(
            body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * Where to read about what the app deliberately does not look at. This is reference material a
 * person consults when they choose to, so it sits on the screen they pass through rather than on
 * every result, where it would be noise. What the app does not establish is said next to the
 * payout instead.
 *
 * The address is written out in full rather than hidden behind a word, so it can be read and typed
 * on a device with no browser — and opened here rather than by Compose's default handler, which
 * throws when nothing can service the intent.
 */
@Composable
private fun GenuinenessNotice() {
    val context = LocalContext.current
    val url = stringResource(R.string.security_features_url)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = buildAnnotatedString {
                append(stringResource(R.string.security_features_prompt))
                append(" ")
                val open = LinkAnnotation.Url(
                    url = url,
                    linkInteractionListener = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                )
                withLink(open) {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) {
                        append(url)
                    }
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Disclaimer() {
    Text(
        text = stringResource(R.string.disclaimer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Who wrote the app, how to reach them, and which build is running.
 *
 * Behind the About row at the foot of the home screen rather than printed there. That screen is
 * worked — four categories and a statutory notice — and a credit sitting in the same column as the
 * disclaimer read as though it were part of it. A dialog is also how the app already treats
 * everything else that is read once and dismissed.
 *
 * The version is read from the package exactly as [com.noteadjudicator.report.ReportWriter] reads
 * it, so this dialog and a report saved on the same device can never disagree about which build
 * produced a figure.
 */
@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val unknown = stringResource(R.string.about_version_unknown)
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: unknown
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_heading)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.about_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.about_author),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.about_email),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.about_version, version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun Badge(text: String, colour: Color) {
    // A tint and coloured text, not a filled block. Four saturated blocks on one screen compete
    // with each other and with the verdict card; the meaning survives the quieter treatment.
    val tone = LocalVerdictTones.current.of(colour)
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = tone.onContainer,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tone.container)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

