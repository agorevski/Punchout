package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CalibrationProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/*
 * Save models. Everything a local profile persists lives here as @Serializable data. File IO
 * (atomic write, backups) is done by :app; this module only encodes/decodes via [SaveCodec].
 */

/** Serializable mirror of motion's [CalibrationProfile] (which is a plain data class). */
@Serializable
data class CalibrationData(
    val shoulderWidth: Float = 0.18f,
    val torsoLength: Float = 0.30f,
    val leftArmLength: Float = 0.28f,
    val rightArmLength: Float = 0.28f,
    val neutralNoseY: Float = 0.25f,
    val neutralShoulderMidX: Float = 0.5f,
    val neutralShoulderMidY: Float = 0.35f,
    val neutralHipMidX: Float = 0.5f,
    val neutralHipMidY: Float = 0.6f,
    val bodyHeight: Float = 0.8f,
    val guardWristY: Float = 0.30f,
    val punchThresholdScale: Float = 1f,
    val defenseThresholdScale: Float = 1f,
    val calibrated: Boolean = false,
) {
    fun toProfile(): CalibrationProfile = CalibrationProfile(
        shoulderWidth, torsoLength, leftArmLength, rightArmLength, neutralNoseY, neutralShoulderMidX, neutralShoulderMidY,
        neutralHipMidX, neutralHipMidY, bodyHeight, guardWristY, punchThresholdScale, defenseThresholdScale, calibrated,
    )

    companion object {
        fun fromProfile(p: CalibrationProfile) = CalibrationData(
            p.shoulderWidth, p.torsoLength, p.leftArmLength, p.rightArmLength, p.neutralNoseY, p.neutralShoulderMidX,
            p.neutralShoulderMidY, p.neutralHipMidX, p.neutralHipMidY, p.bodyHeight, p.guardWristY, p.punchThresholdScale,
            p.defenseThresholdScale, p.calibrated,
        )
    }
}

@Serializable
enum class OrientationPref { AUTO, PORTRAIT, LANDSCAPE }

@Serializable
data class Settings(
    val difficulty: Difficulty = Difficulty.NORMAL,
    val showSkeletonOverlay: Boolean = true,
    val haptics: Boolean = true,
    val musicVolume: Float = 0.8f,
    val sfxVolume: Float = 1f,
    val announcerVolume: Float = 1f,
    val orientation: OrientationPref = OrientationPref.AUTO,
    val externalDisplay: Boolean = true,
    val showDebugMetrics: Boolean = false,
    val reduceFlashing: Boolean = false,
    val roundLengthSec: Int = 120,
)

@Serializable
data class Customization(
    val gloves: String? = null,
    val trunks: String? = null,
    val trunkStripe: String? = null,
    val shoes: String? = null,
    val accessory: String? = null,
    val hair: String? = null,
    val hairColor: String? = null,
    val facialHair: String? = null,
    val entrance: String = "entrance_walk",
    /** Optional ARGB skin tone override. */
    val skinTone: Int? = null,
)

@Serializable
data class CareerState(
    val currentLeague: Int = 0,
    val defeated: Set<String> = emptySet(),
    /** Losses per opponent (drives rematch/rivalry flavor). */
    val lossesTo: Map<String, Int> = emptyMap(),
    val belts: List<String> = emptyList(),
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val knockouts: Int = 0,
    val seenStoryBeats: Set<String> = emptySet(),
    val completed: Boolean = false,
)

@Serializable
data class ArcadeScoreEntry(val score: Long, val wins: Int, val knockouts: Int, val bestCombo: Int, val difficultyReached: Difficulty, val timestampMs: Long = 0)

@Serializable
data class ArcadeRecords(
    val highScores: List<ArcadeScoreEntry> = emptyList(),
    val bestStreak: Int = 0,
    val bestCombo: Int = 0,
    val mostKnockouts: Int = 0,
    val totalRuns: Int = 0,
) {
    val bestScore: Long get() = highScores.maxOfOrNull { it.score } ?: 0L
}

