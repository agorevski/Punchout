package com.agorevski.haymaker.data

import com.agorevski.haymaker.game.PlayerProfile
import com.agorevski.haymaker.game.SaveCodec

/**
 * SHARED bridge between the app's [ProfileRepository] and :game's [PlayerProfile] (career, arcade,
 * training, achievements, cosmetics, customization). Stored in the profile document section "game".
 *
 * Source-of-truth rules: calibration lives in CalibrationCodec and settings in SettingsStore (app);
 * the copies inside PlayerProfile.calibration/settings are informational only. Name/archetype are
 * synced from ProfileMeta on load.
 */
class GameProfileStore(private val repo: ProfileRepository) {

    /** Load the game profile for the active app profile (creating a fresh one if absent). Null if no active profile. */
    fun loadActive(): PlayerProfile? {
        val meta = repo.activeProfile() ?: return null
        val raw = repo.readSectionRaw(meta.id, SECTION)
        val loaded = raw?.let { r ->
            runCatching { SaveCodec.decodeProfile(r) }
                .onFailure { android.util.Log.w(com.agorevski.haymaker.TAG, "game profile decode failed (${r.length} chars); starting fresh", it) }
                .getOrNull()
        }
            ?: PlayerProfile.new(meta.id, meta.name, meta.archetypeId ?: "brawler", System.currentTimeMillis())
        return loaded.copy(id = meta.id, name = meta.name, archetypeId = meta.archetypeId ?: loaded.archetypeId)
    }

    /** Persist immediately (atomic write). */
    fun save(profile: PlayerProfile) {
        repo.writeSectionRaw(profile.id, SECTION, SaveCodec.encodeProfile(profile))
        if (repo.activeProfile()?.id == profile.id && repo.activeProfile()?.archetypeId != profile.archetypeId) {
            repo.setArchetype(profile.id, profile.archetypeId)
        }
    }

    /** Load-modify-save helper. Returns the updated profile, or null if no active profile. */
    fun update(block: (PlayerProfile) -> PlayerProfile): PlayerProfile? {
        val cur = loadActive() ?: return null
        val next = block(cur)
        save(next)
        return next
    }

    companion object { const val SECTION = "game" }
}
