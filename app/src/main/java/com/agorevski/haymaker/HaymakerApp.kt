package com.agorevski.haymaker

import android.app.Application
import android.content.Context
import android.util.Log
import com.agorevski.haymaker.data.CalibrationCodec
import com.agorevski.haymaker.data.GameProfileStore
import com.agorevski.haymaker.data.ProfileRepository
import com.agorevski.haymaker.data.SettingsStore
import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.platform.AudioEngine
import com.agorevski.haymaker.platform.DeviceStats
import com.agorevski.haymaker.platform.Haptics
import com.agorevski.haymaker.tracking.TrackingHub
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.io.File

/** Application-scoped singletons (manual DI). Access via `context.app`. */
class HaymakerApp : Application() {
    lateinit var profiles: ProfileRepository; private set
    lateinit var settings: SettingsStore; private set
    lateinit var gameProfiles: GameProfileStore; private set
    lateinit var haptics: Haptics; private set
    lateinit var audio: AudioEngine; private set
    lateinit var deviceStats: DeviceStats; private set
    val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        TrackingHub.init(this)
        profiles = ProfileRepository(File(filesDir, "profiles"))
        settings = SettingsStore(profiles)
        gameProfiles = GameProfileStore(profiles)
        haptics = Haptics(this)
        audio = AudioEngine()
        deviceStats = DeviceStats(this)
        settings.settings.onEach { s ->
            TrackingHub.applySettings(s)
            haptics.enabled = s.haptics
            audio.musicVolume = s.musicVolume
            audio.sfxVolume = s.sfxVolume
        }.launchIn(scope)
        loadActiveCalibration()
        Log.i(TAG, "Haymaker started; profiles=${profiles.profiles().size} active=${profiles.activeProfile()?.name}")
    }

    /** Call after switching/creating profiles. */
    fun onActiveProfileChanged() {
        profiles.flush()
        settings.reload()
        loadActiveCalibration()
    }

    fun activeCalibration(): CalibrationProfile? =
        profiles.activeProfile()?.let { CalibrationCodec.load(profiles, it.id) }

    private fun loadActiveCalibration() {
        TrackingHub.calibration = activeCalibration() ?: CalibrationProfile()
    }
}

val Context.app: HaymakerApp get() = applicationContext as HaymakerApp
