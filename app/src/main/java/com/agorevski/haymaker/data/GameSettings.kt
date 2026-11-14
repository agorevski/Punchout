package com.agorevski.haymaker.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

enum class ModelQuality(val assetPath: String, val label: String) {
    FULL("models/pose_landmarker_full.task", "FULL"),
    LITE("models/pose_landmarker_lite.task", "LITE"),
}

/** Requested analysis resolution (4:3, sensor-orientation). CameraX picks the closest supported. */
enum class CameraResolution(val width: Int, val height: Int, val label: String) {
    LOW(480, 360, "480x360"),
    MEDIUM(640, 480, "640x480"),
    HIGH(960, 720, "960x720"),
}

/** Per-profile settings (stored in the profile's "settings" section). */
@Serializable
data class GameSettings(
    /** Name of com.agorevski.haymaker.game.Difficulty. */
    val difficulty: String = "NORMAL",
    val showSkeleton: Boolean = true,
    val haptics: Boolean = true,
    val musicVolume: Float = 0.6f,
    val sfxVolume: Float = 0.9f,
    val modelQuality: ModelQuality = ModelQuality.FULL,
    val cameraResolution: CameraResolution = CameraResolution.MEDIUM,
    val useGpu: Boolean = true,
    val minDetectionConfidence: Float = 0.5f,
    val minTrackingConfidence: Float = 0.5f,
    val minPresenceConfidence: Float = 0.5f,
    val reduceFlashing: Boolean = false,
    val showDebugMetrics: Boolean = false,
    val externalDisplay: Boolean = true,
    val announcerVolume: Float = 0.8f,
    /** Round length used when menus build a FightConfig. */
    val roundLengthSec: Int = 120,
    /** Name of com.agorevski.haymaker.game.OrientationPref (AUTO/PORTRAIT/LANDSCAPE). */
    val orientation: String = "AUTO",
)

/** Observable settings bound to the active profile; edits autosave. */
class SettingsStore(private val repo: ProfileRepository) {
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    /** Reload after the active profile changes. */
    fun reload() { _settings.value = load() }

    fun update(f: (GameSettings) -> GameSettings) {
        val next = f(_settings.value)
        _settings.value = next
        repo.activeProfile()?.let {
            repo.autosave(it.id, ProfileRepository.SECTION_SETTINGS, ProfileRepository.json.encodeToJsonElement(GameSettings.serializer(), next))
        }
    }

    private fun load(): GameSettings = repo.activeProfile()?.let { p ->
        repo.readSection(p.id, ProfileRepository.SECTION_SETTINGS)?.let {
            runCatching { ProfileRepository.json.decodeFromJsonElement(GameSettings.serializer(), it) }.getOrNull()
        }
    } ?: GameSettings()
}
