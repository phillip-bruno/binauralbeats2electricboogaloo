package com.wolfcola.binaural.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.wolfcola.binaural.R
import com.wolfcola.binaural.audio.BinauralEngine
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.data.SettingsRepository
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.format.formatHz
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Media3 facade over [BinauralEngine]: gives us the media notification, lock-screen and
 * Bluetooth/headset controls, and lets Media3 manage the mediaPlayback foreground service.
 * Exposes a single, non-seekable, dynamic media item. Must be used on the main thread.
 */
@OptIn(UnstableApi::class)
class BinauralPlayer(
    private val context: Context,
    private val engine: BinauralEngine,
    private val sounds: SoundController,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) : SimpleBasePlayer(Looper.getMainLooper()) {

    /** READY (notification shown) vs IDLE (stopped, no notification). */
    private var active = false
    private var requestedPlaying = false
    private var timerText: String? = null
    private var noisyRegistered = false
    /** playWhenReady stays true but audio is held back (call / delayed focus). */
    private var focusSuppressed = false
    private var error: PlaybackException? = null

    private val _requested = MutableStateFlow(false)
    /** What the play/pause button should show (true also while suppressed by a call). */
    val requested: StateFlow<Boolean> = _requested.asStateFlow()

    private val focus = FocusController(
        context,
        onTransientLoss = {
            if (requestedPlaying && !focusSuppressed) {
                focusSuppressed = true
                engine.pause()
                updateNoisyReceiver()
                invalidateState()
            }
        },
        onLoss = { if (requestedPlaying) pauseInternal() },
        onGain = {
            if (requestedPlaying && focusSuppressed) {
                focusSuppressed = false
                engine.play()
                updateNoisyReceiver()
                invalidateState()
            }
        },
    )

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && requestedPlaying) {
                engine.muteNow()
                requestedPlaying = false
                focusSuppressed = false
                focus.abandon()
                updateNoisyReceiver()
                invalidateState()
            }
        }
    }

    init {
        engine.listener = object : BinauralEngine.Listener {
            override fun onTimerFinished() = stopInternal()
            override fun onEngineError() {
                requestedPlaying = false
                focusSuppressed = false
                active = false
                error = PlaybackException("Audio output failed", null, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED)
                focus.abandon()
                updateNoisyReceiver()
                invalidateState()
            }
        }
        // Refresh metadata only on settled (debounced) changes.
        scope.launch {
            combine(sounds.settledSound, settings.settings) { s, _ -> s }.collect { invalidateState() }
        }
    }

    /** Called ~1/min by the sleep timer UI/clock to refresh the notification subtitle. */
    fun setTimerText(text: String?) {
        if (text == timerText) return
        timerText = text
        invalidateState()
    }

    override fun getState(): State {
        val s = sounds.settledSound.value
        val item = MediaItemData.Builder(MEDIA_ID)
            .setMediaItem(MediaItem.Builder().setMediaId(MEDIA_ID).build())
            .setMediaMetadata(metadata(s))
            .setIsSeekable(false)
            .setIsDynamic(true)
            .build()
        _requested.value = requestedPlaying
        return State.Builder()
            .setPlayerError(error)
            .setPlaybackSuppressionReason(
                if (focusSuppressed) Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
                else Player.PLAYBACK_SUPPRESSION_REASON_NONE
            )
            .setAvailableCommands(COMMANDS)
            .setPlaylist(listOf(item))
            .setPlayWhenReady(requestedPlaying, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (active) Player.STATE_READY else Player.STATE_IDLE)
            .build()
    }

    private fun metadata(s: SoundState?): MediaMetadata {
        val user = settings.settings.value?.userPresets.orEmpty()
        val preset = Presets.byId(s?.presetId, user)
        val title = preset?.name ?: context.getString(R.string.custom_sound)
        val subtitle = if (s == null) "" else buildString {
            append(formatHz(s.leftHz, 2)).append(" / ").append(formatHz(s.rightHz, 2))
            append(" · beat ").append(formatHz(kotlin.math.abs(s.beatHz), 2))
        }
        return MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(timerText ?: subtitle)
            .setAlbumTitle(subtitle)
            .setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
    }

    private val artwork: ByteArray by lazy {
        context.resources.openRawResource(R.raw.artwork).use { it.readBytes() }
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) playInternal() else pauseInternal()
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        error = null
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        stopInternal()
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()

    // Playback resumption sets our single item back; nothing to load.
    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<*> = Futures.immediateVoidFuture()

    private fun playInternal() {
        // Cold start via media button / resumption: wait for the saved sound before playing.
        if (sounds.sound.value == null) {
            scope.launch {
                val s = settings.settings.filterNotNull().first()
                sounds.initIfNeeded(s.launchSound())
                playInternal()
            }
            return
        }
        error = null
        val mix = settings.settings.value?.mixWithOthers ?: false
        when (focus.request(mix)) {
            FocusController.Result.GRANTED -> {
                focusSuppressed = false
                engine.play()
            }
            // Keep playWhenReady (so Media3 keeps the foreground service) and wait for GAIN.
            FocusController.Result.DELAYED -> focusSuppressed = true
            FocusController.Result.FAILED -> {
                // Refused (e.g. during a call): end cleanly so a media-button start can't hang the FGS.
                stopInternal()
                return
            }
        }
        active = true
        requestedPlaying = true
        updateNoisyReceiver()
        invalidateState()
    }

    private fun pauseInternal() {
        requestedPlaying = false
        focusSuppressed = false
        focus.abandon()
        engine.pause()
        updateNoisyReceiver()
        invalidateState()
    }

    private fun stopInternal() {
        engine.pause()
        focusSuppressed = false
        requestedPlaying = false
        active = false
        timerText = null
        engine.cancelTimer()
        focus.abandon()
        updateNoisyReceiver()
        invalidateState()
    }

    private fun updateNoisyReceiver() {
        val listening = requestedPlaying && !focusSuppressed
        if (listening && !noisyRegistered) {
            context.registerReceiver(
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                Context.RECEIVER_NOT_EXPORTED,
            )
            noisyRegistered = true
        } else if (!listening && noisyRegistered) {
            context.unregisterReceiver(noisyReceiver)
            noisyRegistered = false
        }
    }

    companion object {
        const val MEDIA_ID = "binaural"
        private val COMMANDS = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_PREPARE,
                Player.COMMAND_STOP,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_METADATA,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_RELEASE,
            )
            .build()
    }
}
