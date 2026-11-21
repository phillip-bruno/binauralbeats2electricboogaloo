package com.wolfcola.binaural.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

object AppSettingsSerializer : Serializer<AppSettings> {
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = false
    }

    override val defaultValue: AppSettings = AppSettings()

    override suspend fun readFrom(input: InputStream): AppSettings = decode(input.readBytes())

    override suspend fun writeTo(t: AppSettings, output: OutputStream) {
        output.write(json.encodeToString(AppSettings.serializer(), t).toByteArray())
    }

    fun decode(bytes: ByteArray): AppSettings {
        if (bytes.isEmpty()) return defaultValue
        return try {
            json.decodeFromString(AppSettings.serializer(), bytes.decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Cannot read settings", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Cannot read settings", e)
        }
    }
}