@Serializable
data class TrainingRecord(
    val drillId: String,
    val sessions: Int = 0,
    val bestScore: Int = 0,
    val bestAccuracy: Float = 0f,
    val bestReactionMs: Int? = null,
    val lastScore: Int = 0,
)

@Serializable
data class LifetimeStats(
    val fights: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val knockouts: Int = 0,
    val punchesThrown: Int = 0,
    val punchesLanded: Int = 0,
    val attacksDodged: Int = 0,
    val attacksBlocked: Int = 0,
    val knockdownsScored: Int = 0,
    val bestCombo: Int = 0,
    val totalFightMs: Long = 0,
)

@Serializable
data class PlayerProfile(
    val id: String,
    val name: String,
    val archetypeId: String = "brawler",
    val customization: Customization = Customization(),
    val calibration: CalibrationData = CalibrationData(),
    val settings: Settings = Settings(),
    val career: CareerState = CareerState(),
    val arcade: ArcadeRecords = ArcadeRecords(),
    val training: Map<String, TrainingRecord> = emptyMap(),
    val achievements: Set<String> = emptySet(),
    val unlockedCosmetics: Set<String> = Cosmetics.defaults,
    val lifetime: LifetimeStats = LifetimeStats(),
    val tutorialCompleted: Boolean = false,
    val createdAtMs: Long = 0,
    val lastPlayedMs: Long = 0,
) {
    val unlockedOpponents: List<OpponentProfile> get() = Career.unlockedOpponents(career)

    companion object {
        fun new(id: String, name: String, archetypeId: String = "brawler", nowMs: Long = 0) =
            PlayerProfile(id = id, name = name, archetypeId = archetypeId, createdAtMs = nowMs, lastPlayedMs = nowMs)
    }
}

/** Top-level save document holding all local profiles. */
@Serializable
data class SaveFile(
    val version: Int = SaveCodec.CURRENT_VERSION,
    val profiles: List<PlayerProfile> = emptyList(),
    @SerialName("activeProfileId") val activeProfileId: String? = null,
)

class SaveFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * JSON encode/decode with versioning and tolerant decoding: unknown keys are ignored, missing keys
 * take defaults, invalid enum values fall back to defaults, and older versions are migrated.
 */
object SaveCodec {
    const val CURRENT_VERSION = 1

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        isLenient = true
        explicitNulls = false
        prettyPrint = false
    }

    fun encode(save: SaveFile): String = json.encodeToString(SaveFile.serializer(), save.copy(version = CURRENT_VERSION))

    fun decode(text: String): SaveFile {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (e: Exception) {
            throw SaveFormatException("Save file is not valid JSON", e)
        }
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: 0
        // A newer app version's file is still decoded tolerantly (unknown keys ignored).
        val migrated = migrate(root, version)
        return try {
            json.decodeFromJsonElement(SaveFile.serializer(), migrated).copy(version = CURRENT_VERSION)
        } catch (e: Exception) {
            throw SaveFormatException("Save file could not be decoded", e)
        }
    }

    fun decodeOrNull(text: String): SaveFile? = try { decode(text) } catch (_: SaveFormatException) { null }

    fun encodeProfile(p: PlayerProfile): String = json.encodeToString(PlayerProfile.serializer(), p)

    fun decodeProfile(text: String): PlayerProfile = try {
        json.decodeFromString(PlayerProfile.serializer(), text)
    } catch (e: Exception) {
        throw SaveFormatException("Profile could not be decoded", e)
    }

    /** Version migrations. v0 (pre-release) stored a single profile at the root. */
    private fun migrate(root: JsonObject, version: Int): JsonObject {
        var obj = root
        if (version < 1 && "profiles" !in obj && "id" in obj && "name" in obj) {
            val id = obj["id"]!!.jsonPrimitive.content
            obj = JsonObject(mapOf(
                "version" to JsonPrimitive(1),
                "profiles" to kotlinx.serialization.json.JsonArray(listOf(root)),
                "activeProfileId" to JsonPrimitive(id),
            ))
        }
        return obj
    }
}
