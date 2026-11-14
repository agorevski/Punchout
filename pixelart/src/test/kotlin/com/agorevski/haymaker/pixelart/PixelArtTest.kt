package com.agorevski.haymaker.pixelart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelArtTest {
    private val sf = PixelArt.sprites

    private fun opaque(img: PixelImage) = img.pixels.count { Colors.alpha(it) != 0 }
    private fun diff(a: PixelImage, b: PixelImage): Int {
        if (a.width != b.width || a.height != b.height) return Int.MAX_VALUE
        return a.pixels.indices.count { a.pixels[it] != b.pixels[it] }
    }
    private fun edgeOpaque(img: PixelImage): Int {
        var n = 0
        for (y in 0 until img.height) { if (Colors.alpha(img[0, y]) != 0) n++; if (Colors.alpha(img[img.width - 1, y]) != 0) n++ }
        for (x in 0 until img.width) if (Colors.alpha(img[x, 0]) != 0) n++
        return n
    }

    private val varied = listOf(
        BoxerLook(),
        BoxerLook(body = BodyType.HEAVY, hair = HairStyle.MOHAWK, facialHair = FacialHair.BEARD, accessory = Accessory.CHAIN),
        BoxerLook(body = BodyType.GIANT, hair = HairStyle.BALD, accessory = Accessory.VIKING_HELMET, signature = "robot"),
    )

    @Test
    fun everyOpponentPoseAndFrameRendersForEveryBodyType() {
        for (body in BodyType.values()) {
            val look = BoxerLook(body = body, accessory = Accessory.TOP_HAT)
            val ref = sf.opponent(look, OpponentPose.IDLE, 0)
            for (pose in OpponentPose.values()) {
                val n = sf.opponentFrameCount(pose)
                assertTrue("$pose frames", n in 1..8)
                for (f in 0 until n) {
                    val img = sf.opponent(look, pose, f)
                    assertEquals("$body $pose canvas", ref.width, img.width)
                    assertEquals("$body $pose canvas", ref.height, img.height)
                    assertTrue("$body $pose $f non-empty", opaque(img) > 400)
                    assertTrue("$body $pose $f clipped (${edgeOpaque(img)}) ${ImageOps.bounds(img)!!.toList()}", edgeOpaque(img) <= 6)
                    assertEquals("$body $pose $f deterministic", 0, diff(img, sf.opponent(look, pose, f)))
                }
                // frame index wraps
                assertEquals(0, diff(sf.opponent(look, pose, 0), sf.opponent(look, pose, n)))
            }
        }
    }

    @Test
    fun giantCanvasIsLargerAndBodyTypesDiffer() {
        val a = sf.opponent(BoxerLook(body = BodyType.ATHLETIC), OpponentPose.IDLE, 0)
        val g = sf.opponent(BoxerLook(body = BodyType.GIANT), OpponentPose.IDLE, 0)
        assertTrue(g.width > a.width && g.height > a.height)
        val imgs = listOf(BodyType.SKINNY, BodyType.ATHLETIC, BodyType.HEAVY, BodyType.SHORT).map { sf.opponent(BoxerLook(body = it), OpponentPose.IDLE, 0) }
        for (i in imgs.indices) for (j in i + 1 until imgs.size) assertTrue(diff(imgs[i], imgs[j]) > 800)
    }

    @Test
    fun animationFramesActuallyChange() {
        val look = BoxerLook()
        for (pose in OpponentPose.values()) {
            val n = sf.opponentFrameCount(pose)
            if (n < 2) continue
            val frames = (0 until n).map { sf.opponent(look, pose, it) }
            assertTrue("$pose animates", (1 until n).any { diff(frames[0], frames[it]) > 20 })
        }
    }

    @Test
    fun everyPlayerPoseAndFrameRenders() {
        for (look in varied + BoxerLook(body = BodyType.SKINNY) + BoxerLook(body = BodyType.SHORT)) for (pose in PlayerPose.values()) {
            val n = sf.playerFrameCount(pose)
            for (f in 0 until n) {
                val img = sf.player(look, pose, f)
                assertEquals(PlayerBack.W, img.width); assertEquals(PlayerBack.H, img.height)
                assertTrue("$pose $f non-empty", opaque(img) > 300)
                assertEquals(0, diff(img, sf.player(look, pose, f)))
            }
        }
        val idle = sf.player(BoxerLook(), PlayerPose.IDLE, 0)
        assertTrue(diff(idle, sf.player(BoxerLook(), PlayerPose.JAB_LEFT, 1)) > 50)
        assertTrue(diff(sf.player(BoxerLook(), PlayerPose.JAB_LEFT, 1), sf.player(BoxerLook(), PlayerPose.JAB_RIGHT, 1)) > 50)
    }

    @Test
    fun everyLookAttributeChangesPixels() {
        val base = BoxerLook()
        val img0 = sf.opponent(base, OpponentPose.IDLE, 0)
        val variants = ArrayList<Pair<String, BoxerLook>>()
        Accessory.values().filter { it != Accessory.NONE }.forEach { variants += "acc $it" to base.copy(accessory = it) }
        HairStyle.values().filter { it != base.hair }.forEach { variants += "hair $it" to base.copy(hair = it) }
        FacialHair.values().filter { it != FacialHair.NONE }.forEach { variants += "fh $it" to base.copy(facialHair = it) }
        listOf("robot", "clown", "tattoos", "scar", "zombie", "gold").forEach { variants += "sig $it" to base.copy(signature = it) }
        variants += "skin" to base.copy(skin = 0xFF6A4028.toInt())
        variants += "trunks" to base.copy(trunks = 0xFF20A040.toInt())
        variants += "stripe" to base.copy(trunkStripe = 0xFFFF00FF.toInt())
        variants += "gloves" to base.copy(gloves = 0xFF2040E0.toInt())
        variants += "shoes" to base.copy(shoes = 0xFFE0E0E0.toInt())
        variants += "eyes" to base.copy(eyeColor = 0xFF20A0FF.toInt())
        variants += "hairColor" to base.copy(hairColor = 0xFFE0C040.toInt())
        for ((name, look) in variants) assertTrue(name, diff(img0, sf.opponent(look, OpponentPose.IDLE, 0)) > 3)
        // unknown signature is ignored
        assertEquals(0, diff(img0, sf.opponent(base.copy(signature = "no-such-thing"), OpponentPose.IDLE, 0)))
    }

    @Test
    fun arenasRenderAtRequestedSizeAndAreDistinct() {
        for ((w, h) in listOf(320 to 180, 180 to 320, 256 to 144)) {
            val imgs = ArenaStyle.values().map { sf.arena(it, w, h) }
            for (img in imgs) { assertEquals(w, img.width); assertEquals(h, img.height); assertEquals(w * h, opaque(img)) }
            for (i in imgs.indices) for (j in i + 1 until imgs.size) assertTrue("${ArenaStyle.values()[i]} vs ${ArenaStyle.values()[j]}", diff(imgs[i], imgs[j]) > w * h / 3)
            val fg = sf.arenaForeground(ArenaStyle.GYM, w, h)!!
            assertTrue(opaque(fg) in 1 until w * h / 3)
            val ca = sf.crowdArea(w, h)
            assertTrue(ca[1] >= 0 && ca[1] + ca[3] <= h && ca[3] > 0)
        }
        assertEquals(0, diff(sf.arena(ArenaStyle.CASINO, 320, 180), sf.arena(ArenaStyle.CASINO, 320, 180)))
        // degenerate sizes don't crash
        sf.arena(ArenaStyle.ROOFTOP, 1, 1); sf.arena(ArenaStyle.CARNIVAL, 16, 9)
    }

    @Test
    fun crowdAnimatesAndReactsToExcitement() {
        val calm = sf.crowd(ArenaStyle.ARENA, 320, 44, 0, 0f)
        val wild = sf.crowd(ArenaStyle.ARENA, 320, 44, 0, 1f)
        assertEquals(320, calm.width); assertEquals(44, calm.height)
        assertTrue(diff(calm, wild) > 200)
        assertTrue(diff(sf.crowd(ArenaStyle.ARENA, 320, 44, 0, 1f), sf.crowd(ArenaStyle.ARENA, 320, 44, 1, 1f)) > 100)
        assertEquals(0, diff(wild, sf.crowd(ArenaStyle.ARENA, 320, 44, 0, 1f)))
    }

    @Test
    fun effectsRender() {
        for (name in listOf("spark", "star", "sweat", "pow", "bam", "ko", "block", "whoosh", "combo", "flash", "dust", "tko", "mystery")) {
            val n = sf.effectFrameCount(name)
            assertTrue(n >= 1)
            for (f in 0 until n) assertTrue("$name $f", opaque(sf.effect(name, f)) > 10)
        }
        assertTrue(sf.effect("mystery", 0).width <= 16)
    }

    @Test
    fun fontMeasuresAndRendersAllRequiredGlyphs() {
        val font = PixelArt.font
        assertEquals(8, font.glyphHeight)
        val required = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!?.,:'\"-+/%()&#"
        val q = BitmapFont.glyph('?')
        for (ch in required) if (ch != '?') assertNotEquals("glyph for $ch", q, BitmapFont.glyph(ch))
        // Typographic punctuation and accents used in roster/story text fold to drawable glyphs.
        assertEquals(BitmapFont.glyph('-'), BitmapFont.glyph('\u2014'))
        assertEquals(BitmapFont.glyph('>'), BitmapFont.glyph('\u2192'))
        assertEquals(BitmapFont.glyph('e'), BitmapFont.glyph('\u00E9'))
        assertEquals(q, BitmapFont.glyph('\u4E2D'))
        val text = "Round 3: KO! (100%)"
        val img = font.render(text, Colors.WHITE)
        assertEquals(font.measure(text), img.width)
        assertEquals(font.glyphHeight, img.height)
        assertTrue(img.pixels.any { it == Colors.WHITE } && img.pixels.any { it == Colors.BLACK })
        assertEquals(0, font.measure(""))
        assertEquals(16, PixelArt.fontLarge.glyphHeight)
        assertEquals(2 * font.measure("FIGHT"), PixelArt.fontLarge.measure("FIGHT"))
    }

    @Test
    fun logoPortraitRefereeRender() {
        for ((w, h) in listOf(320 to 100, 160 to 48, 64 to 20)) {
            val logo = sf.logo(w, h)
            assertEquals(w, logo.width); assertEquals(h, logo.height)
            assertTrue(opaque(logo) > w * h / 20)
        }
        for (size in listOf(24, 48, 64, 100, 128)) {
            val por = sf.portrait(BoxerLook(), size)
            assertEquals(size, por.width); assertEquals(size, por.height)
            assertEquals(size * size, opaque(por))
        }
        assertTrue(diff(sf.portrait(varied[0], 64), sf.portrait(varied[1], 64)) > 500)
        val n = sf.refereeFrameCount()
        assertEquals(6, n)
        val frames = (0 until n).map { sf.referee(it) }
        frames.forEach { assertTrue(opaque(it) > 400) }
        assertTrue(diff(frames[0], frames[2]) > 50)
    }

    @Test
    fun imageOpsWork() {
        val img = PixelImage(2, 1, intArrayOf(Colors.WHITE, 0xFF00FF00.toInt()))
        val s = ImageOps.scale(img, 3)
        assertEquals(6, s.width); assertEquals(3, s.height); assertEquals(0xFF00FF00.toInt(), s[5, 2])
        assertEquals(0xFF00FF00.toInt(), ImageOps.flipH(img)[0, 0])
        assertEquals(0xFFFF0000.toInt(), ImageOps.paletteSwap(img, mapOf(Colors.WHITE to 0xFFFF0000.toInt()))[0, 0])
        assertEquals(Colors.WHITE, ImageOps.flashWhite(img, 1f)[1, 0])
        val dst = PixelImage(4, 4)
        ImageOps.blit(dst, img, 3, 3)
        assertEquals(Colors.WHITE, dst[3, 3])
        assertEquals(3, ImageOps.resize(img, 3, 2).width)
    }

    @Test
    fun cacheReturnsSameInstance() {
        val cache = SpriteCache(sf)
        val a = cache.opponent(BoxerLook(), OpponentPose.IDLE, 1)
        assertSame(a, cache.opponent(BoxerLook(), OpponentPose.IDLE, 1))
        assertSame(a, cache.opponent(BoxerLook(), OpponentPose.IDLE, 5))
        cache.warmOpponent(varied[1])
        assertTrue(cache.size > 50)
    }

    @Test
    fun generatingAllFramesForOneOpponentIsFast() {
        val look = varied[1]
        fun all() { for (p in OpponentPose.values()) for (f in 0 until sf.opponentFrameCount(p)) sf.opponent(look, p, f) }
        repeat(3) { all() } // JIT warm-up
        val times = (0 until 5).map { val t0 = System.nanoTime(); all(); (System.nanoTime() - t0) / 1_000_000 }
        val best = times.min()
        println("All opponent frames: best ${best}ms (runs $times)")
        val t1 = System.nanoTime(); ArenaStyle.values().forEach { sf.arena(it, 320, 180) }
        println("All 8 arenas 320x180: ${(System.nanoTime() - t1) / 1_000_000}ms")
        assertTrue("took ${best}ms", best < 150)
    }
}
