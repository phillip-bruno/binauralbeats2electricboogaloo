package com.wolfcola.binaural.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper

/**
 * Tells whether another app is playing audio, for "Lower beats". Uses the playback-activity
 * callback (no permission): the system reports every *active* player on the device, anonymised,
 * including our own. We can't tell players apart, so we count the relevant ones and subtract our
 * own track ([ownActive]). Changes are debounced so short sounds and player restarts don't make
 * the beat volume flap. Event-driven and registered only in LOWER mode while playing.
 */
class OtherAudioMonitor(
    context: Context,
    private val ownActive: () -> Boolean,
    private val onChange: () -> Unit,
) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var registered = false
    private var pending: Boolean? = null

    var otherActive: Boolean = false
        private set

    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) = evaluate(configs)
    }

    private val commit = Runnable {
        val value = pending ?: return@Runnable
        pending = null
        if (registered && value != otherActive) {
            otherActive = value
            onChange()
        }
    }

    fun start() {
        if (registered) return
        registered = true
        otherActive = count(am.activePlaybackConfigurations) > own()
        am.registerAudioPlaybackCallback(callback, main)
    }

    fun stop() {
        if (!registered) return
        registered = false
        am.unregisterAudioPlaybackCallback(callback)
        main.removeCallbacks(commit)
        pending = null
        otherActive = false
    }

    /** One-shot check that works whether or not the monitor is registered. */
    fun otherActiveNow(): Boolean = count(am.activePlaybackConfigurations) > own()

    /** Re-check now, e.g. after our own track started or stopped. */
    fun refresh() {
        if (registered) evaluate(am.activePlaybackConfigurations)
    }

    private fun evaluate(configs: List<AudioPlaybackConfiguration>) {
        if (!registered) return
        val value = count(configs) > own()
        if (value == otherActive) {
            main.removeCallbacks(commit)
            pending = null
            return
        }
        if (pending != value) {
            pending = value
            main.removeCallbacks(commit)
            main.postDelayed(commit, DEBOUNCE_MS)
        }
    }

    private fun own(): Int = if (ownActive()) 1 else 0

    private fun count(configs: List<AudioPlaybackConfiguration>): Int =
        configs.count { it.audioAttributes.usage in COUNTED_USAGES }

    companion object {
        private const val DEBOUNCE_MS = 300L
        private val COUNTED_USAGES = setOf(
            AudioAttributes.USAGE_MEDIA,
            AudioAttributes.USAGE_UNKNOWN, // MediaPlayer without attributes; routed as media
            AudioAttributes.USAGE_GAME,
            AudioAttributes.USAGE_ASSISTANT,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
        )
    }
}
