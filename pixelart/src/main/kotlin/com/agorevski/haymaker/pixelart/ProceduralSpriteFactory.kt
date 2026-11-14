package com.agorevski.haymaker.pixelart

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Referee keyframes: 0-1 idle, 2-3 counting (arm up / arm down), 4 "fight!" (arms spread), 5 waving the fight off. */
object RefereePoses {
    const val FRAMES = 6
    val LOOK = BoxerLook(
        body = BodyType.SKINNY, skin = 0xFFE8B890.toInt(), hair = HairStyle.BUZZ, hairColor = 0xFF8C8C96.toInt(),
        facialHair = FacialHair.MUSTACHE, shoes = 0xFF141414.toInt(), signature = "referee",
    )

    fun pose(frame0: Int): Pose {
        val f = ((frame0 % FRAMES) + FRAMES) % FRAMES
        val p = Pose()
        p.gloveView[0] = GloveView.GUARD; p.gloveView[1] = GloveView.GUARD
        when (f) {
            0, 1 -> { p.hands(-0.05f, 0.5f); p.crouch = f.toFloat(); p.face = Face.NEUTRAL }
            2 -> { p.hand[0] = P(-0.05f, 0.5f); p.hand[1] = P(0.0f, -0.92f); p.gloveView[1] = GloveView.PALM_DOWN; p.face = Face.SHOUT; p.lean = 1f }
            3 -> { p.hand[0] = P(-0.05f, 0.5f); p.hand[1] = P(-0.45f, 0.05f); p.gloveView[1] = GloveView.PALM_DOWN; p.gloveScale[1] = 1.2f; p.face = Face.SHOUT; p.crouch = 3f; p.leanY = 2f }
            4 -> { p.hands(0.85f, -0.08f); p.face = Face.ANGRY; p.crouch = 2f; p.footSpread = 3f }
            else -> { p.hands(-0.62f, -1.1f); p.face = Face.SHOUT; p.crouch = 1f }
        }
        return p
    }
}

/** Simple thread-safe memo cache for generated frames. */
class SpriteCache(private val factory: SpriteFactory = PixelArt.sprites, private val maxEntries: Int = 4096) {
    private val map = object : LinkedHashMap<Any, PixelImage>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, PixelImage>?) = size > maxEntries
    }

    private inline fun get(key: Any, make: () -> PixelImage): PixelImage {
        synchronized(map) { map[key]?.let { return it } }
        val img = make()
        synchronized(map) { map[key] = img }
        return img
    }

    fun opponent(look: BoxerLook, pose: OpponentPose, frame: Int): PixelImage {
        val n = factory.opponentFrameCount(pose)
        val f = ((frame % n) + n) % n
        return get(Triple(look, pose, f)) { factory.opponent(look, pose, f) }
    }

    fun player(look: BoxerLook, pose: PlayerPose, frame: Int): PixelImage {
        val n = factory.playerFrameCount(pose)
        val f = ((frame % n) + n) % n
        return get(Triple(look, pose, f)) { factory.player(look, pose, f) }
    }

    fun portrait(look: BoxerLook, size: Int) = get(Triple("portrait", look, size)) { factory.portrait(look, size) }
    fun referee(frame: Int) = get(Pair("ref", frame)) { factory.referee(frame) }
    fun arena(style: ArenaStyle, w: Int, h: Int) = get(Triple(style, w, h)) { factory.arena(style, w, h) }
    fun effect(name: String, frame: Int) = get(Pair(name, frame)) { factory.effect(name, frame) }

    /** Pre-renders every frame of every opponent pose for [look]. */
    fun warmOpponent(look: BoxerLook) { for (p in OpponentPose.values()) for (f in 0 until factory.opponentFrameCount(p)) opponent(look, p, f) }
    fun warmPlayer(look: BoxerLook) { for (p in PlayerPose.values()) for (f in 0 until factory.playerFrameCount(p)) player(look, p, f) }
    fun clear() = synchronized(map) { map.clear() }
    val size: Int get() = synchronized(map) { map.size }
}

