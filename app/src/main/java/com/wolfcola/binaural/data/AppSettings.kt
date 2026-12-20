package com.wolfcola.binaural.data

import kotlinx.serialization.Serializable

/** How the main screen controls frequencies. Stored as a string for forward compatibility. */
enum class FreqMode { CARRIER_BEAT, INDEPENDENT;
    companion object { fun parse(s: String) = entries.firstOrNull { it.name == s } ?: CARRIER_BEAT }
}

/**
 * What the beats do when another app plays audio (an audiobook, music, a video). Binaural beats
 * are often layered under other audio, so the default is to keep playing.
 */
enum class OtherAudio { KEEP, LOWER, PAUSE;
    companion object { fun parse(s: String) = entries.firstOrNull { it.name == s } ?: KEEP }
}

/** The live sound: what the engine is (or would be) playing. */
@Serializable
data class SoundState(
    val leftHz: Double,
    val rightHz: Double,
    val leftGain: Int = DEFAULT_GAIN,
    val rightGain: Int = DEFAULT_GAIN,
    val presetId: String? = null,
) {
    /** Carrier = the lower ear; beat magnitude = abs(beatHz). */
    val carrierHz: Double get() = minOf(leftHz, rightHz)
    val beatHz: Double get() = rightHz - leftHz

    companion object {
        fun from(p: Preset) = SoundState(p.leftHz, p.rightHz, p.leftGain ?: p.gain, p.rightGain ?: p.gain, p.id)
    }
}

const val LAUNCH_LAST_USED = "__last__"

@Serializable
data class AppSettings(
    // Launch / presets
    val launchPresetId: String = DEFAULT_PRESET_ID,
    val lastSound: SoundState? = null,
    val userPresets: List<Preset> = emptyList(),

    // Control tuning
    val freqMode: String = FreqMode.CARRIER_BEAT.name,
    val stepHz: Double = 0.1,
    val decimals: Int = 2,
    val freqMin: Double = 20.0,
    val freqMax: Double = 1500.0,
    val beatMin: Double = 0.5,
    val beatMax: Double = 40.0,
    val lockBeat: Boolean = false,
    val linkGain: Boolean = true,
    val haptics: Boolean = true,

    // Visual tweaks
    val dynamicColor: Boolean = true,
    val pureBlack: Boolean = true,
    val accentArgb: Long = 0xFFB4C5FFL,
    val showVisualizer: Boolean = true,
    val largeReadout: Boolean = false,

    // Playback
    // Replaces the old `mixWithOthers` boolean; that key is ignored when old settings load.
    val otherAudio: String = OtherAudio.KEEP.name,
    val timerMinutes: Int = 30,
    val timerFadeSeconds: Int = 30,

    val disclaimerAccepted: Boolean = false,
) {
    val mode: FreqMode get() = FreqMode.parse(freqMode)
    val otherAudioMode: OtherAudio get() = OtherAudio.parse(otherAudio)

    /**
     * The sound to load at launch: chosen preset, or last used. Like picking a preset in the app,
     * a built-in keeps your last volume; your own presets restore their saved gains.
     */
    fun launchSound(): SoundState {
        if (launchPresetId == LAUNCH_LAST_USED) lastSound?.let { return it }
        val preset = Presets.byId(launchPresetId, userPresets) ?: Presets.default
        val sound = SoundState.from(preset)
        val last = lastSound
        return if (preset.builtIn && last != null) sound.copy(leftGain = last.leftGain, rightGain = last.rightGain) else sound
    }
}
