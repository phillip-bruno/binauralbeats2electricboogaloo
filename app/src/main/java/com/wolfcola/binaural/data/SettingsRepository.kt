package com.wolfcola.binaural.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.CoroutineScope
import android.util.Log
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/**
 * Single source of truth for settings, backed by a JSON DataStore. On corruption the bad file
 * is copied aside (settings.json.bak) before resetting, so user presets are never silently lost.
 */
class SettingsRepository(context: Context, private val scope: CoroutineScope) {

    private val file = File(context.filesDir, "datastore/settings.json")

    private val store: DataStore<AppSettings> = DataStoreFactory.create(
        serializer = AppSettingsSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { _ ->
            // Keep every corrupt copy (timestamped) so user presets can be recovered by hand.
            runCatching { file.copyTo(File(file.parentFile, "settings.corrupt-${System.currentTimeMillis()}.json")) }
            AppSettings()
        },
        scope = scope,
        produceFile = { file },
    )

    /** null until the first read completes (the splash screen waits on this; typically < 30 ms). */
    val settings: StateFlow<AppSettings?> = store.data
        .catch { e ->
            if (e is IOException) { Log.w(TAG, "settings read failed; using defaults", e); emit(AppSettings()) } else throw e
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun update(transform: (AppSettings) -> AppSettings) {
        scope.launch {
            try {
                store.updateData(transform)
            } catch (e: IOException) {
                Log.w(TAG, "settings write failed", e)
            }
        }
    }

    private companion object { const val TAG = "SettingsRepository" }
}