/** Procedural implementation of [SpriteFactory]. Pure, deterministic and stateless (apart from cheap helpers). */
class ProceduralSpriteFactory : SpriteFactory {
    override fun opponentFrameCount(pose: OpponentPose): Int = OpponentPoses.frameCount(pose)

    override fun opponent(look: BoxerLook, pose: OpponentPose, frame: Int): PixelImage =
        FrontBoxer(look).render(OpponentPoses.pose(pose, frame))

    override fun playerFrameCount(pose: PlayerPose): Int = PlayerPoses.frameCount(pose)

    override fun player(look: BoxerLook, pose: PlayerPose, frame: Int): PixelImage =
        PlayerBack(look).render(PlayerPoses.pose(pose, frame))

    override fun portrait(look: BoxerLook, size: Int): PixelImage {
        val sz = max(8, size)
        val fb = FrontBoxer(look)
        val b = fb.b
        val pose = Pose().apply {
            hand[0] = P(0.1f, 0.6f); hand[1] = P(-0.25f, -0.45f)
            gloveView[1] = GloveView.FIST; face = Face.FOCUS
        }
        val body = fb.render(pose)
        val j = Rig.solve(b, pose)
        val ideal = max(b.headRx, b.headRy) * 4.4f
        val k = max(1, (sz / ideal).roundToInt())
        val logical = ceil(sz / k.toFloat()).toInt()
        val cx = j.head.x.roundToInt()
        val top = (j.head.y - b.headRy * 1.55f - (logical - ideal).coerceAtLeast(0f) * 0.3f).roundToInt()
        val crop = ImageOps.crop(body, cx - logical / 2, top, logical, logical)
        // backdrop: trunk-coloured radial burst
        val bg = PixelImage(logical, logical)
        val dark = Colors.darken(look.trunks, 0.65f); val mid = Colors.darken(look.trunks, 0.35f)
        for (y in 0 until logical) for (x in 0 until logical) {
            val dx = x - logical / 2f; val dy = y - logical * 0.42f
            val a = kotlin.math.atan2(dy, dx)
            val ray = ((a * 6 / Math.PI).toInt() + 12) % 2 == 0
            val d = kotlin.math.sqrt(dx * dx + dy * dy) / logical
            bg[x, y] = if (Dither.pick(x, y, (0.9f - d * 1.2f).coerceIn(0f, 1f))) (if (ray) mid else Colors.lerp(mid, dark, 0.5f)) else dark
        }
        ImageOps.blit(bg, crop, 0, 0)
        Bg.frame(bg, 0, 0, logical - 1, logical - 1, 0xFF100810.toInt())
        Bg.frame(bg, 1, 1, logical - 2, logical - 2, Colors.lighten(look.trunks, 0.4f))
        val scaled = if (k == 1) bg else ImageOps.scale(bg, k)
        return if (scaled.width == sz) scaled else ImageOps.crop(scaled, 0, 0, sz, sz)
    }

    override fun referee(frame: Int): PixelImage = FrontBoxer(RefereePoses.LOOK).render(RefereePoses.pose(frame))

    override fun refereeFrameCount(): Int = RefereePoses.FRAMES

    override fun arena(style: ArenaStyle, width: Int, height: Int): PixelImage = Arenas.arena(style, max(1, width), max(1, height))

    override fun arenaForeground(style: ArenaStyle, width: Int, height: Int): PixelImage = Arenas.foreground(style, max(1, width), max(1, height))

    override fun crowdArea(width: Int, height: Int): IntArray = Arenas.crowdArea(width, height)

    override fun crowd(style: ArenaStyle, width: Int, height: Int, frame: Int, excitement: Float): PixelImage =
        Crowd.render(style, max(1, width), max(1, height), frame, excitement)

    override fun effect(name: String, frame: Int): PixelImage = Effects.render(name, frame)

    override fun effectFrameCount(name: String): Int = Effects.frameCount(name)

    override fun logo(width: Int, height: Int): PixelImage = Logo.render(width, height)
}
