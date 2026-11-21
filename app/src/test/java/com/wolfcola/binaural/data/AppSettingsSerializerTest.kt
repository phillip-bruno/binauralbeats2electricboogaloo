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
