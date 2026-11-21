package com.wolfcola.binaural.data

import kotlinx.serialization.Serializable

enum class Band(val label: String, val symbol: String) {
    DELTA("Delta", "δ"), THETA("Theta", "θ"), ALPHA("Alpha", "α"), BETA("Beta", "β"), GAMMA("Gamma", "γ");

    companion object {
        fun of(beatHz: Double): Band = when {
            beatHz < 4.0 -> DELTA
            beatHz < 8.0 -> THETA
            beatHz < 13.0 -> ALPHA
            beatHz < 30.0 -> BETA
            else -> GAMMA
        }
    }
}

enum class PresetCategory(val label: String) { SLEEP("Sleep"), MEDITATE("Meditate"), RELAX("Relax"), FOCUS("Focus") }

/** A preset is just parameters. The app never stores or ships rendered audio. */
@Serializable
data class Preset(
    val id: String,
    val name: String,
    val carrierHz: Double,
    val beatHz: Double,
    val description: String = "",
    val recommendedMinutes: Int = 20,
    val category: String = PresetCategory.RELAX.name,
    val gain: Int = DEFAULT_GAIN,
    val builtIn: Boolean = false,
    /** Per-ear gains for user presets (null → [gain]). */
    val leftGain: Int? = null,
    val rightGain: Int? = null,
) {
    val leftHz: Double get() = carrierHz
    val rightHz: Double get() = carrierHz + beatHz
    /** Band of the beat magnitude: a preset can have the higher tone in either ear. */
    val band: Band get() = Band.of(kotlin.math.abs(beatHz))
}

const val DEFAULT_GAIN = 40
const val DEFAULT_PRESET_ID = "healing"

object Presets {
    private fun p(id: String, name: String, carrier: Double, beat: Double, min: Int, cat: PresetCategory, desc: String) =
        Preset(id, name, carrier, beat, desc, min, cat.name, DEFAULT_GAIN, builtIn = true)

    val builtIn: List<Preset> = listOf(
        // From the original mockup: left 55.96 Hz, right 54.33 Hz (1.63 Hz delta), gain 50 per ear.
        Preset(
            "super_deep_sleep", "Super Deep Sleep", carrierHz = 55.96, beatHz = 54.33 - 55.96,
            description = "A very slow delta beat on a very low carrier, intended for deep sleep.",
            recommendedMinutes = 60, category = PresetCategory.SLEEP.name, gain = 50, builtIn = true,
        ),
        p("deep_sleep", "Deep Sleep", 174.0, 2.0, 60, PresetCategory.SLEEP, "A slow delta beat on a low, soft carrier, intended for deep sleep."),
        p("sleep", "Sleep", 200.0, 3.0, 45, PresetCategory.SLEEP, "A delta beat intended for the start of sleep."),
        p("lucid", "Lucid Dreaming", 220.0, 5.0, 30, PresetCategory.SLEEP, "A theta beat linked to the hypnagogic state."),
        p("nap", "Power Nap", 200.0, 6.0, 20, PresetCategory.SLEEP, "A light theta beat for a short rest."),
        p("deep_meditation", "Deep Meditation", 136.1, 4.0, 30, PresetCategory.MEDITATE, "A low theta beat on the 136.1 Hz \"Om\" carrier."),
        p("meditation", "Meditation", 432.0, 6.0, 20, PresetCategory.MEDITATE, "A theta beat on a 432 Hz carrier."),
        p("healing", "Healing", 528.0, 7.83, 25, PresetCategory.MEDITATE, "A 7.83 Hz (Schumann) beat on a 528 Hz carrier. It is intended for calm recovery."),
        p("schumann", "Schumann Resonance", 200.0, 7.83, 20, PresetCategory.MEDITATE, "A 7.83 Hz beat on a comfortable 200 Hz carrier."),
        p("anxiety", "Anxiety Relief", 396.0, 8.0, 20, PresetCategory.RELAX, "A low alpha beat on a 396 Hz carrier. It may help you relax."),
        p("relax", "Relaxation", 250.0, 10.0, 20, PresetCategory.RELAX, "A standard 10 Hz alpha beat for relaxation."),
        p("creativity", "Creativity", 417.0, 7.0, 25, PresetCategory.RELAX, "A beat at the border of theta and alpha, linked to relaxed, open thinking."),
        p("focus", "Focus", 300.0, 14.0, 25, PresetCategory.FOCUS, "A low beta (SMR) beat for calm concentration."),
        p("study", "Study", 400.0, 18.0, 50, PresetCategory.FOCUS, "A beta beat for alert study sessions."),
        p("energy", "Energy", 350.0, 20.0, 15, PresetCategory.FOCUS, "A higher beta beat for alertness."),
        p("gamma", "Peak Focus", 400.0, 40.0, 15, PresetCategory.FOCUS, "A 40 Hz gamma beat. You hear beats above approximately 30 Hz only faintly."),
    )

    fun byId(id: String?, user: List<Preset> = emptyList()): Preset? =
        builtIn.firstOrNull { it.id == id } ?: user.firstOrNull { it.id == id }

    val default: Preset get() = byId(DEFAULT_PRESET_ID)!!
}
