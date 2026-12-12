package com.wolfcola.binaural

import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.playback.PlaybackService
import com.wolfcola.binaural.ui.AppActions
import com.wolfcola.binaural.ui.AppContent
import com.wolfcola.binaural.ui.PlaybackUi
import com.wolfcola.binaural.ui.theme.BinauralTheme

class MainActivity : ComponentActivity() {

    private val container get() = (application as BinauralApp).container

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Boolean? = null
    private var connectRetries = 0
    private val versionName: String by lazy { packageManager.getPackageInfo(packageName, 0).versionName ?: "" }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the (black) splash until settings + launch preset are loaded: no flicker.
        splash.setKeepOnScreenCondition { container.sounds.sound.value == null }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        setContent { App() }
    }

    override fun onStart() {
        super.onStart()
        // Connect after the first frame so it never competes with startup.
        window.decorView.post { connectController() }
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onStop()
    }

    private fun connectController() {
        if (controllerFuture != null || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (this@MainActivity.controller === controller) {
                        this@MainActivity.controller = null
                        controllerFuture = null
                    }
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener({
            if (controllerFuture !== future) return@addListener
            val c = runCatching { future.get() }.getOrNull()
            controller = c
            if (c == null) {
                // Connection failed: allow the next tap (or this pending one) to retry once.
                controllerFuture = null
                val retry = pendingPlay
                pendingPlay = null
                if (retry != null && connectRetries++ < 1) { pendingPlay = retry; connectController() }
                return@addListener
            }
            connectRetries = 0
            pendingPlay?.let { pendingPlay = null; setPlaying(it) }
        }, ContextCompat.getMainExecutor(this))
    }

    /** All play/pause goes through the MediaController so Media3 runs the foreground service. */
    private fun setPlaying(play: Boolean) {
        val c = controller
        if (c == null) {
            pendingPlay = play
            connectController()
            return
        }
        if (play) {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        } else {
            c.pause()
        }
    }

    /** The UI's way into the app: settings, sound, play/pause and the sleep timer. */
    private val actions = object : AppActions {
        override fun updateSettings(transform: (AppSettings) -> AppSettings) = container.settings.update(transform)
        override fun setSound(sound: SoundState, glide: Boolean) = container.sounds.update(sound, glide)
        override fun setPlaying(play: Boolean) = this@MainActivity.setPlaying(play)
        override fun startTimer(minutes: Int, fadeSeconds: Int) = container.sleepTimer.start(minutes, fadeSeconds)
        override fun cancelTimer() = container.sleepTimer.cancel()
    }

    @Composable
    private fun App() {
        val settings by container.settings.settings.collectAsStateWithLifecycle()
        val sound by container.sounds.sound.collectAsStateWithLifecycle()
        val s = settings ?: return
        val current = sound ?: return
        val audible by container.engine.playing.collectAsStateWithLifecycle()
        val requested by container.player.requested.collectAsStateWithLifecycle()
        val remaining by container.sleepTimer.remainingMs.collectAsStateWithLifecycle()
        val headphones by container.outputs.headphonesConnected.collectAsStateWithLifecycle()
        BinauralTheme(dynamicColor = s.dynamicColor, pureBlack = s.pureBlack, accentArgb = s.accentArgb) {
            // Compose 1.13 clickables play UI click sounds; silence them for headphone listening.
            // (Dialogs/sheets are separate windows and wrap themselves too.)
            SoundEffectOnInteraction(enabled = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AppContent(
                        s = s,
                        sound = current,
                        playback = PlaybackUi(requested, audible, remaining, headphones),
                        versionName = versionName,
                        actions = actions,
                    )
                }
            }
        }
    }
}
