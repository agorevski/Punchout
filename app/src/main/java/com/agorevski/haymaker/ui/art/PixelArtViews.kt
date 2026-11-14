package com.agorevski.haymaker.ui.art

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.pixelart.ImageOps
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.pixelart.PixelArt
import com.agorevski.haymaker.pixelart.PixelImage
import com.agorevski.haymaker.pixelart.PlayerPose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Process-wide cache of generated pixel art as Compose bitmaps (generation is done off the main thread). */
object ArtCache {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun peek(key: String): ImageBitmap? = cache.get(key)

    fun getOrCreate(key: String, gen: () -> PixelImage): ImageBitmap =
        cache.get(key) ?: gen().toImageBitmap().also { cache.put(key, it) }

    fun lookKey(look: BoxerLook): String = look.hashCode().toString(16) + look.signature
}

fun PixelImage.toImageBitmap(): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

@Composable
fun rememberPixelBitmap(key: String, gen: () -> PixelImage): ImageBitmap? {
    val state by produceState(ArtCache.peek(key), key) {
        if (value == null) value = withContext(Dispatchers.Default) { runCatching { ArtCache.getOrCreate(key, gen) }.getOrNull() }
    }
    return state
}

/** Nearest-neighbour scaled pixel image (keeps hard pixel edges). */
@Composable
fun PixelBitmap(bitmap: ImageBitmap?, modifier: Modifier = Modifier, description: String? = null, colorFilter: ColorFilter? = null, scale: ContentScale = ContentScale.Fit) {
    if (bitmap == null) { Box(modifier); return }
    Image(bitmap, description, modifier, contentScale = scale, filterQuality = FilterQuality.None, colorFilter = colorFilter)
}

/** Opponent/player head-and-shoulders portrait. [locked] renders a dark silhouette. */
@Composable
fun Portrait(look: BoxerLook, modifier: Modifier = Modifier, locked: Boolean = false, size: Int = 48) {
    val key = "portrait:${ArtCache.lookKey(look)}:$size:$locked"
    val bmp = rememberPixelBitmap(key) {
        val p = PixelArt.sprites.portrait(look, size)
        if (locked) ImageOps.tint(p, 0xFF10102A.toInt(), 0.82f) else p
    }
    PixelBitmap(bmp, modifier, "portrait")
}

@Composable
private fun rememberFrames(keyBase: String, count: Int, gen: (Int) -> PixelImage): List<ImageBitmap>? {
    val state by produceState<List<ImageBitmap>?>(null, keyBase) {
        val all = (0 until count).map { ArtCache.peek("$keyBase:$it") }
        value = if (all.all { it != null }) all.filterNotNull() else withContext(Dispatchers.Default) {
            runCatching { (0 until count).map { i -> ArtCache.getOrCreate("$keyBase:$i") { gen(i) } } }.getOrNull()
        }
    }
    return state
}

@Composable
private fun FrameLoop(frames: List<ImageBitmap>?, fps: Float, modifier: Modifier, colorFilter: ColorFilter? = null) {
    var i by remember(frames) { mutableIntStateOf(0) }
    LaunchedEffect(frames, fps) {
        val n = frames?.size ?: return@LaunchedEffect
        if (n <= 1 || fps <= 0f) return@LaunchedEffect
        while (true) { delay((1000f / fps).toLong()); i = (i + 1) % n }
    }
    PixelBitmap(frames?.getOrNull(i % (frames.size.coerceAtLeast(1))), modifier, colorFilter = colorFilter)
}

/** Front-facing animated boxer (opponent sprite set; also used for the player's front preview). */
@Composable
fun AnimatedOpponent(look: BoxerLook, pose: OpponentPose, modifier: Modifier = Modifier, fps: Float = 5f, colorFilter: ColorFilter? = null) {
    val n = remember(pose) { runCatching { PixelArt.sprites.opponentFrameCount(pose) }.getOrDefault(1) }
    val frames = rememberFrames("opp:${ArtCache.lookKey(look)}:$pose", n) { PixelArt.sprites.opponent(look, pose, it) }
    FrameLoop(frames, fps, modifier, colorFilter)
}

/** Back-view animated player boxer. */
@Composable
fun AnimatedPlayer(look: BoxerLook, pose: PlayerPose, modifier: Modifier = Modifier, fps: Float = 5f) {
    val n = remember(pose) { runCatching { PixelArt.sprites.playerFrameCount(pose) }.getOrDefault(1) }
    val frames = rememberFrames("ply:${ArtCache.lookKey(look)}:$pose", n) { PixelArt.sprites.player(look, pose, it) }
    FrameLoop(frames, fps, modifier)
}

/** The procedural HAYMAKER logo. */
@Composable
fun LogoBitmap(modifier: Modifier = Modifier, w: Int = 192, h: Int = 64) {
    PixelBitmap(rememberPixelBitmap("logo:$w:$h") { PixelArt.sprites.logo(w, h) }, modifier, "Haymaker", scale = ContentScale.Fit)
}
