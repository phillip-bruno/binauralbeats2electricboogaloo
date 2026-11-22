package com.wolfcola.binaural.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Audio focus, used only in the "Pause" mode of "When other audio plays". It behaves like a normal
 * player: a call or other transient focus loss suppresses playback and it resumes afterwards; a
 * permanent loss (another media app starts) pauses. The other modes never take focus.
 */
class FocusController(
    context: Context,
    private val onTransientLoss: () -> Unit,
    private val onLoss: () -> Unit,
    private val onGain: () -> Unit,
) {
    enum class Result { GRANTED, DELAYED, FAILED }

    private val am = context.getSystemService(AudioManager::class.java)
    private var holding = false

    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> onTransientLoss()
            AudioManager.AUDIOFOCUS_LOSS -> { holding = false; onLoss() }
            AudioManager.AUDIOFOCUS_GAIN -> { holding = true; onGain() }
        }
    }

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .setAcceptsDelayedFocusGain(true)
        .setOnAudioFocusChangeListener(listener, Handler(Looper.getMainLooper()))
        .build()

    fun request(): Result {
        if (holding) return Result.GRANTED
        return when (am.requestAudioFocus(request)) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> { holding = true; Result.GRANTED }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> Result.DELAYED
            else -> Result.FAILED
        }
    }

    /**
     * Ask the platform again even if we think we hold focus. Used when the user presses Play
     * while a transient loss keeps us silent (like ExoPlayer's AudioFocusManager).
     */
    fun reclaim(): Result = when (am.requestAudioFocus(request)) {
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> { holding = true; Result.GRANTED }
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> Result.DELAYED
        else -> Result.FAILED
    }

    fun abandon() {
        am.abandonAudioFocusRequest(request)
        holding = false
    }
}
