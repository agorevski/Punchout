package com.agorevski.haymaker.render

import android.graphics.Bitmap
import android.util.Log
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.pixelart.ArenaStyle
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.pixelart.PixelArt
import com.agorevski.haymaker.pixelart.PixelImage
import com.agorevski.haymaker.pixelart.PlayerPose
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

fun PixelImage.toBitmap(): Bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

/** 1-px ring of [color] around the solid pixels of [img] (the sprite itself left transparent). */
fun outlineOnly(img: PixelImage, color: Int): PixelImage {
    val w = img.width; val h = img.height; val src = img.pixels
    val out = PixelImage(w, h)
    fun solid(x: Int, y: Int) = x in 0 until w && y in 0 until h && (src[y * w + x] ushr 24) >= 0x80
    for (y in 0 until h) for (x in 0 until w) {
        if (solid(x, y)) continue
        if (solid(x - 1, y) || solid(x + 1, y) || solid(x, y - 1) || solid(x, y + 1)) out.pixels[y * w + x] = color
    }
    return out
}

/** Arena layers pre-rendered for one logical scene size. */
class SceneLayers(
    val w: Int, val h: Int,
    val arena: Bitmap,
    val foreground: Bitmap?,
    /** [x, y, w, h] of the crowd strip inside the arena. */
    val crowdArea: IntArray,
    /** crowd[level][frame], levels = [CROWD_LEVELS]. */
    val crowd: Array<Array<Bitmap>>,
)

/**
 * Every bitmap a fight needs, generated once (off the render thread) from :pixelart and cached:
 * all opponent/player poses and frames, referee, effects, portraits, and arena layers per scene size.
 */
class FightAssets(
    val opponentLook: BoxerLook,
    val playerLook: BoxerLook,
    val arenaStyle: ArenaStyle,
) {
    companion object {
        const val PLAYER_RIM = 0xFF06231F.toInt()
        val CROWD_LEVELS = floatArrayOf(0.15f, 0.55f, 1f)
        val EFFECTS = listOf("spark", "star", "sweat", "pow", "bam", "ko", "tko", "block", "whoosh", "combo", "flash", "dust")
        private val sceneExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "haymaker-scene").apply { priority = Thread.MIN_PRIORITY } }
    }

    val opponent = EnumMap<OpponentPose, Array<Bitmap>>(OpponentPose::class.java)
    val player = EnumMap<PlayerPose, Array<Bitmap>>(PlayerPose::class.java)
    /** Dark rim per player frame, drawn under the player so he reads apart from the opponent. */
    val playerRim = EnumMap<PlayerPose, Array<Bitmap>>(PlayerPose::class.java)
    lateinit var referee: Array<Bitmap>; private set
    val effects = HashMap<String, Array<Bitmap>>()
    lateinit var opponentPortrait: Bitmap; private set
    lateinit var playerPortrait: Bitmap; private set
    val text = PixelText()

    private val scenes = ConcurrentHashMap<Long, SceneLayers>()
    private val building = ConcurrentHashMap.newKeySet<Long>()

    @Volatile var loaded = false; private set

    /** Generates everything except arena layers (call on a background thread). */
    fun load(sceneSizes: List<Pair<Int, Int>>, progress: (Float) -> Unit) {
        val sf = PixelArt.sprites
        val t0 = System.nanoTime()
        val total = OpponentPose.entries.size + PlayerPose.entries.size + EFFECTS.size + 4 + sceneSizes.size * 2
        var done = 0
        fun step() { done++; progress(done.toFloat() / total) }
        for (p in OpponentPose.entries) {
            opponent[p] = Array(sf.opponentFrameCount(p).coerceAtLeast(1)) { sf.opponent(opponentLook, p, it).toBitmap() }
            step()
        }
        for (p in PlayerPose.entries) {
            val imgs = Array(sf.playerFrameCount(p).coerceAtLeast(1)) { sf.player(playerLook, p, it) }
            player[p] = Array(imgs.size) { imgs[it].toBitmap() }
            playerRim[p] = Array(imgs.size) { outlineOnly(imgs[it], PLAYER_RIM).toBitmap() }
            step()
        }
        referee = Array(sf.refereeFrameCount().coerceAtLeast(1)) { sf.referee(it).toBitmap() }; step()
        for (e in EFFECTS) { effects[e] = Array(sf.effectFrameCount(e).coerceAtLeast(1)) { sf.effect(e, it).toBitmap() }; step() }
        opponentPortrait = sf.portrait(opponentLook, 64).toBitmap(); step()
        playerPortrait = sf.portrait(playerLook, 64).toBitmap(); step()
        for ((w, h) in sceneSizes) { buildScene(w, h); step(); step() }
        // Warm the glyph cache.
        text.width("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?.:-'\"/%()abcdefghijklmnopqrstuvwxyz")
        loaded = true
        Log.i(TAG, "FightAssets loaded in ${(System.nanoTime() - t0) / 1_000_000} ms (scenes=$sceneSizes)")
    }

    private fun key(w: Int, h: Int) = (w.toLong() shl 32) or h.toLong()

    /** Arena layers for a scene size; null (and built in the background) if not ready yet. */
    fun scene(w: Int, h: Int): SceneLayers? {
        if (w <= 0 || h <= 0) return null
        val k = key(w, h)
        scenes[k]?.let { return it }
        if (building.add(k)) sceneExecutor.execute { runCatching { buildScene(w, h) }.onFailure { Log.w(TAG, "scene build failed", it) } }
        return null
    }

    /** Any already-built scene (used, stretched, while the right size is being generated). */
    fun anyScene(): SceneLayers? = scenes.values.firstOrNull()

    fun buildScene(w: Int, h: Int): SceneLayers {
        val k = key(w, h)
        scenes[k]?.let { return it }
        val t0 = System.nanoTime()
        val sf = PixelArt.sprites
        val arena = sf.arena(arenaStyle, w, h).toBitmap()
        val fg = sf.arenaForeground(arenaStyle, w, h)?.toBitmap()
        val area = sf.crowdArea(w, h)
        val crowd = Array(CROWD_LEVELS.size) { lvl ->
            Array(8) { f -> sf.crowd(arenaStyle, area[2].coerceAtLeast(1), area[3].coerceAtLeast(1), f, CROWD_LEVELS[lvl]).toBitmap() }
        }
        val layers = SceneLayers(w, h, arena, fg, area, crowd)
        scenes[k] = layers
        Log.i(TAG, "Scene ${w}x$h built in ${(System.nanoTime() - t0) / 1_000_000} ms")
        return layers
    }
}
