package com.wolfcola.binaural.playback

import android.content.Context
import android.media.AudioManager

/**
 * Detects phone and VoIP calls from the audio mode. Needs no permission (unlike phone-state
 * APIs). Used when the app does not hold audio focus, so focus loss can't tell us about calls.
 * Registered only while playback is requested.
 */
class CallMonitor(context: Context, private val onChange: () -> Unit) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val executor = context.mainExecutor
    private var registered = false

    var inCall: Boolean = false
        private set

    private val listener = AudioManager.OnModeChangedListener { mode -> update(mode) }

    fun start() {
        if (registered) return
        registered = true
        inCall = isCallMode(am.mode)
        am.addOnModeChangedListener(executor, listener)
    }

    fun stop() {
        if (!registered) return
        registered = false
        am.removeOnModeChangedListener(listener)
        inCall = false
    }

    private fun update(mode: Int) {
        val now = isCallMode(mode)
        if (registered && now != inCall) {
            inCall = now
            onChange()
        }
    }

    companion object {
        fun isCallMode(mode: Int): Boolean = when (mode) {
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_CALL_SCREENING,
            AudioManager.MODE_CALL_REDIRECT,
            AudioManager.MODE_COMMUNICATION_REDIRECT -> true
            else -> false
        }
    }
}
