package com.noteadjudicator

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.ui.AdjudicationScreen
import com.noteadjudicator.ui.HomeScreen
import com.noteadjudicator.ui.ImperfectNoteScreen
import com.noteadjudicator.ui.MutilatedNoteScreen
import com.noteadjudicator.ui.NoteAdjudicatorTheme
import com.noteadjudicator.ui.SoiledNoteScreen
import com.noteadjudicator.ui.ThemeMode
import com.noteadjudicator.ui.SpecialProcedureScreen

/** How long the launch screen is held for, at minimum. */
private const val SPLASH_MINIMUM_MS = 800L

private enum class Screen { HOME, SOILED, MUTILATED, IMPERFECT, SPECIAL, CAMERA }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be installed before super.onCreate, and it swaps the activity over to the real
        // theme once the first frame is ready. On a warm start the first frame is ready almost
        // immediately and the mark is gone before it can be read, so it is held to a floor.
        val splash = installSplashScreen()
        val shownAt = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            SystemClock.uptimeMillis() - shownAt < SPLASH_MINIMUM_MS
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var themeMode by remember { mutableStateOf(ThemeMode.load(context)) }
            NoteAdjudicatorTheme(mode = themeMode) {
                App(
                    themeMode = themeMode,
                    onThemeChange = {
                        themeMode = it
                        ThemeMode.save(context, it)
                    },
                )
            }
        }
    }
}

@Composable
private fun App(themeMode: ThemeMode, onThemeChange: (ThemeMode) -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var declaredType by rememberSaveable { mutableStateOf<String?>(null) }
    var declaredDenomination by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = if (screen == Screen.CAMERA) Screen.MUTILATED else Screen.HOME
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            themeMode = themeMode,
            onThemeChange = onThemeChange,
            onSoiled = { screen = Screen.SOILED },
            onMutilated = { screen = Screen.MUTILATED },
            onImperfect = { screen = Screen.IMPERFECT },
            onSpecial = { screen = Screen.SPECIAL },
        )

        Screen.SOILED -> SoiledNoteScreen(
            onBack = { screen = Screen.HOME },
            onAdjudicateInstead = { screen = Screen.MUTILATED },
        )

        Screen.MUTILATED -> MutilatedNoteScreen(
            onBack = { screen = Screen.HOME },
            onOpenCamera = { type, denomination ->
                declaredType = type.id
                declaredDenomination = denomination.id
                screen = Screen.CAMERA
            },
        )

        Screen.IMPERFECT -> ImperfectNoteScreen(onBack = { screen = Screen.HOME })

        Screen.SPECIAL -> SpecialProcedureScreen(onBack = { screen = Screen.HOME })

        Screen.CAMERA -> AdjudicationScreen(
            declaredType = MutilatedType.entries.firstOrNull { it.id == declaredType },
            initialDenominationId = declaredDenomination,
            onBack = { screen = Screen.MUTILATED },
        )
    }
}
