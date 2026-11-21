package com.wolfcola.binaural

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.wolfcola.binaural.audio.BinauralEngine
import com.wolfcola.binaural.data.SettingsRepository
import com.wolfcola.binaural.playback.BinauralPlayer
import com.wolfcola.binaural.playback.OutputMonitor
import com.wolfcola.binaural.playback.SleepTimer
import com.wolfcola.binaural.playback.SoundController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BinauralApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual DI: process singletons, created on the main thread. */
class AppContainer(app: Application) {
    val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val mainScope = MainScope()

    private val _uiVisible = MutableStateFlow(false)
    /** True while any activity is started (ProcessLifecycleOwner, so screen-off counts as hidden). */
    val uiVisible: StateFlow<Boolean> = _uiVisible.asStateFlow()

    val settings = SettingsRepository(app, ioScope)
    val engine = BinauralEngine(app)
    val sounds = SoundController(engine, settings, mainScope)
    val outputs by lazy { OutputMonitor(app) }
    val player by lazy { BinauralPlayer(app, engine, sounds, settings, mainScope) }
    val sleepTimer = SleepTimer(engine, { player }, uiVisible, mainScope)

    init {
        mainScope.launch {
            val s = settings.settings.filterNotNull().first()
            sounds.initIfNeeded(s.launchSound())
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                _uiVisible.value = true
                engine.setForeground(true)
            }

            override fun onStop(owner: LifecycleOwner) {
                _uiVisible.value = false
                engine.setForeground(false)
            }
        })
    }
}
