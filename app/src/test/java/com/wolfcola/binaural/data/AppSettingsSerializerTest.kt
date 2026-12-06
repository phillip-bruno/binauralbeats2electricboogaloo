package com.wolfcola.binaural.data

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class AppSettingsSerializerTest {
    @Test fun roundTrip() = runTest {
        val s = AppSettings(
            launchPresetId = "focus", freqMode = FreqMode.INDEPENDENT.name, stepHz = 1.0,
            userPresets = listOf(Preset("u1", "Mine", 210.0, 4.5)),
            lastSound = SoundState(55.96, 54.33, 50, 50),
        )
        val out = ByteArrayOutputStream()
        AppSettingsSerializer.writeTo(s, out)
        assertEquals(s, AppSettingsSerializer.decode(out.toByteArray()))
    }

    @Test fun oldMixWithOthersKeyIsIgnoredAndDefaultIsKeepPlaying() {
        for (old in listOf("true", "false")) {
            val s = AppSettingsSerializer.decode("""{"mixWithOthers":$old,"stepHz":1.0}""".toByteArray())
            assertEquals(OtherAudio.KEEP, s.otherAudioMode)
            assertEquals(1.0, s.stepHz, 0.0)
        }
    }

    @Test fun otherAudioRoundTripsAndUnknownFallsBack() = runTest {
        for (m in OtherAudio.entries) {
            val out = ByteArrayOutputStream()
            AppSettingsSerializer.writeTo(AppSettings(otherAudio = m.name), out)
            assertEquals(m, AppSettingsSerializer.decode(out.toByteArray()).otherAudioMode)
        }
        assertEquals(OtherAudio.KEEP, AppSettings(otherAudio = "SOMETHING_NEW").otherAudioMode)
    }

    @Test fun emptyFileGivesDefaults() = assertEquals(AppSettings(), AppSettingsSerializer.decode(ByteArray(0)))

    @Test fun unknownKeysAndBadEnumsAreTolerated() {
        val s = AppSettingsSerializer.decode("""{"futureField":1,"freqMode":"SOMETHING_NEW","stepHz":10.0}""".toByteArray())
        assertEquals(FreqMode.CARRIER_BEAT, s.mode)
        assertEquals(10.0, s.stepHz, 0.0)
    }

    @Test(expected = CorruptionException::class)
    fun garbageIsCorruption() {
        AppSettingsSerializer.decode("{not json".toByteArray())
    }
}
