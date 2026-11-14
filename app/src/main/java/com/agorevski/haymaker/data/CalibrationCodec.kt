package com.agorevski.haymaker.data

import com.agorevski.haymaker.motion.CalibrationProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** JSON mirror of motion's [CalibrationProfile] (which is a plain, non-@Serializable data class). */
@Serializable
data class CalibrationDto(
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
    val savedAtMs: Long = 0,
)

object CalibrationCodec {
    fun toDto(p: CalibrationProfile, savedAtMs: Long = System.currentTimeMillis()) = CalibrationDto(
        p.shoulderWidth, p.torsoLength, p.leftArmLength, p.rightArmLength, p.neutralNoseY,
        p.neutralShoulderMidX, p.neutralShoulderMidY, p.neutralHipMidX, p.neutralHipMidY, p.bodyHeight,
        p.guardWristY, p.punchThresholdScale, p.defenseThresholdScale, p.calibrated, savedAtMs,
    )

    fun fromDto(d: CalibrationDto) = CalibrationProfile(
        d.shoulderWidth, d.torsoLength, d.leftArmLength, d.rightArmLength, d.neutralNoseY,
        d.neutralShoulderMidX, d.neutralShoulderMidY, d.neutralHipMidX, d.neutralHipMidY, d.bodyHeight,
        d.guardWristY, d.punchThresholdScale, d.defenseThresholdScale, d.calibrated,
    )

    fun encode(p: CalibrationProfile): JsonElement =
        ProfileRepository.json.encodeToJsonElement(CalibrationDto.serializer(), toDto(p))

    fun decode(e: JsonElement): CalibrationProfile? =
        runCatching { fromDto(ProfileRepository.json.decodeFromJsonElement(CalibrationDto.serializer(), e)) }.getOrNull()

    fun save(repo: ProfileRepository, profileId: String, p: CalibrationProfile) =
        repo.writeSection(profileId, ProfileRepository.SECTION_CALIBRATION, encode(p))

    fun load(repo: ProfileRepository, profileId: String): CalibrationProfile? =
        repo.readSection(profileId, ProfileRepository.SECTION_CALIBRATION)?.let(::decode)
}
