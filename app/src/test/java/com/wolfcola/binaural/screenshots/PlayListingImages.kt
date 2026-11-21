package com.wolfcola.binaural.screenshots

import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.BeatVisualizer
import com.wolfcola.binaural.ui.main.MainScreen
import com.wolfcola.binaural.ui.main.rememberHaptics
import com.wolfcola.binaural.ui.settings.SettingsScreen
import com.wolfcola.binaural.ui.sheets.PresetsSheet
import com.wolfcola.binaural.ui.sheets.SleepTimerSheet
import com.wolfcola.binaural.ui.theme.BinauralTheme
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the Google Play listing images from the real Compose UI. Run with
 * `./gradlew :app:testDebugUnitTest -Pscreenshots`; output goes to app/build/play-listing/.
 *
 * Methods run in name order: the raw app screens (a*) come first because the captioned
 * 1080x1920 frames (b*) embed them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = RAW_QUALIFIERS)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PlayListingImages {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val out = File(System.getProperty("binaural.screenshots.dir") ?: "build/play-listing")
    private fun file(name: String) = File(out, name).apply { parentFile?.mkdirs() }.absolutePath

    private val base = AppSettings(dynamicColor = false, disclaimerAccepted = true, haptics = false)
    private val healing = SoundState.from(Presets.byId("healing")!!)
    private val superDeep = SoundState.from(Presets.byId("super_deep_sleep")!!)

    private fun shoot(name: String, settleMs: Long = 1_500, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false // the visualizer animates forever
        compose.setContent {
            BinauralTheme(dynamicColor = false, pureBlack = true, accentArgb = base.accentArgb) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(settleMs)
        captureScreenRoboImage(file(name))
    }

    @Composable
    private fun Main(settings: AppSettings, sound: SoundState, timerMs: Long? = null) = MainScreen(
        settings = settings, sound = sound, playing = true, audible = true, timerRemainingMs = timerMs,
        headphones = true, onSound = {}, onEdit = {}, onPlayToggle = {}, onPresets = {}, onTimer = {}, onSettings = {},
    )

    // ---- Raw app screens (1176x2352, 2:1) -------------------------------------------------------

    @Test fun a1_main() = shoot("raw/01-main-healing.png") { Main(base, healing) }

    @Test fun a2_leftRight() = shoot("raw/02-left-right.png") {
        Main(base.copy(freqMode = FreqMode.INDEPENDENT.name), superDeep, timerMs = 42 * 60_000L + 10_000L)
    }

    @Test fun a3_presets() = shoot("raw/03-presets.png", settleMs = 3_000) {
        Main(base, healing)
        PresetsSheet(
            userPresets = emptyList(), activeId = "healing", launchId = "healing", haptics = rememberHaptics(false),
            onApply = {}, onSetLaunch = {}, onSaveCurrent = {}, onDelete = {}, onRename = {}, onDismiss = {},
        )
    }

    @Test fun a4_timer() = shoot("raw/04-sleep-timer.png", settleMs = 3_000) {
        Main(base, superDeep)
        SleepTimerSheet(
            remainingMs = null, lastMinutes = 30, fadeSeconds = 30, presetMinutes = 60,
            onStart = { _, _ -> }, onCancel = {}, onDismiss = {},
        )
    }

    @Test fun a5_settings() = shoot("raw/05-settings.png") {
        SettingsScreen(s = base, versionName = "1.0.0", onUpdate = {}, onBack = {})
    }

    // ---- Captioned listing screenshots (1080x1920, 9:16) ---------------------------------------

    @Config(qualifiers = FRAME_QUALIFIERS)
    @Test fun b_frames() {
        val frames = listOf(
            Triple("01-main-healing", "Real-time binaural beats", "The app makes every tone live on your phone. Nothing is pre-recorded."),
            Triple("02-left-right", "Control each ear", "Set the frequency and gain for the left and right ear."),
            Triple("03-presets", "16 presets", "Sleep, meditation, relaxation and focus. Save your own presets too."),
            Triple("04-sleep-timer", "Sleep timer", "The sound fades out slowly and then stops."),
            Triple("05-settings", "Pure black design", "Adjust step size, ranges, colors and more."),
        )
        val shots = frames.map { (name, _, _) ->
            BitmapFactory.decodeFile(file("raw/$name.png"))?.asImageBitmap()
                ?: error("Missing raw/$name.png: run the whole class, not only b_frames")
        }
        var index by mutableIntStateOf(0) // one setContent per activity: switch frames by state
        compose.setContent {
            val (_, title, subtitle) = frames[index]
            val shot = shots[index]
            BinauralTheme(dynamicColor = false, pureBlack = true, accentArgb = base.accentArgb) {
                Frame(title, subtitle) {
                    Image(
                        shot, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(shot.width / shot.height.toFloat())
                            .clip(RoundedCornerShape(24.dp))
                            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(24.dp)),
                    )
                }
            }
        }
        for (i in frames.indices) {
            index = i
            compose.waitForIdle()
            captureScreenRoboImage(file("phone-screenshots/${frames[i].first}.png"))
        }
    }

    @Composable
    private fun Frame(title: String, subtitle: String, shot: @Composable () -> Unit) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(36.dp))
            Text(
                title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                subtitle, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) { shot() }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ---- App icon (512x512) and feature graphic (1024x500) -------------------------------------

    @Config(qualifiers = "w512dp-h512dp-mdpi")
    @Test fun c_icon() {
        compose.setContent {
            // Full-bleed square: Play applies its own rounded mask. Shows the centre 72x72 of the
            // 108x108 adaptive-icon canvas, as a launcher does.
            Canvas(Modifier.fillMaxSize().background(Color.Black)) { drawLauncherWaves(cropTo = 72f) }
        }
        compose.waitForIdle()
        captureScreenRoboImage(file("app-icon-512.png"))
    }

    @Config(qualifiers = "w1024dp-h500dp-mdpi")
    @Test fun d_featureGraphic() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BinauralTheme(dynamicColor = false, pureBlack = true, accentArgb = base.accentArgb) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    BeatVisualizer(
                        healing, playing = true,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        modifier = Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, bottom = 96.dp),
                    ) {
                        Canvas(
                            Modifier
                                .size(200.dp)
                                .clip(RoundedCornerShape(44.dp))
                                .border(BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(44.dp))
                        ) { drawLauncherWaves(cropTo = 72f) }
                        Column {
                            Text(
                                "Binaural Meditation", style = MaterialTheme.typography.displayMedium.copy(fontFamily = null),
                                fontWeight = FontWeight.SemiBold, color = Color.White,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Live binaural beats for sleep, meditation and focus.",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage(file("feature-graphic-1024x500.png"))
    }
}

/** The two waves of res/drawable/ic_launcher_foreground.xml, drawn from the same path data. */
private fun DrawScope.drawLauncherWaves(cropTo: Float) {
    val s = size.minDimension / cropTo
    val offset = (108f - cropTo) / 2f
    scale(s, s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
        translate(-offset, -offset) {
            drawPath(
                PathParser().parsePathString("M30,54 C36,40 42,40 48,54 S60,68 66,54 S72,44 78,54").toPath(),
                Color(0xFFB4C5FF), style = Stroke(width = 4f, cap = StrokeCap.Round),
            )
            drawPath(
                PathParser().parsePathString("M30,54 C37,44 43,44 50,54 S62,64 69,54 S74,48 78,54").toPath(),
                Color(0xFFFFC94D), alpha = 0.8f, style = Stroke(width = 3f, cap = StrokeCap.Round),
            )
        }
    }
}

private const val RAW_QUALIFIERS = "w392dp-h784dp-xxhdpi"
private const val FRAME_QUALIFIERS = "w360dp-h640dp-xxhdpi"
