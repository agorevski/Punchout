package com.agorevski.haymaker.pixelart

/*
 * SHARED CONTRACT for procedural original pixel art. Pure Kotlin, no Android deps.
 * :app converts PixelImage -> Bitmap (Bitmap.createBitmap(pixels, w, h, ARGB_8888)) and scales
 * with nearest-neighbour filtering. Additive changes OK; don't break existing members.
 */

/** ARGB_8888 image, row-major. Transparent = 0x00000000. */
class PixelImage(val width: Int, val height: Int, val pixels: IntArray = IntArray(width * height)) {
    operator fun get(x: Int, y: Int): Int = pixels[y * width + x]
    operator fun set(x: Int, y: Int, argb: Int) { if (x in 0 until width && y in 0 until height) pixels[y * width + x] = argb }
}

enum class BodyType { SKINNY, ATHLETIC, HEAVY, GIANT, SHORT }
enum class HairStyle { BALD, BUZZ, AFRO, MOHAWK, PONYTAIL, POMPADOUR, LONG, SPIKY, MULLET, TOPKNOT }
enum class FacialHair { NONE, MUSTACHE, BEARD, GOATEE, HANDLEBAR, SIDEBURNS }
enum class Accessory { NONE, HEADBAND, SUNGLASSES, CROWN, MASK, BANDANA, EYEPATCH, CHAIN, CAPE, HEADGEAR, TOP_HAT, VIKING_HELMET, CHEF_HAT, HEADPHONES }

/** Complete visual description of a boxer; used for both opponents and the player. */
data class BoxerLook(
    val body: BodyType = BodyType.ATHLETIC,
    val skin: Int = 0xFFE0A070.toInt(),
    val hair: HairStyle = HairStyle.BUZZ,
    val hairColor: Int = 0xFF2A1A10.toInt(),
    val facialHair: FacialHair = FacialHair.NONE,
    val trunks: Int = 0xFF2040C0.toInt(),
    val trunkStripe: Int = 0xFFFFFFFF.toInt(),
    val gloves: Int = 0xFFD02020.toInt(),
    val shoes: Int = 0xFF202020.toInt(),
    val accessory: Accessory = Accessory.NONE,
    val accessoryColor: Int = 0xFFFFD700.toInt(),
    val eyeColor: Int = 0xFF000000.toInt(),
    /** Free-form tag for one-off signature details the generator may special-case (e.g. "robot", "clown"). */
    val signature: String = "",
)

/**
 * Opponent sprite poses (opponent faces the camera/player). LEFT/RIGHT are the opponent's ANATOMICAL sides
 * (same convention as :motion), so the opponent's LEFT hand appears on SCREEN-RIGHT. HIT_HEAD_LEFT = hit by the
 * player's left punch (head snaps toward screen-right). DODGE_LEFT = opponent moves to his left (screen-right).
 */
enum class OpponentPose {
    IDLE, GUARD, BLOCK_HIGH, BLOCK_LOW, DODGE_LEFT, DODGE_RIGHT, DUCK,
    TELEGRAPH_LEFT, TELEGRAPH_RIGHT, TELEGRAPH_UPPER, TELEGRAPH_SPECIAL,
    PUNCH_LEFT_HIGH, PUNCH_RIGHT_HIGH, PUNCH_LEFT_LOW, PUNCH_RIGHT_LOW, UPPERCUT, SPECIAL,
    HIT_HEAD_LEFT, HIT_HEAD_RIGHT, HIT_BODY, STUNNED, KNOCKDOWN, DOWN, GETUP, TAUNT, VICTORY, DEFEATED,
}

/** Player sprite poses (player seen from BEHIND; LEFT = player's left = screen-left). */
enum class PlayerPose {
    IDLE, GUARD_HIGH, GUARD_BODY, JAB_LEFT, JAB_RIGHT, CROSS_LEFT, CROSS_RIGHT, HOOK_LEFT, HOOK_RIGHT,
    UPPERCUT_LEFT, UPPERCUT_RIGHT, BODY_LEFT, BODY_RIGHT, SLIP_LEFT, SLIP_RIGHT, DUCK, HIT, KNOCKDOWN, VICTORY,
}

enum class ArenaStyle { GYM, CLUB, ARENA, STADIUM, CHAMPIONSHIP, ROOFTOP, CARNIVAL, CASINO }

/**
 * Entry point. Implementations must be deterministic and fast enough to pre-render all frames at
 * load time (callers cache results). frame = animation frame index (wraps).
 */
interface SpriteFactory {
    /** Number of animation frames for an opponent pose. */
    fun opponentFrameCount(pose: OpponentPose): Int
    fun opponent(look: BoxerLook, pose: OpponentPose, frame: Int): PixelImage
    fun playerFrameCount(pose: PlayerPose): Int
    fun player(look: BoxerLook, pose: PlayerPose, frame: Int): PixelImage
    /** Head-and-shoulders portrait for menus/intro cards. */
    fun portrait(look: BoxerLook, size: Int = 64): PixelImage
    fun referee(frame: Int): PixelImage
    /** Ring + background scene (no boxers). */
    fun arena(style: ArenaStyle, width: Int, height: Int): PixelImage
    /** Crowd strip with frame for animated cheering; excitement 0..1. */
    fun crowd(style: ArenaStyle, width: Int, height: Int, frame: Int, excitement: Float): PixelImage
    /** Small effect sprites: "spark", "star", "sweat", "ko", "pow", etc. */
    fun effect(name: String, frame: Int): PixelImage
    /** Logo/title art for the main menu. */
    fun logo(width: Int, height: Int): PixelImage

    // ---- Additive helpers (defaults keep older implementations compiling) ----

    /** Number of distinct referee frames (0-1 idle, 2-3 counting, 4 "fight!", 5 wave-off). */
    fun refereeFrameCount(): Int = 1
    /** Number of frames for an effect name. */
    fun effectFrameCount(name: String): Int = 1
    /** Suggested crowd-strip rect [x, y, w, h] inside an arena of the given size (matches arena()). */
    fun crowdArea(width: Int, height: Int): IntArray = intArrayOf(0, height / 4, width, height / 4)
    /**
     * Ropes/posts layer (transparent elsewhere) so a renderer can draw: arena -> animated crowd -> arenaForeground -> boxers.
     * Null when not supported.
     */
    fun arenaForeground(style: ArenaStyle, width: Int, height: Int): PixelImage? = null
}

/** Bitmap pixel font for retro text. */
interface PixelFont {
    val glyphHeight: Int
    fun measure(text: String): Int
    fun render(text: String, color: Int, shadow: Int = 0xFF000000.toInt()): PixelImage
}
