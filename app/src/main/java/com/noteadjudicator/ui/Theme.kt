package com.noteadjudicator.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color

/**
 * Verdict colours. These are the ONLY saturated colours in the app.
 *
 * The brand colour is deliberately not one of them. When the brand was green and full value was
 * also green, the payout — the one thing on the screen that should be unmistakable — was the same
 * colour as the chrome around it. Reserving green, amber and red for full / half / rejected makes
 * the verdict card the loudest thing on screen by construction rather than by luck.
 *
 * Deepened from the stock Tailwind values they started as: a screen full of 600-weight Tailwind
 * hues reads as a template, and these sit better against a warm-neutral ink.
 */
val FullValueGreen = Color(0xFF1E7A4C)
val HalfValueAmber = Color(0xFFB07B2E)
val RejectRed = Color(0xFFA33F3F)

/** Neither good nor bad: an imperfect note is a judgement for the bank, not an outcome. */
val NeutralSlate = Color(0xFF5B6577)

/**
 * The trivia bulb, which is a picture of a lit bulb rather than a status.
 *
 * Brighter and warmer than [HalfValueAmber] on purpose. Amber means "needs measuring" everywhere
 * else in this app, and a dim ochre circle in the corner would read as a warning; a lit-filament
 * yellow reads as the object it depicts.
 */
val BulbYellow = Color(0xFFF7BE3A)
val OnBulb = Color(0xFF3A2A05)

/**
 * The bulb's colour in the roles the trivia sheet needs it: the filled badge, the quiet arrow
 * buttons, and text on a surface.
 *
 * [VerdictTone.onContainer] is theme-aware for a reason worth stating: #F7BE3A on the dark sheet
 * is bright and legible, but the same yellow as text on a white sheet is close to unreadable, so
 * the light appearance drops to a deep amber. The filled badge keeps the true yellow in both,
 * because dark ink on a yellow disc is legible either way.
 */
val LocalBulbTone = staticCompositionLocalOf {
    VerdictTone(BulbYellow, Color(0xFFFAF0D6), Color(0xFF8A6100))
}

private val LightBulb = VerdictTone(BulbYellow, Color(0xFFFAF0D6), Color(0xFF8A6100))
private val DarkBulb = VerdictTone(BulbYellow, Color(0xFF2E2718), Color(0xFFF7BE3A))

/**
 * The capture green, and the roles it is used in.
 *
 * It predates the indigo palette and is kept deliberately: over a live camera preview it separates
 * from more scenes than any other accent. It now marks one thing consistently — the path to the
 * camera — so the frame's corner brackets, the selected denomination chip and the camera cue on a
 * mutilation type card all carry it.
 *
 * [onCard] is theme-aware for the same reason the bulb's ink is. #4ADE80 on the dark card reaches
 * 9.2:1, but on the light theme's #EEF0F4 card it falls to 1.5:1 and disappears, so the light
 * appearance drops to a deep green at 5.7:1. Anything drawn over the camera preview uses [bright]
 * in both appearances, because that surface is dark whatever the app's theme is.
 */
data class CaptureTone(val bright: Color, val onBright: Color, val onCard: Color)

val CaptureGreen = Color(0xFF4ADE80)
val OnCaptureGreen = Color(0xFF04240F)
private val LightCapture = CaptureTone(CaptureGreen, OnCaptureGreen, Color(0xFF146C38))
private val DarkCapture = CaptureTone(CaptureGreen, OnCaptureGreen, CaptureGreen)
val LocalCaptureTone = staticCompositionLocalOf { DarkCapture }

val ScaleLine = Color(0xB3FFFFFF)
val ScaleLineFaint = Color(0x40FFFFFF)

/** A verdict colour in the three roles it plays: a filled card, a quiet badge, that badge's text. */
data class VerdictTone(val solid: Color, val container: Color, val onContainer: Color)

/**
 * The three tones for the current appearance.
 *
 * A badge is a tint plus coloured text rather than a filled block: on a screen with four category
 * cards, four saturated blocks compete with each other and with the verdict. The meaning survives
 * the quieter treatment; the shouting does not.
 */
data class VerdictTones(
    val full: VerdictTone,
    val half: VerdictTone,
    val reject: VerdictTone,
    val neutral: VerdictTone,
) {
    /**
     * Anything unrecognised resolves to the NEUTRAL tone, never to reject. An earlier version fell
     * through to red and painted the imperfect-note badge — "Bank decides" — as though the claim
     * had been refused.
     */
    fun of(solid: Color): VerdictTone = when (solid) {
        FullValueGreen -> full
        HalfValueAmber -> half
        RejectRed -> reject
        else -> neutral
    }
}

private val LightTones = VerdictTones(
    full = VerdictTone(FullValueGreen, Color(0xFFE2EFE7), Color(0xFF1B5C3B)),
    half = VerdictTone(HalfValueAmber, Color(0xFFF6EBD9), Color(0xFF8A5A16)),
    reject = VerdictTone(RejectRed, Color(0xFFF6E3E1), Color(0xFF8E2F26)),
    neutral = VerdictTone(NeutralSlate, Color(0xFFE9EBEF), Color(0xFF4A5364)),
)

private val DarkTones = VerdictTones(
    full = VerdictTone(FullValueGreen, Color(0xFF163527), Color(0xFF6FD69B)),
    half = VerdictTone(HalfValueAmber, Color(0xFF33281A), Color(0xFFE0A94F)),
    reject = VerdictTone(RejectRed, Color(0xFF341F1F), Color(0xFFE08585)),
    neutral = VerdictTone(NeutralSlate, Color(0xFF232936), Color(0xFFAAB3C4)),
)

val LocalVerdictTones = staticCompositionLocalOf { LightTones }

/**
 * Indigo, not green. Green on a currency app is both a cliché and the wrong one — that is American
 * money; Indian notes are stone, saffron, lavender and chocolate, and the Reserve Bank's own tools
 * present in blue. Indigo also leaves the traffic-light trio free to mean only the verdict.
 */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF92AEF5),
    onPrimary = Color(0xFF0E1E4A),
    primaryContainer = Color(0xFF24356E),
    onPrimaryContainer = Color(0xFFC7D5FF),
    surface = Color(0xFF12161F),
    onSurface = Color(0xFFECEEF3),
    surfaceVariant = Color(0xFF1B2130),
    onSurfaceVariant = Color(0xFFA6ACBB),
    surfaceContainerHigh = Color(0xFF1E2432),
    outlineVariant = Color(0xFF2A3140),
    background = Color(0xFF12161F),
    onBackground = Color(0xFFECEEF3),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F4FA8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDEE6FB),
    onPrimaryContainer = Color(0xFF17255C),
    surface = Color(0xFFFAFAFB),
    onSurface = Color(0xFF191C22),
    // Material's default surfaceVariant is a lavender tint; the cards want a neutral that carries
    // a trace of the same warmth as the ink.
    surfaceVariant = Color(0xFFEEF0F4),
    onSurfaceVariant = Color(0xFF565D6B),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFDDE1E8),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF191C22),
)

@Composable
fun NoteAdjudicatorTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // The window draws edge to edge, so the status and navigation bar icons have to be told which
    // way to go. Left alone they follow the phone's setting, which is wrong the moment the app's
    // appearance is overridden away from it.
    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = (view.context as Activity).window
        SideEffect {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(
        LocalVerdictTones provides if (dark) DarkTones else LightTones,
        LocalBulbTone provides if (dark) DarkBulb else LightBulb,
        LocalCaptureTone provides if (dark) DarkCapture else LightCapture,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            content = content,
        )
    }
}
